package com.jaygindin.graincraft.app.ui.rack

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jaygindin.graincraft.app.data.RackLoad
import com.jaygindin.graincraft.app.data.RackStore
import com.jaygindin.graincraft.app.platform.Clock
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.stock.PieceCheck
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.stock.RackSettings
import com.jaygindin.graincraft.core.stock.RackTotals
import com.jaygindin.graincraft.core.stock.StockPiece
import com.jaygindin.graincraft.core.stock.Verdict
import com.jaygindin.graincraft.core.stock.checkPiece
import com.jaygindin.graincraft.core.stock.duplicateLabels
import com.jaygindin.graincraft.core.stock.inRack
import com.jaygindin.graincraft.core.stock.totals
import com.jaygindin.graincraft.core.wood.WoodSpecies
import com.jaygindin.graincraft.core.wood.Woods
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the Rack screen shows. */
sealed interface RackUiState {
  data object Loading : RackUiState

  /** Saved by a newer app: shown as locked, and never written. */
  data object Newer : RackUiState

  /** Can't be read: left in place, and locked until the owner starts a new rack. */
  data class Unreadable(val fileName: String) : RackUiState

  /**
   * @param rows the pieces the search, wood filter and Show removed leave, sorted by label.
   * @param review the pieces in the rack whose verdict is not Worth keeping and that the owner has
   *   not chosen to keep anyway, whatever the filters, sorted by label.
   * @param keptFile the name the unreadable rack file was kept under, once a new rack is started.
   * @param woods and [profile] are what the pieces were checked with, for the dialogs' live
   *   verdicts.
   */
  data class Ready(
    val rack: Rack,
    val woods: Woods,
    val profile: ShopProfile,
    val rows: List<RackRow>,
    val totals: RackTotals,
    val review: List<RackRow>,
    val woodsInRack: List<WoodChoice>,
    val keptFile: String? = null,
  ) : RackUiState {
    val settings: RackSettings
      get() = rack.settings

    val reviewCount: Int
      get() = review.size
  }
}

/** A wood the filter offers: one that pieces in the rack are. */
data class WoodChoice(val id: String, val name: String)

/**
 * One piece as the list shows it. `woodName` is "Unknown wood (‹code›)" when the wood is gone, so
 * the label's code still says which it was.
 */
data class RackRow(
  val piece: StockPiece,
  val wood: WoodSpecies?,
  val woodName: String,
  val check: PieceCheck,
  val duplicateLabel: Boolean,
  val missingParent: Boolean,
)

private data class Filters(val query: String, val woodId: String?, val showRemoved: Boolean)

/**
 * The lumber rack: loaded once, checked against the shop profile whenever it or the rack changes,
 * and saved on every change. Every dialog changes the rack through [update].
 *
 * @param compute where the pieces are checked, off the main thread.
 */
class RackViewModel(
  private val store: RackStore,
  private val woods: StateFlow<Woods>,
  private val profile: StateFlow<ShopProfile>,
  private val clock: Clock,
  private val newId: () -> String,
  compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
  // Null while loading.
  private val load = MutableStateFlow<RackLoad?>(null)
  private val filters = MutableStateFlow(Filters("", null, false))
  private val keptFile = MutableStateFlow<String?>(null)

  // Saves queue in order, so a slow save never lands after a newer one.
  private val saving = Mutex()

  val state: StateFlow<RackUiState> =
    combine(load, woods, profile, filters, keptFile) { load, woods, profile, filters, kept ->
        when (load) {
          null -> RackUiState.Loading
          RackLoad.Newer -> RackUiState.Newer
          is RackLoad.Unreadable -> RackUiState.Unreadable(load.fileName)
          is RackLoad.Ready -> ready(load.rack, woods, profile, filters, kept)
        }
      }
      .flowOn(compute)
      .stateIn(viewModelScope, SharingStarted.Eagerly, RackUiState.Loading)

  init {
    // Nothing can change the rack before it loads: [update] needs a loaded rack.
    viewModelScope.launch { load.value = store.loadRack() }
  }

  /** Narrows the list to pieces whose label, wood, location or note contains [q]. */
  fun search(q: String) {
    filters.value = filters.value.copy(query = q)
  }

  /** Narrows the list to one wood, or shows every wood when null. */
  fun filterWood(id: String?) {
    filters.value = filters.value.copy(woodId = id)
  }

  fun showRemoved(on: Boolean) {
    filters.value = filters.value.copy(showRemoved = on)
  }

  fun setSettings(s: RackSettings) = update { it.copy(settings = s) }

  /** The clock and id source the dialogs give new pieces. */
  fun now(): Long = clock()

  fun newPieceId(): String = newId()

  /**
   * Changes the rack and saves it. Only a rack that loaded can change: a newer or unreadable file
   * is never written.
   */
  fun update(change: (Rack) -> Rack) {
    val current = load.value as? RackLoad.Ready ?: return
    val next = change(current.rack)
    load.value = RackLoad.Ready(next)
    viewModelScope.launch { saving.withLock { store.saveRack(next) } }
  }

  /** Sets the unreadable rack file aside under a new name and starts an empty rack. */
  fun startNewRack() {
    if (load.value !is RackLoad.Unreadable) return
    viewModelScope.launch {
      keptFile.value = store.startNewRack()
      load.value = RackLoad.Ready(Rack())
    }
  }
}

private fun ready(
  rack: Rack,
  woods: Woods,
  profile: ShopProfile,
  filters: Filters,
  keptFile: String?,
): RackUiState.Ready {
  val duplicates = rack.duplicateLabels()
  val ids = rack.pieces.map { it.id }.toSet()
  val all =
    rack.pieces
      .sortedBy { it.label }
      .map { piece ->
        val wood = woods.byId(piece.woodId)
        RackRow(
          piece = piece,
          wood = wood,
          woodName =
            wood?.name ?: "Unknown wood (${rack.codeFor(piece.woodId) ?: piece.label.code})",
          check = checkPiece(piece.size, wood, profile, rack.settings),
          duplicateLabel = piece.label in duplicates,
          missingParent = piece.parentId != null && piece.parentId !in ids,
        )
      }
  val inRack = all.filter { it.piece.removed == null }
  return RackUiState.Ready(
    rack = rack,
    woods = woods,
    profile = profile,
    rows = all.filter { matches(it, filters) },
    totals = rack.totals(),
    review = inRack.filter { it.check.verdict != Verdict.WORTH_KEEPING && !it.piece.keptAnyway },
    woodsInRack =
      rack
        .inRack()
        .map { it.woodId }
        .distinct()
        .map { id ->
          WoodChoice(id, inRack.first { it.piece.woodId == id }.woodName)
        }
        .sortedBy { it.name },
    keptFile = keptFile,
  )
}

private fun matches(row: RackRow, filters: Filters): Boolean {
  val piece = row.piece
  val needle = filters.query.trim()
  return (filters.showRemoved || piece.removed == null) &&
    (filters.woodId == null || piece.woodId == filters.woodId) &&
    (needle.isEmpty() ||
      listOf(piece.label.toString(), row.woodName, piece.location, piece.note).any {
        it.contains(needle, ignoreCase = true)
      })
}
