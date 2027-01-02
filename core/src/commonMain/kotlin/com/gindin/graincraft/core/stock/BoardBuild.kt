package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.units.Length
import kotlinx.serialization.Serializable

/** Why a board no longer holds a piece it had claimed. */
@Serializable
enum class LostReason {
  RELEASED,
  CLAIMED_ELSEWHERE,
  CHANGED,
  REMOVED,
}

/**
 * What a board is to take from one piece. It is a claim on the whole piece until its cuts are
 * recorded, as a [BuildCut], or the claim is lost; a lost one is kept only to say why.
 */
@Serializable
data class BuildPiece(
  @Serializable(with = FilledSectionsSerializer::class) val sections: List<PlanSection>,
  val claimedAtMillis: Long,
  /**
   * The piece's [StockPiece.cutAtMillis] when it was claimed. While the two are equal nobody has
   * cut the piece since, which needs no comparing of two devices' clocks.
   */
  val pieceCutAtMillis: Long? = null,
  val lost: LostReason? = null,
) {
  val isClaim: Boolean
    get() = lost == null
}

/**
 * One time a piece was cut for a board. It is apart from the claims because the board may claim
 * what is left of the piece and cut it again.
 */
@Serializable
data class BuildCut(
  /** Random, so that what two devices record is never taken for one cut. */
  val id: String,
  val pieceId: String,
  /** The piece's size just before, which the sections were cut from. */
  val from: PieceSize,
  /** All that was sawn, spoiled strips too, so that what the cut left over stays right. */
  @Serializable(with = FilledSectionsSerializer::class) val sections: List<PlanSection>,
  /** The strips in the sections as they were needed then, as the board may want others by now. */
  val strips: List<StripNeed>,
  /** When the piece was claimed for it: of the board's claims on the piece, the one it ended. */
  val claimedAtMillis: Long,
  /** The [StockPiece.cutAtMillis] that the cut gave the piece. */
  val cutAtMillis: Long,
  /**
   * The strips that were spoiled. An id that no section has means nothing. A good strip that the
   * board doesn't want now is not among them, because a later change may want it again.
   */
  val spoiled: Set<Int> = emptySet(),
)

/**
 * A board that was started, with the strips it needed then. [designName] is for when the design is
 * gone. Each of the [strips] is in one live claim or held by one of the [cuts], or is missing.
 */
@Serializable
data class BoardBuild(
  val id: String,
  val designId: String,
  val designName: String,
  val startedAtMillis: Long,
  val builtAtMillis: Long? = null,
  val strips: List<StripNeed>,
  /** The claims, live and lost, by piece id. */
  val pieces: Map<String, BuildPiece>,
  val cuts: List<BuildCut> = emptyList(),
) {
  val inProgress: Boolean
    get() = builtAtMillis == null

  /** Whether this board goes before the [other] when both want one piece. */
  fun startedBefore(other: BoardBuild): Boolean = FIRST_STARTED.compare(this, other) < 0
}

internal val List<PlanSection>.placed: List<PlacedStrip>
  get() = flatMap { it.strips }

/**
 * What came out of a piece: [marked] is the size of the part that keeps the pencil mark, null when
 * the piece is used up, and [spoiled] the strips that have to be cut again from something else.
 *
 * @property stock how thick the piece counted, as [stockThickness] says, where that isn't what its
 *   own size says. A rack doesn't know the shop, which can surface rough lumber thicker than its
 *   name.
 */
data class RecordedCuts(
  val marked: PieceSize?,
  val leftovers: List<PieceSize> = emptyList(),
  val spoiled: Set<Int> = emptySet(),
  val stock: Length? = null,
)

/** The order that settles which of two boards goes first, on every device alike. */
internal val FIRST_STARTED = compareBy<BoardBuild>({ it.startedAtMillis }, { it.id })

/** The design's board in progress, or else the one built last. */
fun Rack.buildOf(designId: String): BoardBuild? {
  val builds = builds.filter { it.designId == designId }
  return builds.filter { it.inProgress }.minWithOrNull(FIRST_STARTED)
    ?: builds.maxWithOrNull(compareBy({ it.builtAtMillis }, { it.startedAtMillis }, { it.id }))
}

/**
 * Piece id to the board holding it. Two boards can claim one piece after a sync; the board started
 * first holds it.
 */
fun Rack.claims(): Map<String, BoardBuild> =
  builds
    .filter { it.inProgress }
    // The last of two entries for a piece counts, so the board started first comes last.
    .sortedWith(FIRST_STARTED.reversed())
    .flatMap { build -> build.pieces.filterValues { it.isClaim }.keys.map { it to build } }
    .toMap()

/** The pieces in the rack that no board holds, sorted by label. */
fun Rack.unclaimed(): List<StockPiece> {
  val claims = claims()
  return inRack().filter { it.id !in claims }
}

/** The strips in no live claim and held by no cut. */
fun BoardBuild.missing(): List<StripNeed> {
  val claimed = pieces.values.filter { it.isClaim }.flatMap { it.sections.placed }
  val held = claimed.map { it.stripId }.toSet() + heldStrips().keys
  return strips.filter { it.id !in held }
}

/**
 * The time for a new claim on a piece: [nowMillis], or just after the board's last claim on it
 * where the clock has stood still or gone back. So no two of its claims on one piece share a time,
 * and a cut's `claimedAtMillis` says which of them it ended without comparing two devices' clocks.
 */
internal fun BoardBuild.claimTime(pieceId: String, nowMillis: Long): Long {
  val cut = cuts.filter { it.pieceId == pieceId }.map { it.claimedAtMillis }
  val last = (cut + listOfNotNull(pieces[pieceId]?.claimedAtMillis)).maxOrNull()
  return timeAfter(last, nowMillis)
}

/**
 * The plan [build] is held to. A cut shows the piece at the size it was cut from, and a claim at
 * the size it has now, so a piece can be there more than once, its cuts first. A cut has every
 * strip that was sawn, also one that the board doesn't want now. A piece or strip that can't be
 * found, as a hand edit could leave, is not shown.
 */
fun Rack.planOf(build: BoardBuild): LumberPlan {
  val known = build.strips.map { it.id }.toSet()
  val planned =
    pieces.sortedWith(compareBy<StockPiece> { it.label }.thenBy { it.id }).flatMap { piece ->
      val cuts =
        build.cuts
          .filter { it.pieceId == piece.id }
          // Each claim on a piece is later than the last, which a cut's own time may not be.
          .sortedWith(compareBy({ it.claimedAtMillis }, { it.cutAtMillis }, { it.id }))
          .map { build.shown(it, piece) }
      val claim =
        build.pieces[piece.id]
          ?.takeIf { it.isClaim }
          ?.let { PlannedPiece(piece, it.sections.keeping(known)) }
      cuts + listOfNotNull(claim)
    }
  return LumberPlan(build.strips, planned, build.missing().sortedBy { it.id })
}

/**
 * The cuts [build] has that still serve if its board needs [strips] instead, and those as the
 * plan's own, numbered as [changeStrips] would. No claim is in it, as those are for the board as it
 * was.
 */
fun Rack.cutsServing(build: BoardBuild, strips: List<StripNeed>): LumberPlan {
  val changed = changeStrips(build.id, strips)
  val plan = changed.planOf(changed.builds.first { it.id == build.id })
  return plan.copy(pieces = plan.pieces.filter { it.gives.isNotEmpty() })
}

/** A cut of [piece] as it was made, with the [BuildCut.strips] it was made for. */
private fun BoardBuild.shown(cut: BuildCut, piece: StockPiece): PlannedPiece {
  // A damaged file may lack a strip, and without its length it can't be drawn.
  val sections = cut.sections.keeping(cut.strips.map { it.id }.toSet())
  val notHeld = sections.placed.map { it.stripId }.toSet() - held(cut)
  return PlannedPiece(piece.copy(size = cut.from), sections, cut = true, cut.strips, notHeld)
}

/** The sections with only the strips named, without those that are left empty. */
private fun List<PlanSection>.keeping(stripIds: Set<Int>): List<PlanSection> = map { section ->
  section.copy(strips = section.strips.filter { it.stripId in stripIds })
}
  .filter { it.strips.isNotEmpty() }

/** Whoever holds a piece gives it up for [reason], and it is free. */
fun Rack.loseClaims(pieceId: String, reason: LostReason): Rack = loseClaims(pieceId) { reason }

/** The claims on a piece are lost for the reason [why] gives, and stay where it gives none. */
internal fun Rack.loseClaims(pieceId: String, why: (BuildPiece) -> LostReason?): Rack =
  copy(
    builds =
      builds.map { build ->
        val held = build.pieces[pieceId]?.takeIf { build.inProgress && it.isClaim }
        val reason = held?.let(why)
        if (held == null || reason == null) build
        else build.copy(pieces = build.pieces + (pieceId to held.copy(lost = reason)))
      },
  )
