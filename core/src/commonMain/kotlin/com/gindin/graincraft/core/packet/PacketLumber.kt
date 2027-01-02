package com.gindin.graincraft.core.packet

import com.gindin.graincraft.core.guide.StageDiagramSvgBuilder
import com.gindin.graincraft.core.guide.cuttingDiagram
import com.gindin.graincraft.core.guide.cuttingSteps
import com.gindin.graincraft.core.guide.leavesText
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LabelledLeftovers
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.Shopping
import com.gindin.graincraft.core.stock.canGiveText
import com.gindin.graincraft.core.stock.notPlannedText
import com.gindin.graincraft.core.stock.textWithSurface
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods

/**
 * What the owner's lumber gives of a board, and what is left to buy.
 *
 * @property leftovers what each planned piece leaves.
 * @property shopping what is left to buy, or null when the board has changed since it was started
 *   and is to be planned again first. The board holds lumber for the strips it needed then, so
 *   nobody should buy any, and [plan] has only the cuts that are made.
 * @property held whether the pieces are claimed for the board, so that no other may use them.
 * @property offer what free pieces could give of the strips that a board in progress misses, or
 *   null when that is nothing. [shopping] leaves those strips out.
 * @property notPlanned says which strips are to buy although the owner has their wood
 *   ([notPlannedText]), or null when there are none.
 */
data class PacketLumber(
  val plan: LumberPlan,
  val leftovers: Map<PlannedPiece, LabelledLeftovers>,
  val shopping: Shopping?,
  val held: Boolean,
  val offer: LumberPlan?,
  val notPlanned: String?,
)

/** The Lumber tab says this too. */
const val EARLIER_VERSION = "This lumber plan is for an earlier version of the board."

/**
 * What other pieces could give, then how to cut each planned one, as the Lumber tab shows them.
 * Pieces that are cut already are left out, as the page is to work from, and with nothing else
 * there is no such section.
 */
internal fun fromYourLumber(
  lumber: PacketLumber,
  woods: Woods,
  profile: ShopProfile,
  formatter: UnitFormatter,
): String {
  val toCut = lumber.plan.pieces.filter { !it.cut }
  val offered = lumber.offer?.pieces.orEmpty()
  if (toCut.isEmpty() && offered.isEmpty() && lumber.shopping != null) return ""
  return section("From your lumber") {
    if (lumber.shopping == null) append("<p>$EARLIER_VERSION</p>\n")
    for (piece in offered) append("<p>${escapeHtml(canGiveText(piece))}</p>\n")
    if (!lumber.held) {
      // Kept with the first piece. The style is here so that the packet of a board with no lumber
      // has no rule it doesn't use.
      append("<p style=\"break-after: avoid; page-break-after: avoid\">")
      append("These pieces are not held for this board.</p>\n")
    }
    for (planned in toCut) append(pieceHtml(planned, lumber, woods, profile, formatter))
  }
}

/** One piece, printed on one page where it fits, as a stage is. */
private fun pieceHtml(
  planned: PlannedPiece,
  lumber: PacketLumber,
  woods: Woods,
  profile: ShopProfile,
  formatter: UnitFormatter,
): String = buildString {
  val piece = planned.piece
  val strips = lumber.plan.strips
  val leftovers = lumber.leftovers.getValue(planned)
  // Which board to fetch, and from where.
  val title =
    listOf(piece.label.toString(), piece.size.textWithSurface(formatter), piece.location).filter {
      it.isNotBlank()
    }
  appendLine("""<div class="stage">""")
  append("<h3>${escapeHtml(title.joinToString(" · "))}</h3>\n")
  val diagram = cuttingDiagram(planned, strips, woods, profile, formatter)
  append(StageDiagramSvgBuilder.svg(diagram, STAGE_PIXELS_PER_INCH) + "\n<ol>\n")
  for (step in cuttingSteps(planned, strips, leftovers, profile, formatter)) {
    append("<li>${escapeHtml(step.text)}")
    for (part in step.parts) append("<br>${escapeHtml(part)}")
    append("</li>\n")
  }
  append("</ol>\n")
  leavesText(leftovers, formatter)?.let { append("<p>${escapeHtml(it)}</p>\n") }
  append("</div>\n")
}
