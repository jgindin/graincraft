package com.gindin.graincraft.app.ui.rack

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.RackStore
import com.gindin.graincraft.app.data.StoredValue
import com.gindin.graincraft.app.platform.Clock
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.PieceCheck
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RackTotals
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.Verdict
import com.gindin.graincraft.core.stock.WoodTotal
import com.gindin.graincraft.core.stock.checkPiece
import com.gindin.graincraft.core.stock.duplicateLabels
import com.gindin.graincraft.core.stock.totals
import com.gindin.graincraft.core.wood.WoodSpecies
import com.gindin.graincraft.core.wood.Woods
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the Lumber screen shows. */
sealed interface RackUiState {
  data object Loading : RackUiState

  /** Saved by a newer app: shown as locked, and never written. */
  data object Newer : RackUiState

  /** Can't be read: left in place, and locked until the owner starts a new rack. */
  data class Unreadable(val fileName: String) : RackUiState

  /**
   * @param rows the pieces the search and Show removed leave, sorted by label.
   * @param groups those pieces by wood, in the order of the woods' names. A wood shows when it has
   *   a piece left; searching leaves only the woods with matching pieces.
   * @param searching true while a search is typed, when every wood shown is open.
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
    val groups: List<WoodGroup>,
    val searching: Boolean,
    val totals: RackTotals,
    val review: List<RackRow>,
    val keptFile: String? = null,
  ) : RackUiState {
    val reviewCount: Int
      get() = review.size
  }
}

/**
 * One wood's row on the Lumber screen.
 *
 * @param total the wood's pieces in the rack, whatever the search or Show removed.
 * @param rows the wood's pieces the search and Show removed leave.
 * @param reviewCount the wood's pieces that Review lists.
 * @param relabelCount the wood's pieces in the rack whose boards still carry an earlier label.
 */
data class WoodGroup(
  val woodId: String,
  val woodName: String,
  val wood: WoodSpecies?,
  val total: WoodTotal,
  val rows: List<RackRow>,
  val reviewCount: Int,
  val relabelCount: Int,
)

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

private data class Filters(val query: String, val showRemoved: Boolean)

/**
 * The lumber rack: it follows the store, is checked against the shop profile whenever it or the
 * rack changes, and is saved on every change. Every dialog changes the rack through [update].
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
  private val stored =
    StoredValue<RackLoad?>(
      null,
      viewModelScope,
      store.outsideChanges,
      store.notices,
      "your lumber rack",
      store::loadRack,
      ::save,
    )
  private val filters = MutableStateFlow(Filters("", false))
  private val keptFile = MutableStateFlow<String?>(null)

  val state: StateFlow<RackUiState> =
    combine(stored.value, woods, profile, filters, keptFile) { load, woods, profile, filters, kept
        ->
        when (load) {
          null -> RackUiState.Loading
          RackLoad.Newer -> RackUiState.Newer
          is RackLoad.Unreadable -> RackUiState.Unreadable(load.fileName)
          is RackLoad.Ready -> ready(load.rack, woods, profile, filters, kept)
        }
      }
      .flowOn(compute)
      .stateIn(viewModelScope, SharingStarted.Eagerly, RackUiState.Loading)

  private suspend fun save(changed: RackLoad?, before: RackLoad?): RackLoad? =
    if (changed is RackLoad.Ready && before is RackLoad.Ready)
      RackLoad.Ready(store.saveRack(changed.rack, before.rack))
    else changed

  /** Narrows the list to pieces whose label, wood, location or note contains [q]. */
  fun search(q: String) {
    filters.value = filters.value.copy(query = q)
  }

  fun showRemoved(on: Boolean) {
    filters.value = filters.value.copy(showRemoved = on)
  }

  /** The clock and id source the dialogs give new pieces. */
  fun now(): Long = clock()

  fun newPieceId(): String = newId()

  /**
   * Changes the rack and saves it. Only a rack that loaded can change: a newer or unreadable file
   * is never written. A change that a sync has just overtaken, such as removing a piece that was
   * removed on another device, is left out.
   */
  fun update(change: (Rack) -> Rack) {
    val current = stored.value.value as? RackLoad.Ready ?: return
    val next =
      try {
        change(current.rack)
      } catch (_: IllegalArgumentException) {
        return
      }
    stored.update(RackLoad.Ready(next))
  }

  /** Waits for the last change to be written; the window calls this before it closes. */
  suspend fun flush() = stored.flush()

  /** Sets the unreadable rack file aside under a new name and starts an empty rack. */
  fun startNewRack() {
    if (stored.value.value !is RackLoad.Unreadable) return
    viewModelScope.launch {
      store.notices.attempt("start a new rack") {
        keptFile.value = store.startNewRack()
        stored.read()
      }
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
          check = checkPiece(piece.size, wood, profile),
          duplicateLabel = piece.label in duplicates,
          missingParent = piece.parentId != null && piece.parentId !in ids,
        )
      }
  val totals = rack.totals()
  val review = all.filter {
    it.piece.removed == null && it.check.verdict != Verdict.WORTH_KEEPING && !it.piece.keptAnyway
  }
  val rows = all.filter { matches(it, filters) }
  val groups =
    rows
      .groupBy { it.piece.woodId }
      .map { (woodId, woodRows) ->
        WoodGroup(
          woodId = woodId,
          woodName = woodRows.first().woodName,
          wood = woodRows.first().wood,
          total =
            totals.byWood.firstOrNull { it.woodId == woodId } ?: WoodTotal(woodId, 0, 0.0, null),
          rows = woodRows,
          reviewCount = review.count { it.piece.woodId == woodId },
          relabelCount = all.count { it.piece.woodId == woodId && it.piece.toRelabel },
        )
      }
      .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.woodName })
  return RackUiState.Ready(
    rack = rack,
    woods = woods,
    profile = profile,
    rows = rows,
    groups = groups,
    searching = filters.query.isNotBlank(),
    totals = totals,
    review = review,
    keptFile = keptFile,
  )
}

private fun matches(row: RackRow, filters: Filters): Boolean {
  val piece = row.piece
  val needle = filters.query.trim()
  return (filters.showRemoved || piece.removed == null) &&
    (needle.isEmpty() ||
      listOf(
          piece.label.toString(),
          piece.relabelFrom?.toString().orEmpty(),
          row.woodName,
          piece.location,
          piece.note,
        )
        .any {
          it.contains(needle, ignoreCase = true)
        })
}
