package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.design.EdgeProfile
import com.jaygindin.graincraft.core.fabrication.CutPart
import com.jaygindin.graincraft.core.fabrication.Lumber
import com.jaygindin.graincraft.core.fabrication.formatBoardFeet
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.roundToInt

private const val PERCENT = 100

// The stages that concern the whole board rather than one shop step: buying and milling the
// stock, preparing for glue-up, then the edge details and the finish once the board is to size.

internal fun buyAndMill(g: GuideContext, parts: List<CutPart>, lumber: Lumber): Stage {
  val buy =
    lumber.bySpecies.map { s ->
      val stocks =
        parts
          .filter { it.speciesId == s.speciesId }
          .mapNotNull { it.stock }
          .distinct()
          .sortedBy { it.quarters }
          .map { it.label }
      val stock = if (stocks.isEmpty()) "" else " in ${joinAnd(stocks)} stock"
      "Buy ${formatBoardFeet(s.boardFeet)} of ${g.name(s.speciesId)}$stock."
    }
  val waste = (g.profile.millingWaste * PERCENT).roundToInt()
  val total =
    "That is ${formatBoardFeet(lumber.total)} in all, with $waste% extra for defects and milling."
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
          "of one size at one machine setting so they match.",
      ),
    )
  val steps = (buy + total).map { StageStep.Text(it) } + millSteps(g, parts)
  return stage(StageKind.BUY_AND_MILL, "Buy and mill stock", steps, callouts)
}

/** One part's sentence when it is the only one, else a table of every part to mill. */
private fun millSteps(g: GuideContext, parts: List<CutPart>): List<StageStep> =
  if (parts.size == 1) {
    listOf(StageStep.Text(millSentence(g, parts.single())))
  } else {
    listOf(
      StageStep.Table(
        "Mill these parts:",
        listOf("Parts", "Wood", "Size", "For", "How"),
        parts.map { part ->
          listOf(
            "${part.count}",
            g.name(part.speciesId),
            millSize(g, part),
            panelsOf(part),
            millHow(g, part),
          )
        },
      ),
    )
  }

// A bevelled blank's cross-section comes from the angle, so it is shown to the 64th.
private fun millLength(g: GuideContext, part: CutPart, length: Length): String =
  if (part.bevel != null) g.fp(length) else g.f(length)

private fun millSize(g: GuideContext, part: CutPart): String =
  "${millLength(g, part, part.width)} × ${millLength(g, part, part.height)} × " + g.f(part.length)

private fun panelsOf(part: CutPart): String =
  "${if (part.panelNames.size == 1) "panel" else "panels"} ${part.panelNames.joinToString(", ")}"

private fun millHow(g: GuideContext, part: CutPart): String {
  fun f(length: Length) = millLength(g, part, length)
  val stock = part.stock
  val how =
    if (stock == null) {
      "No stock is that thick: laminate it from thinner boards or buy thicker stock."
    } else {
      "Plane ${stock.label} stock to ${f(part.fromThickness)}, then rip to ${f(part.ripWidth)}."
    }
  return if (part.laminated) "$how Face-glue in pairs." else how
}

private fun millSentence(g: GuideContext, part: CutPart): String {
  fun f(length: Length) = millLength(g, part, length)
  val head =
    "Mill ${plural(part.count, "${g.name(part.speciesId)} part")} ${millSize(g, part)} " +
      "(${panelsOf(part)})"
  val stock = part.stock
  val how =
    if (stock == null) {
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
