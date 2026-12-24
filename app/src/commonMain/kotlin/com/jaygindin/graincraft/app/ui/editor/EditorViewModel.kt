package com.jaygindin.graincraft.app.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jaygindin.graincraft.app.data.WorkspaceStore
import com.jaygindin.graincraft.app.platform.FileDialogs
import com.jaygindin.graincraft.app.platform.SaveResult
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.convertPattern
import com.jaygindin.graincraft.core.design.kind
import com.jaygindin.graincraft.core.design.modes
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.WoodSpecies
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val COMPILE_DELAY_MILLIS = 150L
private const val SAVE_DELAY_MILLIS = 1000L
private const val HISTORY_STEPS = 100

/**
 * The open design: edits with undo and redo, a compile 150 ms after the last change (and whenever
 * the woods, shop profile or units change), and an autosave 1 s after the last change. Nothing is
 * lost on close as long as the caller awaits [flush]. A paint stroke compiles once, after it ends,
 * however long it takes.
 *
 * @param scope where the debounces run; null means [viewModelScope]. Tests pass a test scope so
 *   virtual time drives them.
 * @param compileDispatcher where compiling runs, off the main thread.
 * @param compile the compiler; tests count its calls.
 */
class EditorViewModel(
  initial: BoardDesign,
  private val store: WorkspaceStore,
  private val woods: StateFlow<Woods>,
  private val profile: StateFlow<ShopProfile>,
  private val formatter: StateFlow<UnitFormatter>,
  private val clock: () -> Long,
  scope: CoroutineScope? = null,
  private val compileDispatcher: CoroutineDispatcher = Dispatchers.Default,
  private val compile: (BoardDesign, Woods, ShopProfile, UnitFormatter) -> CompileResult =
    DesignCompiler::compile,
) : ViewModel() {
  private val scope: CoroutineScope = scope ?: viewModelScope

  /** The platform clock's time in milliseconds, for edits that draw on it. */
  internal val nowMillis: Long
    get() = clock()

  private val mutable =
    MutableStateFlow(
      EditorState(
        design = initial,
        compile = null,
        saveStatus = SaveStatus.SAVED,
        finish = Finish.RAW,
        canUndo = false,
        canRedo = false,
        pendingGrainSwitch = null,
        woods = woods.value.withExtra(initial.embeddedCustomWoods),
      ),
    )
  val state: StateFlow<EditorState> = mutable.asStateFlow()

  /** The shop profile the design compiles against, for the fields that check a value fits it. */
  val shopProfile: StateFlow<ShopProfile>
    get() = profile

  /**
   * The design built in every pattern, for the picker's cards, compiled off the main thread with
   * the woods, shop profile and units as they are now.
   */
  val patternThumbnails: suspend () -> Map<PatternKind, PatternThumbnail> = {
    val current = mutable.value
    thumbnails.thumbnails(current.design, current.woods, profile.value, formatter.value)
  }

  private val thumbnails = PatternThumbnails(compileDispatcher)

  /** Wood suggestions and their previews for the board as it is now. */
  val woodSuggester =
    WoodSuggester(
      compute = compileDispatcher,
      current = { mutable.value },
      profile = { profile.value },
      formatter = { formatter.value },
    )

  internal val paintMutable = MutableStateFlow(PaintState())

  /** The painting tool, current palette entry and mirror toggles; see `Painting.kt`. */
  val paintState: StateFlow<PaintState> = paintMutable.asStateFlow()

  // How many strokes have begun; the stroke in progress coalesces under its number.
  internal var strokeCount = 0

  private val undoStack = ArrayDeque<BoardDesign>()
  private val redoStack = ArrayDeque<BoardDesign>()

  // The coalescing key of the last edit, while further edits with it join the same undo step.
  private var runKey: String? = null

  // Bumped on every change to the design's content, so a save's new revision does not recompile.
  private val contentVersion = MutableStateFlow(0)

  // The content version [EditorState.compile] was built from.
  private val compiledVersion = MutableStateFlow(-1)

  private val saving = Mutex()
  private var dirty = false
  private var saveDelay: Job? = null

  init {
    this.scope.launch {
      var first = true
      var compiled: CompileInputs? = null
      val painting = paintMutable.map { it.painting }.distinctUntilChanged()
      combine(contentVersion, woods, profile, formatter, painting) { v, w, p, f, stroke ->
          CompileInputs(v, w, p, f) to stroke
        }
        .collectLatest { (inputs, stroke) ->
          mutable.update { it.copy(woods = inputs.woods.withExtra(it.design.embeddedCustomWoods)) }
          // A stroke compiles when it ends, and one that changed nothing does not compile at all.
          if (stroke || inputs == compiled) return@collectLatest
          // The design shows at once on open; after that, typing should not compile every key.
          if (!first) delay(COMPILE_DELAY_MILLIS)
          first = false
          val design = mutable.value.design
          val result =
            withContext(compileDispatcher) {
              compile(design, inputs.woods, inputs.profile, inputs.formatter)
            }
          compiled = inputs
          mutable.update { it.copy(compile = result) }
          compiledVersion.value = inputs.version
        }
    }
  }

  /**
   * Applies [change] to the design as one undo step. Edits in a row with the same non-null
   * [coalesceKey], such as the keystrokes typed into one field, share a single step; any other
   * edit, an undo or a redo ends the run.
   */
  fun edit(coalesceKey: String? = null, change: (BoardDesign) -> BoardDesign) {
    val current = mutable.value.design
    val next = change(current)
    if (next == current) return
    val continuing = coalesceKey != null && coalesceKey == runKey && undoStack.isNotEmpty()
    runKey = coalesceKey
    if (!continuing) {
      undoStack.addLast(current)
      if (undoStack.size > HISTORY_STEPS) undoStack.removeFirst()
    }
    redoStack.clear()
    changed(next)
  }

  /**
   * Switches grain at once, unless [mode] can't build the pattern and it would have to be replaced:
   * then it asks, and [confirmGrainSwitch] makes the switch.
   */
  fun requestGrainMode(mode: GrainMode) {
    val design = mutable.value.design
    if (mode == design.grainMode) return
    if (mode !in design.pattern.kind.modes) {
      mutable.update { it.copy(pendingGrainSwitch = mode) }
    } else {
      edit { it.copy(grainMode = mode) }
    }
  }

  /**
   * Switches to [mode], which the switch asked about, with the pattern made stripes in the same
   * woods, as one undo step.
   */
  fun confirmGrainSwitch(mode: GrainMode) {
    if (mutable.value.pendingGrainSwitch != mode) return
    mutable.update { it.copy(pendingGrainSwitch = null) }
    edit { it.copy(grainMode = mode, pattern = convertPattern(it.pattern, PatternKind.STRIPES)) }
  }

  fun cancelGrainSwitch() {
    mutable.update { it.copy(pendingGrainSwitch = null) }
  }

  fun undo() {
    runKey = null
    val previous = undoStack.removeLastOrNull() ?: return
    redoStack.addLast(mutable.value.design)
    changed(restore(previous, mutable.value.design))
  }

  fun redo() {
    runKey = null
    val next = redoStack.removeLastOrNull() ?: return
    undoStack.addLast(mutable.value.design)
    changed(restore(next, mutable.value.design))
  }

  fun setFinish(f: Finish) {
    mutable.update { it.copy(finish = f) }
  }

  /** Writes any pending change now; the editor calls this before it closes. */
  suspend fun flush() {
    saveDelay?.cancel()
    saveDelay = null
    // The window may be closing: a cancelled caller must not leave the change with no timer.
    withContext(NonCancellable) { save() }
  }

  /**
   * Saves the shop packet of the design as it is now, waiting for it to compile if it has just
   * changed, built with the woods, profile and units the editor follows. A design that cannot be
   * built saves nothing, as if cancelled.
   */
  suspend fun exportPacket(dialogs: FileDialogs): SaveResult {
    compiledVersion.first { it == contentVersion.value }
    val current = mutable.value
    val compiled = (current.compile as? CompileResult.Ok)?.compiled ?: return SaveResult.Cancelled
    return exportPacket(compiled, current.woods, profile.value, formatter.value, dialogs)
  }

  private fun changed(design: BoardDesign) {
    dirty = true
    mutable.update {
      it.copy(
        design = design,
        saveStatus = SaveStatus.SAVING,
        canUndo = undoStack.isNotEmpty(),
        canRedo = redoStack.isNotEmpty(),
        woods = woods.value.withExtra(design.embeddedCustomWoods),
      )
    }
    // Undo, redo or another pattern's edit can shorten the palette under the entry painted with.
    val palette = (design.pattern as? PatternSpec.PixelGrid)?.palette
    if (palette != null)
      paintMutable.update { it.copy(current = it.current.coerceIn(palette.indices)) }
    contentVersion.value++
    saveDelay?.cancel()
    saveDelay = scope.launch {
      delay(SAVE_DELAY_MILLIS)
      // A write that has started finishes even if another edit arrives meanwhile.
      withContext(NonCancellable) { save() }
    }
  }

  // Any failure to write (a full disk, a newer file on disk) keeps the change for the next try.
  @Suppress("TooGenericExceptionCaught")
  private suspend fun save() {
    saving.withLock {
      if (!dirty) return
      val current = mutable.value.design
      val saved =
        current.copy(
          revision = current.revision + 1,
          updatedAtMillis = clock(),
          embeddedCustomWoods = usedCustomWoods(current, woods.value),
        )
      dirty = false
      try {
        store.saveDesign(saved)
      } catch (e: CancellationException) {
        dirty = true
        throw e
      } catch (ignored: Exception) {
        // The status is the whole message: the change stays pending and is written next time.
        dirty = true
        mutable.update { it.copy(saveStatus = SaveStatus.ERROR) }
        return
      }
      mutable.update {
        // An edit made during the write may use a wood the saved list dropped, so keep both then.
        val embedded =
          if (dirty)
            (it.design.embeddedCustomWoods + saved.embeddedCustomWoods).distinctBy { w -> w.id }
          else saved.embeddedCustomWoods
        it.copy(
          design =
            it.design.copy(
              revision = saved.revision,
              updatedAtMillis = saved.updatedAtMillis,
              embeddedCustomWoods = embedded,
            ),
          saveStatus = if (dirty) SaveStatus.SAVING else SaveStatus.SAVED,
          woods = woods.value.withExtra(embedded),
        )
      }
    }
  }
}

/** What a compile reads besides the design, which [version] stands for. */
private data class CompileInputs(
  val version: Int,
  val woods: Woods,
  val profile: ShopProfile,
  val formatter: UnitFormatter,
)

private fun speciesIds(pattern: PatternSpec): List<String> =
  when (pattern) {
    is PatternSpec.Stripes -> pattern.strips.map { it.speciesId }
    is PatternSpec.Checkerboard -> listOf(pattern.speciesA, pattern.speciesB)
    is PatternSpec.Brick -> listOf(pattern.brickSpecies, pattern.mortarSpecies)
    is PatternSpec.Basketweave -> pattern.cellStrips
    is PatternSpec.PixelGrid -> pattern.palette
    is PatternSpec.Chaotic -> pattern.species
    is PatternSpec.Chevron -> pattern.strips.map { it.speciesId }
    is PatternSpec.TumblingCubes -> listOf(pattern.top, pattern.left, pattern.right)
    is PatternSpec.Bookmatch -> listOfNotNull(pattern.speciesId, pattern.seam?.speciesId)
  }.distinct()

/**
 * A design from the history, carrying the [current] revision forward so saves never count back, and
 * every embedded wood either knows in case the user has since deleted one.
 */
private fun restore(from: BoardDesign, current: BoardDesign): BoardDesign =
  from.copy(
    revision = current.revision,
    updatedAtMillis = current.updatedAtMillis,
    embeddedCustomWoods =
      (current.embeddedCustomWoods + from.embeddedCustomWoods).distinctBy { it.id },
  )

/**
 * A copy of each custom wood the pattern uses, from the user's [woods] when they still have it (it
 * may have been edited) and otherwise the copy the design already carries.
 */
private fun usedCustomWoods(design: BoardDesign, woods: Woods): List<WoodSpecies> {
  val customs = woods.customs.associateBy { it.id }
  val embedded = design.embeddedCustomWoods.associateBy { it.id }
  return speciesIds(design.pattern).mapNotNull { customs[it] ?: embedded[it] }
}
