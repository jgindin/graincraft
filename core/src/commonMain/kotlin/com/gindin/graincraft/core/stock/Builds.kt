package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.shop.ShopProfile

/** Starts a board of [design], claiming the pieces of [plan], which was made for all its strips. */
fun Rack.start(id: String, design: BoardDesign, plan: LumberPlan, nowMillis: Long): Rack {
  require(builds.none { it.designId == design.id && it.inProgress }) {
    "${design.name} is in progress"
  }
  require(plan.strips.distinctBy { it.id }.size == plan.strips.size) { "two strips share an id" }
  val build = BoardBuild(id, design.id, design.name, nowMillis, null, plan.strips, emptyMap())
  return copy(builds = builds + build).claim(id, plan, nowMillis)
}

/**
 * Claims the pieces of [plan], which was made for strips the board is still missing. The plan can
 * be a moment old, so it is checked against the rack as it is now.
 */
fun Rack.claim(buildId: String, plan: LumberPlan, nowMillis: Long): Rack {
  val build = inProgress(buildId)
  val placed = plan.pieces.flatMap { it.sections }.placed.map { it.stripId }
  require(placed.toSet().size == placed.size) { "the plan gives a strip twice" }
  val needs = plan.strips.associateBy { it.id }
  val missing = build.missing().toSet()
  require(placed.all { id -> needs[id]?.let { it in missing } == true }) {
    "the plan gives a strip the board doesn't need"
  }
  require(plan.pieces.distinctBy { it.piece.id }.size == plan.pieces.size) {
    "the plan names a piece twice"
  }
  val offered = unclaimed().associateBy { it.id }
  for ((piece) in plan.pieces) {
    // The sections fitted the size they were planned for, so at that size they still do.
    require(offered[piece.id]?.size == piece.size) { "${piece.label} is taken or has changed" }
  }
  val claimed =
    plan.pieces.associate { (piece, sections) ->
      // The plan's copy of the piece may be from before a cut that left its size as it was.
      val cutAt = offered.getValue(piece.id).cutAtMillis
      piece.id to BuildPiece(sections, build.claimTime(piece.id, nowMillis), cutAt)
    }
  return replaced(build.copy(pieces = build.pieces + claimed))
}

/**
 * The board now needs [strips]. Those already cut that serve are kept, in the order of [strips] and
 * with ids of the board's own, and every claim is released. It is the first half of planning again,
 * and quick, so that the plan for what is then [missing] can be made on a copy of the rack. Both
 * are then saved in one change: this on the rack as it is by then, and [claim], which refuses the
 * plan if it no longer fits.
 */
fun Rack.changeStrips(buildId: String, strips: List<StripNeed>): Rack {
  val build = inProgress(buildId)
  val released =
    build.pieces.mapValues { (_, piece) ->
      if (piece.isClaim) piece.copy(lost = LostReason.RELEASED) else piece
    }
  return replaced(build.copy(strips = build.numbered(strips), pieces = released))
}

/** Gives up a claim. Its strips are needed again, and the record says why. */
fun Rack.release(buildId: String, pieceId: String, reason: LostReason): Rack {
  val build = inProgress(buildId)
  val held = build.pieces[pieceId]
  require(held?.isClaim == true) { "the board doesn't hold that piece" }
  return replaced(build.copy(pieces = build.pieces + (pieceId to held.copy(lost = reason))))
}

/**
 * Releases the claim on a piece that was just edited or removed, when it is gone or its strips
 * can't be cut from it any more. Other claims are not looked at: one that a change in the shop has
 * made too tight stays until the board is planned again.
 */
fun Rack.releaseMisfits(pieceId: String, profile: ShopProfile): Rack {
  val piece = inRack().find { it.id == pieceId }
  return loseClaims(pieceId) { held ->
    when {
      piece == null -> LostReason.REMOVED
      piece.size.usable(profile).holds(held.sections, profile.kerf) -> null
      else -> LostReason.CHANGED
    }
  }
}

/**
 * Records the cuts of a piece the board holds, by [Rack.cut]'s rules. The claim becomes a
 * [BuildCut] that names the spoiled strips, and what is left is lumber for any board, this one too.
 */
fun Rack.recordCuts(
  buildId: String,
  pieceId: String,
  cuts: RecordedCuts,
  newId: () -> String,
  nowMillis: Long,
): Rack {
  val build = inProgress(buildId)
  require(claims()[pieceId]?.id == buildId) { "the board doesn't hold that piece" }
  val piece = requireNotNull(pieces.find { it.id == pieceId }) { "no piece $pieceId" }
  val claim = build.pieces.getValue(pieceId)
  val strips = claim.sections.placed.map { it.stripId }.toSet()
  require(strips.containsAll(cuts.spoiled)) { "a spoiled strip isn't from that piece" }
  val spent = build.copy(pieces = build.pieces - pieceId)
  val rack =
    replaced(spent)
      // A board on another device may have claimed it too, for strips it no longer has.
      .loseClaims(pieceId, LostReason.CLAIMED_ELSEWHERE)
      .cut(pieceId, cuts.marked, cuts.leftovers, newId, nowMillis)
  val cut =
    BuildCut(
      newId(),
      pieceId,
      piece.size,
      claim.sections,
      build.strips.filter { it.id in strips },
      claim.claimedAtMillis,
      requireNotNull(rack.pieces.first { it.id == pieceId }.cutAtMillis),
      cuts.spoiled,
    )
  return rack.replaced(spent.copy(cuts = spent.cuts + cut))
}

/** Makes a board in progress a design again: its record goes, and pieces already cut stay cut. */
fun Rack.stop(buildId: String): Rack = copy(builds = builds - inProgress(buildId))

fun Rack.markBuilt(buildId: String, nowMillis: Long): Rack {
  val build = inProgress(buildId)
  require(build.pieces.values.none { it.isClaim }) { "${build.designName} still holds lumber" }
  return replaced(build.copy(builtAtMillis = nowMillis))
}

private fun Rack.inProgress(buildId: String): BoardBuild =
  requireNotNull(builds.find { it.id == buildId && it.inProgress }) { "no board in progress" }

private fun Rack.replaced(build: BoardBuild): Rack =
  copy(builds = builds.map { if (it.id == build.id) build else it })
