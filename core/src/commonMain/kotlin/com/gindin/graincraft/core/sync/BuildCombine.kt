package com.gindin.graincraft.core.sync

import com.gindin.graincraft.core.stock.BoardBuild
import com.gindin.graincraft.core.stock.BuildCut
import com.gindin.graincraft.core.stock.BuildPiece
import com.gindin.graincraft.core.stock.FIRST_STARTED
import com.gindin.graincraft.core.stock.LostReason
import com.gindin.graincraft.core.stock.PlanSection
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.canLieAs
import com.gindin.graincraft.core.stock.heldStrips

/**
 * The boards of two racks that started from [base], in the order they were started. What was cut on
 * either side is kept, and so is every claim that wasn't cut. A board is gone only if one side
 * stopped it and the other left it alone. Two boards can hold one piece after this, or be of one
 * design, which [settled] decides once the pieces are combined too.
 */
internal fun combineBuilds(base: Rack?, a: RackSide, b: RackSide): List<BoardBuild> {
  val agreed = base?.builds.orEmpty().associateBy { it.id }
  val left = a.rack.builds.associateBy { it.id }
  val right = b.rack.builds.associateBy { it.id }
  return (left.keys + right.keys)
    .mapNotNull { id ->
      val mine = left[id]
      val theirs = right[id]
      val before = agreed[id]
      when {
        mine == null -> theirs?.unlessStopped(before, base, a.rack)
        theirs == null -> mine.unlessStopped(before, base, b.rack)
        else -> Newer(mine, a.changedAtMillis, theirs, b.changedAtMillis).combine(before)
      }
    }
    .sortedWith(FIRST_STARTED)
}

/**
 * This board, which the [other] side doesn't have, or null if it was stopped there. Only a cut or
 * the built mark made here since [base] brings it back: with anything else it would take its pieces
 * from a board started since. A rack never forgets a piece, so one that lacks some of [base]'s was
 * started afresh, and stopped nothing.
 */
private fun BoardBuild.unlessStopped(before: BoardBuild?, base: Rack?, other: Rack): BoardBuild? {
  val known = other.pieces.map { it.id }.toSet()
  val startedAfresh = base?.pieces.orEmpty().any { it.id !in known }
  return takeIf { before == null || startedAfresh || workedOnSince(before) }
}

private fun BoardBuild.workedOnSince(before: BoardBuild): Boolean {
  val known = before.cuts.map { it.id }.toSet()
  return builtAtMillis != before.builtAtMillis || cuts.any { it.id !in known }
}

/** Two sides' records of one board, for the fields where the later change counts. */
private class Newer(one: BoardBuild, oneAt: Long, two: BoardBuild, twoAt: Long) {
  // Equal times are split by the contents, which are the same whichever device is asking.
  private val oneIsNewer = if (oneAt != twoAt) oneAt > twoAt else one.toString() > two.toString()
  private val newer = if (oneIsNewer) one else two
  private val older = if (oneIsNewer) two else one

  private fun <T> latest(before: BoardBuild?, field: (BoardBuild) -> T): T =
    if (before != null && field(newer) == field(before)) field(older) else field(newer)

  fun combine(before: BoardBuild?): BoardBuild {
    val cuts = joinCuts(newer.cuts + older.cuts)
    val spent = cuts.map { it.pieceId to it.claimedAtMillis }.toSet()
    val claims =
      (newer.pieces.toList() + older.pieces.toList()).groupBy({ it.first }, { it.second })
    return newer.copy(
      designName = latest(before) { it.designName },
      // Built is for good, so either side's word is enough.
      builtAtMillis = listOfNotNull(newer.builtAtMillis, older.builtAtMillis).minOrNull(),
      strips = latest(before) { it.strips },
      pieces =
        claims
          .mapValues { it.value.maxWith(LATEST_CLAIM) }
          .filter { (id, claim) ->
            id to claim.claimedAtMillis !in spent
          },
      cuts = cuts,
    )
  }
}

/** Nothing changes in a cut but for what was spoiled of it, which both sides can add to. */
private fun joinCuts(cuts: List<BuildCut>): List<BuildCut> =
  cuts
    .groupBy { it.id }
    .values
    .map { same ->
      same.minBy { it.toString() }.copy(spoiled = same.flatMap { it.spoiled }.sorted().toSet())
    }

/**
 * Of a board's two claims on one piece the later counts, and of two records of one claim the one
 * that is lost, or has fewer strips left, because neither ever comes back.
 */
private val LATEST_CLAIM =
  compareBy<BuildPiece>(
    { it.claimedAtMillis },
    { it.lost?.weight ?: -1 },
    { claim -> -claim.sections.sumOf { it.strips.size } },
    { it.toString() },
  )

/** Of two reasons the heavier is told. What the owner did is never told as something else. */
private val LostReason.weight: Int
  get() =
    when (this) {
      LostReason.CLAIMED_ELSEWHERE -> 0
      LostReason.CHANGED -> 1
      LostReason.REMOVED -> 2
      LostReason.RELEASED -> 3
    }

/**
 * The rack with every conflict between its boards decided, the same on every device: one board in
 * progress for a design, unless several have been cut for, one board for a piece, and one place for
 * a strip. Doing it again changes nothing. No cut is ever changed by it.
 */
internal fun Rack.settled(): Rack {
  val inProgress = builds.filter { it.inProgress }.sortedWith(FIRST_STARTED)
  val kept =
    inProgress
      .groupBy { it.designId }
      .values
      .flatMap { same -> same.filter { it.cuts.isNotEmpty() }.ifEmpty { same.take(1) } }
      .map { it.id }
      .toSet()
  val settler = Settler(pieces)
  return copy(
    builds =
      builds
        .filter { !it.inProgress || it.id in kept }
        .sortedWith(FIRST_STARTED)
        .map(settler::settle),
  )
}

/** Goes through the boards in the order they were started, as the first to claim a piece has it. */
private class Settler(pieces: List<StockPiece>) {
  private val lumber = pieces.associateBy { it.id }
  private val taken = mutableSetOf<String>()

  fun settle(build: BoardBuild): BoardBuild {
    val placed = build.heldStrips().keys.toMutableSet()
    val claims =
      build.pieces
        .toList()
        .sortedBy { it.first }
        .associate { (id, claim) ->
          id to
            (if (claim.isClaim) settleClaim(build, id, claim, placed) else build.retold(id, claim))
        }
    // In one order on every device, whichever was recorded or combined first.
    return build.copy(
      pieces = claims,
      cuts = build.cuts.sortedWith(compareBy({ it.cutAtMillis }, { it.id })),
    )
  }

  private fun settleClaim(
    build: BoardBuild,
    pieceId: String,
    claim: BuildPiece,
    placed: MutableSet<Int>,
  ): BuildPiece {
    val sections = claim.sections.without(placed)
    val lost =
      when {
        // A built board holds nothing, and neither does a claim with nothing left to give.
        !build.inProgress -> LostReason.RELEASED
        else ->
          build.misfit(pieceId, claim)
            ?: LostReason.CLAIMED_ELSEWHERE.takeIf { pieceId in taken }
            ?: LostReason.RELEASED.takeIf { sections.isEmpty() }
      }
    if (lost != null) return claim.copy(lost = lost)
    taken += pieceId
    placed += sections.flatMap { it.strips }.map { it.stripId }
    return claim.copy(sections = sections)
  }

  /**
   * A claim lost before, with the reason it would have if all that is known now had been known
   * then. So the reason doesn't depend on which devices were combined first.
   */
  private fun BoardBuild.retold(pieceId: String, claim: BuildPiece): BuildPiece {
    val reasons = listOfNotNull(claim.lost, misfit(pieceId, claim))
    return claim.copy(lost = reasons.maxBy { it.weight })
  }

  /** Why the piece can't give the claim's strips any more, whoever else wants it. */
  private fun BoardBuild.misfit(pieceId: String, claim: BuildPiece): LostReason? {
    val piece = lumber[pieceId]
    val needs = strips.associateBy { it.id }
    return when {
      piece == null || piece.removed != null -> LostReason.REMOVED
      piece.cutAtMillis != claim.pieceCutAtMillis -> LostReason.CHANGED
      claim.sections.all { it.gives(needs, piece.woodId) } -> null
      else -> LostReason.CHANGED
    }
  }
}

/** A strip may be shorter than its section, beside a longer one. */
private fun PlanSection.gives(needs: Map<Int, StripNeed>, woodId: String): Boolean =
  strips.all { placed ->
    val need = needs[placed.stripId]
    need != null && need.length <= length && need.canLieAs(placed, woodId)
  }

private fun List<PlanSection>.without(stripIds: Set<Int>): List<PlanSection> = map { section ->
  section.copy(strips = section.strips.filter { it.stripId !in stripIds })
}
  .filter { it.strips.isNotEmpty() }
