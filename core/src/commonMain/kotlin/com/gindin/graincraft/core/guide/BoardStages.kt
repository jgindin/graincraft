package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.design.EdgeProfile
import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.units.Length

// The stages that concern the whole board rather than one shop step: milling the stock,
// preparing for glue-up, then the edge details and the finish once the board is to size.

internal fun mill(g: GuideContext, rows: List<MillRow>): Stage {
  val irritants = g.species.filter { g.woods.byId(it)?.irritant == true }
  val callouts =
    listOfNotNull(
      irritants
        .takeIf { it.isNotEmpty() }
        ?.let {
          Callout(
            CalloutKind.WARNING,
            "${g.names(it)} dust is an irritant: wear a respirator, run dust collection and " +
              "cover your skin while milling and sanding.",
          )
        },
      Callout(
        CalloutKind.TIP,
        "Let the lumber settle in your shop for a few days before milling, and mill every part " +
          "of one size at one machine setting where you can, so they match.",
      ),
    )
  return stage(StageKind.MILL, "Mill the stock", millSteps(g, rows), callouts)
}

/** One row's sentence when it is the only one, else a table of every part to mill. */
internal fun millSteps(g: GuideContext, rows: List<MillRow>): List<StageStep> =
  if (rows.size == 1) {
    listOf(StageStep.Text(millSentence(g, rows.single())))
  } else {
    listOf(
      StageStep.Table(
        "Mill these parts:",
        listOf("Parts", "Wood", "Size", "For", "How"),
        rows.map { row ->
          val part = row.part
          listOf(
            "${row.count}",
            g.name(part.speciesId),
            millSize(g, part),
            panelsOf(part),
            millHow(g, row),
          )
        },
      ),
    )
  }

// Strips are fitted to the 64th, and rounding each to the user's precision would add up across a
// panel. A bevelled blank's cross-section comes from the angle, so its true size shows too.
private fun millLength(g: GuideContext, part: CutPart, length: Length): String =
  if (part.bevel != null) g.fp(length) else g.fine(length)

private fun millSize(g: GuideContext, part: CutPart): String =
  "${millLength(g, part, part.width)} × ${millLength(g, part, part.height)} × " + g.f(part.length)

private fun panelsOf(part: CutPart): String =
  "${if (part.panelNames.size == 1) "panel" else "panels"} ${part.panelNames.joinToString(", ")}"

/**
 * Points to the piece's own steps, the one place that says how to cut it: strips of several parts
 * may share a crosscut, which every part's row would otherwise ask for again. The heading is that
 * of the Lumber tab and of the shop packet. Strips that are cut have nothing left to do to them,
 * and the row only says where they are from.
 */
private fun pieceHow(from: PieceStrips): String {
  val strips = byLetter(from.stripIds)
  val are = if (from.stripIds.size == 1) "is" else "are"
  return if (from.cut) "$strips $are already cut, from ${from.piece.label}."
  else "cut $strips from ${from.piece.label}, by its steps under \"From your lumber\"."
}

private fun millHow(g: GuideContext, row: MillRow): String {
  val part = row.part
  fun f(length: Length) = millLength(g, part, length)
  val stock = part.stock
  val how =
    if (row.from != null) {
      pieceHow(row.from).replaceFirstChar { it.uppercase() }
    } else if (stock == null) {
      "No stock is that thick: laminate it from thinner boards or buy thicker stock."
    } else {
      "Plane ${stock.label} stock to ${f(part.fromThickness)}, then rip to ${f(part.ripWidth)}."
    }
  return if (part.laminated) "$how Face-glue in pairs." else how
}

private fun millSentence(g: GuideContext, row: MillRow): String {
  val part = row.part
  fun f(length: Length) = millLength(g, part, length)
  val what =
    "${plural(row.count, "${g.name(part.speciesId)} part")} ${millSize(g, part)} " +
      "(${panelsOf(part)})"
  val head = if (row.from?.cut == true) what else "Mill $what"
  val stock = part.stock
  val how =
    if (row.from != null) {
      ": ${pieceHow(row.from)}"
    } else if (stock == null) {
      ": no stock in your shop profile is that thick, so laminate it from thinner boards or " +
        "buy thicker stock."
    } else {
      ": plane ${stock.label} stock to ${f(part.fromThickness)}, then rip to " +
        "${f(part.ripWidth)}."
    }
  val laminated =
    if (part.laminated) " Face-glue them in pairs to make the strips too wide for one board."
    else ""
  return head + how + laminated
}

internal fun prepare(g: GuideContext): Stage {
  val oily = g.species.filter { g.woods.byId(it)?.oily == true }
  val bleeds = g.species.filter { g.woods.byId(it)?.bleedsColor == true }
  val steps =
    listOfNotNull(
      "Have clamps and cauls ready before you open the glue.",
      "Use ${g.profile.glue}.",
      oily
        .takeIf { it.isNotEmpty() }
        ?.let {
          "Right before glue-up, wipe the gluing faces of ${g.names(it)} with acetone and let " +
            "them flash off for a few minutes; the natural oils otherwise keep glue from bonding."
        },
      bleeds
        .takeIf { it.isNotEmpty() }
        ?.let {
          "${g.names(it)} bleeds colour into lighter woods: glue up, then wipe off the " +
            "squeeze-out promptly with a damp cloth rather than letting it dry."
        },
    )
  val tip =
    Callout(
      CalloutKind.TIP,
      "Draw a pencil triangle across each panel's strips, so their order and which way up they " +
        "go are obvious at a glance.",
    )
  return stage(StageKind.PREPARE, "Prepare for glue-up", steps, listOf(tip))
}

/**
 * The groove goes first, while the edges are square and give the router a flat fence. Feet go on
 * after the finish, so they are the finish stage's last step.
 */
internal fun edgeDetails(g: GuideContext): Stage? {
  val e = g.design.edges
  val steps =
    listOfNotNull(
      e.juiceGroove?.let {
        "Rout the juice groove ${g.f(it.width)} wide and ${g.f(it.depth)} deep, ${g.f(it.inset)} " +
          "in from the edge, against an edge guide or a template."
      },
      if (e.cornerRadius > Length.ZERO) {
        "Round the corners to a ${g.f(e.cornerRadius)} radius, routing or sanding to a template."
      } else null,
      when (e.edgeProfile) {
        EdgeProfile.NONE -> null
        EdgeProfile.CHAMFER ->
          "Rout a ${g.f(e.edgeProfileSize)} chamfer along the top and bottom edges."
        EdgeProfile.ROUNDOVER ->
          "Rout a ${g.f(e.edgeProfileSize)} roundover along the top and bottom edges."
      },
      if (e.fingerGrips) "Rout the finger grips into both ends." else null,
    )
  if (steps.isEmpty()) return null
  val callouts =
    listOf(
      Callout(
        CalloutKind.WARNING,
        "Clamp the board down or work on a router table with a fence, and keep your hands well " +
          "clear of the bit.",
      ),
      Callout(
        CalloutKind.TIP,
        "Take several shallow passes; deep cuts burn and tear out, worst on end grain.",
      ),
    )
  return stage(StageKind.EDGE_DETAILS, "Edge details", steps, callouts)
}

internal fun finish(g: GuideContext): Stage {
  val steps =
    listOfNotNull(
      "Sand every face and edge through the grits to 220, wipe with a damp cloth to raise the " +
        "grain, and sand lightly again once dry.",
      "Flood the board with mineral oil, let it soak in, and wipe off the excess. Repeat until it " +
        "stops soaking in.",
      "Finish with a mineral oil and beeswax board butter, buffed in.",
      if (g.design.edges.feet) "Attach four rubber feet to the bottom, near the corners." else null,
    )
  val tip =
    Callout(
      CalloutKind.TIP,
      "Re-oil whenever the board looks dry, and wash it by hand: never in the dishwasher.",
    )
  return stage(StageKind.FINISH, "Finish", steps, listOf(tip))
}
