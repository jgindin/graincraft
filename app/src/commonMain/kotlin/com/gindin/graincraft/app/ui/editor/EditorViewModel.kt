package com.gindin.graincraft.app.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gindin.graincraft.app.data.WorkspaceStore
import com.gindin.graincraft.app.ui.lumber.LumberPlanner
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.PatternKind
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.WoodSpecies
import com.gindin.graincraft.core.wood.Woods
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

/**
 * The open design: edits with undo and redo, a compile 150 ms after the last change (and whenever
 * the woods, shop profile or units change), and an autosave 1 s after the last change. Nothing is
 * lost on close as long as the caller awaits [finish]. A paint stroke compiles once, after it ends,
 * however long it takes.
 *
 * When a sync changes the design's file, an editor with nothing unsaved shows the new version. One
 * whose own changes were not seen by the other device carries on with them as a separate board.
 *
 * @param deviceName names the board this one becomes if another device changed it too.
 * @param scope where the debounces run; null means [viewModelScope]. Tests pass a test scope so
 *   virtual time drives them.
 * @param compileDispatcher where compiling runs, off the main thread.
 * @param compile the compiler; tests count its calls.
 * @param keptUndo where the undo steps are kept when the editor closes, and found if it opens
 *   again.
 */
class EditorViewModel(
  initial: BoardDesign,
  internal val store: WorkspaceStore,
  internal val woods: StateFlow<Woods>,
  private val profile: StateFlow<ShopProfile>,
  internal val formatter: StateFlow<UnitFormatter>,
  private val clock: () -> Long,
  deviceName: String = "",
  scope: CoroutineScope? = null,
  internal val compileDispatcher: CoroutineDispatcher = Dispatchers.Default,
  private val compile: (BoardDesign, Woods, ShopProfile, UnitFormatter) -> CompileResult =
    DesignCompiler::compile,
  private val keptUndo: KeptUndo = KeptUndo(),
  internal val lumberPlanner: LumberPlanner = LumberPlanner(),
) : ViewModel() {
  private val scope: CoroutineScope = scope ?: viewModelScope

  /** The platform clock's time in milliseconds, for edits that draw on it. */
  internal val nowMillis: Long
    get() = clock()

  /** The id the design was opened by; a sync can give the open board another. */
  internal val openedId: String = initial.id

  private val history = keptUndo.take(initial, woods.value.customs)

  internal val mutable =
    MutableStateFlow(
      EditorState(
        design = initial,
        compile = null,
        saveStatus = SaveStatus.SAVED,
        finish = Finish.RAW,
        canUndo = history.canUndo,
        canRedo = history.canRedo,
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
      planner = lumberPlanner,
      current = { mutable.value },
      profile = { profile.value },
      formatter = { formatter.value },
    )

  internal val paintMutable = MutableStateFlow(PaintState())

  /** The painting tool, current palette entry and mirror toggles; see `Painting.kt`. */
  val paintState: StateFlow<PaintState> = paintMutable.asStateFlow()

  // How many strokes have begun; the stroke in progress coalesces under its number.
  internal var strokeCount = 0

  // Bumped on every change to the design's content, so a save's new revision does not recompile.
  internal val contentVersion = MutableStateFlow(0)

  // The content version [EditorState.compile] was built from.
  internal val compiledVersion = MutableStateFlow(-1)

  private val file = EditorFile(initial, store, deviceName)
  private val saving = Mutex()

  /** A change is not on disk yet. */
  internal var dirty = false
    private set

  /** Why the last write failed; null once one works. */
  internal var saveFailure: Exception? = null
    private set

  private var saveDelay: Job? = null

  init {
    val seen = store.outsideChanges.value
    this.scope.launch {
      store.outsideChanges.collect {
        // A file that can't be read now is looked at after the next change, or when it is saved.
        if (it != seen) {
          store.notices.attempt("read “${mutable.value.design.name}” again") { followFile() }
        }
      }
    }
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
    history.edited(current, coalesceKey)
    changed(next)
  }

  fun undo() {
    history.undo(mutable.value.design)?.let(::changed)
  }

  fun redo() {
    history.redo(mutable.value.design)?.let(::changed)
  }

  fun setFinish(f: Finish) {
    mutable.update { it.copy(finish = f) }
  }

  override fun onCleared() {
    keptUndo.keep(mutable.value.design, woods.value.customs, history)
  }

  /** Writes any pending change now. */
  suspend fun flush() {
    saveDelay?.cancel()
    saveDelay = null
    // The window may be closing: a cancelled caller must not leave the change with no timer.
    withContext(NonCancellable) { save() }
  }

  private fun changed(design: BoardDesign) {
    dirty = true
    display(design, SaveStatus.SAVING)
    saveDelay?.cancel()
    saveDelay = scope.launch {
      delay(SAVE_DELAY_MILLIS)
      // A write that has started finishes even if another edit arrives meanwhile.
      withContext(NonCancellable) { save() }
    }
  }

  private fun display(design: BoardDesign, status: SaveStatus) {
    mutable.update {
      it.copy(
        design = design,
        saveStatus = status,
        canUndo = history.canUndo,
        canRedo = history.canRedo,
        woods = woods.value.withExtra(design.embeddedCustomWoods),
      )
    }
    // Undo, redo or another pattern's edit can shorten the palette under the entry painted with.
    val palette = (design.pattern as? PatternSpec.PixelGrid)?.palette
    if (palette != null)
      paintMutable.update { it.copy(current = it.current.coerceIn(palette.indices)) }
    contentVersion.value++
  }

  private suspend fun save() {
    saving.withLock { if (dirty) write() }
  }

  /** Looks at the file again after a sync has changed something. */
  private suspend fun followFile() {
    saving.withLock {
      if (dirty) return withContext(NonCancellable) { write() }
      val change = file.change()
      // An edit made while the file was read finds the change itself when it is saved.
      if (dirty) return
      when (change) {
        is FileChange.Replaced -> {
          file.accept(change.design)
          history.clear()
          display(change.design, SaveStatus.SAVED)
          store.notices.add(changedElsewhere(change.design.name))
        }
        is FileChange.Moved -> {
          file.accept(change.copy)
          moveTo(change.copy, from = mutable.value.design.name)
        }
        FileChange.Deleted -> {
          mutable.update { it.copy(deleted = true) }
          store.notices.add(deletedElsewhere(mutable.value.design.name))
        }
        null -> Unit
      }
    }
  }

  /** Carries on as [copy] of the board that was called [from], with the undo steps so far. */
  private fun moveTo(copy: BoardDesign, from: String) {
    history.rename(from, copy.name)
    mutable.update {
      val name = if (it.design.name == from) copy.name else it.design.name
      it.copy(design = it.design.copy(id = copy.id, name = name))
    }
    contentVersion.value++
    store.notices.add(nowEditingCopy(from, copy.name))
  }

  // Any failure to write (a full disk, a newer file on disk) keeps the change for the next try.
  @Suppress("TooGenericExceptionCaught")
  private suspend fun write() {
    val current = mutable.value.design
    val next =
      current.copy(
        revision = current.revision + 1,
        updatedAtMillis = clock(),
        embeddedCustomWoods = usedCustomWoods(current, woods.value),
      )
    dirty = false
    val saved =
      try {
        file.save(next)
      } catch (e: CancellationException) {
        dirty = true
        throw e
      } catch (e: Exception) {
        saveFailure = e
        // The status is the whole message: the change stays pending and is written next time.
        dirty = true
        mutable.update { it.copy(saveStatus = SaveStatus.ERROR) }
        return
      }
    saveFailure = null
    if (saved.id != current.id) moveTo(saved, from = current.name)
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
 * A copy of each custom wood the pattern uses, from the user's [woods] when they still have it (it
 * may have been edited) and otherwise the copy the design already carries.
 */
private fun usedCustomWoods(design: BoardDesign, woods: Woods): List<WoodSpecies> {
  val customs = woods.customs.associateBy { it.id }
  val embedded = design.embeddedCustomWoods.associateBy { it.id }
  return speciesIds(design.pattern).mapNotNull { customs[it] ?: embedded[it] }
}
