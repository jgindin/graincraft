package com.gindin.graincraft.core.fabrication

import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods

/** One cut-list line, as text cells under [CutListTable.headers]; [speciesId] is for a swatch. */
data class CutListRow(val speciesId: String, val cells: List<String>)

/** The cut list as the user reads it, with [legend] saying what W, H and L are. */
data class CutListTable(val headers: List<String>, val rows: List<CutListRow>, val legend: String)

/**
 * What the owner's own pieces give of a cut-list part: the [labels] of the pieces, none when it is
 * all to buy, and whether [someToBuy] of its copies are still to buy.
 */
data class PartFromPieces(val labels: List<String>, val someToBuy: Boolean)

private val HEADERS = listOf("Wood", "Qty", "Size (W × H × L)", "Mill from", "Panels")
private const val LEGEND =
  "W is across the board, H is up through its thickness before flattening, and L is along " +
    "the strip."

/**
 * The one way the cut list is written out: the editor's Lumber tab and the shop packet both show
 * these rows, so the screen and the printout cannot disagree about which face is which. A part
 * glued from two boards says so, and so does a part no stock is thick enough for. [fromPieces] is
 * what the owner's pieces give of each part, in the same order, and empty without a plan.
 */
fun cutListTable(
  parts: List<CutPart>,
  woods: Woods,
  formatter: UnitFormatter,
  fromPieces: List<PartFromPieces> = emptyList(),
): CutListTable {
  val rows = parts.mapIndexed { i, p ->
    // Strips are fitted to the 64th, and rounding each to the user's precision would add up across
    // a panel. A bevelled blank's cross-section comes from the angle, so its true size shows too.
    fun f(length: Length) =
      if (p.bevel != null) formatter.formatPrecise(length) else formatter.formatFine(length)
    val size = "${f(p.width)} × ${f(p.height)} × ${formatter.format(p.length)}"
    val stock =
      p.stock?.let {
        "${it.label} stock, ${f(p.fromThickness)} thick, rip ${f(p.ripWidth)}"
      }
    CutListRow(
      p.speciesId,
      listOf(
        woods.byId(p.speciesId)?.name ?: p.speciesId,
        p.count.toString(),
        if (p.laminated) "$size, glued from two boards" else size,
        millFrom(stock, fromPieces.getOrNull(i)),
        p.panelNames.joinToString(", "),
      ),
    )
  }
  return CutListTable(HEADERS, rows, LEGEND)
}

/** The owner's pieces, then [stock] for what they leave to buy; null is no stock thick enough. */
private fun millFrom(stock: String?, fromPieces: PartFromPieces?): String {
  val labels = fromPieces?.labels.orEmpty().joinToString(", ")
  val none = "no stock is thick enough: laminate or buy thicker stock"
  return when {
    labels.isEmpty() -> stock ?: none.replaceFirstChar { it.uppercase() }
    fromPieces?.someToBuy != true -> labels
    stock != null -> "$labels, and the rest from $stock"
    else -> "$labels. For the rest, $none"
  }
}
