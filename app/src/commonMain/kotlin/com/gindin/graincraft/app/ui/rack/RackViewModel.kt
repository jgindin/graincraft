package com.gindin.graincraft.app.ui.rack

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.SharedRack
import com.gindin.graincraft.app.ui.lumber.CutToRecord
import com.gindin.graincraft.app.ui.lumber.cutToRecord
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.PieceCheck
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RackTotals
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.Verdict
import com.gindin.graincraft.core.stock.WoodTotal
import com.gindin.graincraft.core.stock.checkPiece
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.duplicateLabels
import com.gindin.graincraft.core.stock.recordCuts
import com.gindin.graincraft.core.stock.totals
import com.gindin.graincraft.core.wood.WoodSpecies
import com.gindin.graincraft.core.wood.Woods
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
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
   * @param review the pieces in the rack whose verdict is not Worth keeping, that no board holds
   *   and that the owner has not chosen to keep anyway, whatever the filters, sorted by label.
   * @param uses what holds each piece that is not free, by the piece's id.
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
    val uses: Map<String, PieceUse> = emptyMap(),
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
  val usedBy: PieceUse? = null,
)

/**
 * The board in progress that holds a piece. [designId] is its design, or null when that is gone and
 * there is nothing to open.
 */
data class PieceUse(val designId: String?, val name: String)

/** What narrows the Lumber screen's list. */
data class RackFilters(val query: String, val showRemoved: Boolean)

/**
 * What the Lumber screen shows of the [SharedRack], checked against the shop profile whenever it or
 * the rack changes. Every dialog changes the rack through [update].
 *
 * @param designs the saved designs' names by id, for the pieces their boards hold.
 * @param compute where the pieces are checked, off the main thread.
 */
class RackViewModel(
  private val rack: SharedRack,
  private val woods: StateFlow<Woods>,
  private val profile: StateFlow<ShopProfile>,
  designs: Flow<Map<String, String>> = flowOf(emptyMap()),
  compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
  private val filterState = MutableStateFlow(RackFilters("", false))
  val filters: StateFlow<RackFilters> = filterState.asStateFlow()
  private val keptFile = MutableStateFlow<String?>(null)

  val state: StateFlow<RackUiState> =
    combine(
        rack.load.combine(designs, ::Pair),
        woods,
        profile,
        filters,
        keptFile,
      ) { (load, names), woods, profile, filters, kept ->
        when (load) {
          null -> RackUiState.Loading
          RackLoad.Newer -> RackUiState.Newer
          is RackLoad.Unreadable -> RackUiState.Unreadable(load.fileName)
          is RackLoad.Ready ->
            ready(load.rack, usesOf(load.rack, names), woods, profile, filters, kept)
        }
      }
      .flowOn(compute)
      .stateIn(viewModelScope, SharingStarted.Eagerly, RackUiState.Loading)

  /** Narrows the list to pieces whose label, wood, location or note contains [q]. */
  fun search(q: String) {
    filterState.value = filterState.value.copy(query = q)
  }

  fun showRemoved(on: Boolean) {
    filterState.value = filterState.value.copy(showRemoved = on)
  }

  /** The clock and id source the dialogs give new pieces. */
  fun now(): Long = rack.now()

  fun newPieceId(): String = rack.newId()

  /** Changes the rack as [SharedRack.update] does. */
  fun update(change: (Rack) -> Rack) {
    rack.update(change)
  }

  /** What to record of a piece that a board holds, or null for one that is free. */
  internal fun cutToRecord(pieceId: String): CutToRecord? =
    (rack.load.value as? RackLoad.Ready)?.rack?.cutToRecord(pieceId, profile.value)

  /** Records what came out of [cut]'s piece, or returns false when its board no longer holds it. */
  internal fun record(cut: CutToRecord, cuts: RecordedCuts): Boolean = rack.update {
    require(cut.standsIn(it)) { "the piece or its claim has changed" }
    it.recordCuts(cut.buildId, cut.piece.id, cuts, rack::newId, rack.now())
  }

  /** Sets the unreadable rack file aside under a new name and starts an empty rack. */
  fun startNewRack() {
    viewModelScope.launch { rack.startNew()?.let { keptFile.value = it } }
  }
}

private fun usesOf(rack: Rack, names: Map<String, String>): Map<String, PieceUse> =
  rack.claims().mapValues { (_, build) ->
    val name = names[build.designId]
    PieceUse(build.designId.takeIf { name != null }, name ?: build.designName)
  }

private fun ready(
  rack: Rack,
  uses: Map<String, PieceUse>,
  woods: Woods,
  profile: ShopProfile,
  filters: RackFilters,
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
          usedBy = uses[piece.id],
        )
      }
  val totals = rack.totals()
  val review = all.filter {
    it.piece.removed == null &&
      it.usedBy == null &&
      it.check.verdict != Verdict.WORTH_KEEPING &&
      !it.piece.keptAnyway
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
    uses = uses,
  )
}

private fun matches(row: RackRow, filters: RackFilters): Boolean {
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
