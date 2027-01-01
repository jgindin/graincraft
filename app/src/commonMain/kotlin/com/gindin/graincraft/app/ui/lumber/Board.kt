package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.guide.withLumber
import com.gindin.graincraft.core.packet.PacketLumber
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.BoardBuild
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.buildOf
import com.gindin.graincraft.core.stock.claims
import com.gindin.graincraft.core.stock.claimsFit
import com.gindin.graincraft.core.stock.inRack
import com.gindin.graincraft.core.stock.leftoversOf
import com.gindin.graincraft.core.stock.planOf
import com.gindin.graincraft.core.stock.shoppingFor
import com.gindin.graincraft.core.stock.stripsOf
import com.gindin.graincraft.core.stock.unclaimed
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods

/**
 * All that a board's plan is made from and written with.
 *
 * @property names the saved designs' names by id, for the boards that hold other pieces.
 * @property replanned the id of the board in progress that is to be planned again.
 */
internal class Board(
  val compiled: CompiledDesign,
  val rack: Rack,
  val profile: ShopProfile,
  val woods: Woods,
  val formatter: UnitFormatter,
  val names: Map<String, String> = emptyMap(),
  val replanned: String? = null,
) {
  val strips: List<StripNeed> by lazy { stripsOf(compiled.cutList) }

  /** The design's board in progress. */
  val build: BoardBuild? = rack.buildOf(compiled.design.id)?.takeIf { it.inProgress }

  /** What any board may be planned from. */
  val unclaimed: List<StockPiece> = rack.unclaimed()

  /** The same board, with [names] and [replanned] known. */
  fun among(names: Map<String, String>, replanned: String?) =
    Board(compiled, rack, profile, woods, formatter, names, replanned)

  /** What [other] is called now, or was when it was started if its design is gone. */
  fun nameOf(other: BoardBuild): String = names[other.designId] ?: other.designName

  /**
   * Whether [build]'s plan is for other strips than the design needs now, or can't be cut from its
   * pieces as the shop is set now. A strip's id is not its place in the cut list, so ids tell
   * nothing.
   */
  fun isStale(build: BoardBuild): Boolean =
    build.strips.map { it.copy(id = 0) } != strips.map { it.copy(id = 0) } ||
      !rack.claimsFit(build, profile)
}

/** The finished plan of a [board] not in progress, from the pieces that no board holds. */
internal suspend fun LumberPlanner.plan(
  board: Board,
  trying: (StockPiece) -> Unit = {},
): BoardLumberState {
  val (plan, shopping) = plan(board.strips, board.unclaimed, board.profile, trying)
  return BoardLumberState(
    compiled = board.compiled,
    guide = board.compiled.withLumber(plan, board.woods, board.profile, board.formatter),
    profile = board.profile,
    pieces = board.unclaimed,
    plan = plan,
    leftovers = board.rack.leftoversOf(plan, board.profile),
    shopping = shopping,
    inUse = inUse(board, board.strips),
  )
}

/**
 * What [build] is held to. A plan for an earlier version of the board is not to be cut from, so the
 * guide then knows nothing of it, and nothing is worked out of what it leaves: its strips may not
 * even fit their pieces.
 */
internal fun Board.held(build: BoardBuild): BoardLumberState {
  val plan = rack.planOf(build)
  val stale = isStale(build)
  return BoardLumberState(
    compiled = compiled,
    guide = if (stale) compiled else compiled.withLumber(plan, woods, profile, formatter),
    profile = profile,
    pieces = unclaimed,
    plan = plan,
    leftovers = if (stale) emptyMap() else rack.leftoversOf(plan, profile),
    shopping = shoppingFor(plan.unplaced, profile),
    build = build,
    stale = stale,
    lost = lostClaims(build),
  )
}

/** [held] with what other pieces could give of the strips it is missing. */
internal suspend fun LumberPlanner.withOffer(
  board: Board,
  held: BoardLumberState,
): BoardLumberState {
  val missing = held.plan.unplaced
  if (held.stale || missing.isEmpty()) return held
  val offer = plan(missing, board.unclaimed, board.profile).plan
  return held.with(
    inUse = inUse(board, missing),
    offer = offer.takeIf { it.pieces.isNotEmpty() },
  )
}

/**
 * The pieces other boards hold that a plan of [strips] would use if they were free. The quick
 * search is enough to name them, as nobody cuts from this.
 */
private suspend fun LumberPlanner.inUse(
  board: Board,
  strips: List<StripNeed>,
): List<Pair<StockPiece, String>> {
  val claims = board.rack.claims()
  val others = claims.filterValues { it.id != board.build?.id }
  if (others.isEmpty()) return emptyList()
  val pieces = board.rack.inRack().filter { it.id !in claims || it.id in others }
  return quickPlan(strips, pieces, board.profile).plan.pieces.mapNotNull { (piece) ->
    others[piece.id]?.let { piece to board.nameOf(it) }
  }
}

/**
 * The packet's lumber for exactly the [compiled] design it is made from, which [BoardLumber] may
 * not have got to yet. It waits for the finished plan, the one the Lumber tab shows, and shares its
 * search; a board in progress has its plan already. Null when [rack] gives nothing to plan from,
 * and when the board in progress is to be planned again first.
 */
internal suspend fun LumberPlanner.packetLumber(
  compiled: CompiledDesign,
  rack: RackLoad?,
  profile: ShopProfile,
  woods: Woods,
  formatter: UnitFormatter,
): PacketLumber? {
  val ready = rack as? RackLoad.Ready ?: return null
  val board = Board(compiled, ready.rack, profile, woods, formatter)
  val planned = board.build?.let(board::held) ?: plan(board)
  return if (planned.stale) null
  else
    PacketLumber(
      planned.plan,
      planned.leftovers,
      planned.shopping,
      held = planned.build != null,
    )
}
