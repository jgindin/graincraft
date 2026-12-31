package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Leftovers
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.PlanSection
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.leftovers
import com.gindin.graincraft.core.stock.text
import com.gindin.graincraft.core.stock.usable
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Rgb
import com.gindin.graincraft.core.wood.Woods

/**
 * How to break down a planned piece, a section at a time: crosscut it, plane it, rip its strips,
 * then plane and cut to length the strips smaller than the section. [strips] holds at least those
 * the piece gives.
 */
fun cuttingSteps(planned: PlannedPiece, strips: List<StripNeed>, f: UnitFormatter): List<String> {
  val byId = strips.associateBy { it.id }
  return planned.sections.flatMapIndexed { i, section ->
    val steps = sectionSteps(planned.piece.size, section, byId, f)
    if (planned.sections.size == 1) steps
    else listOf("Section ${i + 1}: ${steps.first()}") + steps.drop(1)
  }
}

private fun sectionSteps(
  size: PieceSize,
  section: PlanSection,
  strips: Map<Int, StripNeed>,
  f: UnitFormatter,
): List<String> = buildList {
  if (section.length < size.length) {
    add("Crosscut ${f.format(section.length)} from the end without the label.")
  }
  val planedTo = f.formatFine(section.planedTo)
  when (val t = size.thickness) {
    is PieceThickness.Rough -> add("Joint one edge, and plane to $planedTo.")
    is PieceThickness.Surfaced -> if (t.thickness > section.planedTo) add("Plane to $planedTo.")
  }
  val rips =
    section.strips
      .groupBy { it.rip }
      .map { (rip, alike) -> "${stripCount(alike.size)} ${f.formatFine(rip)} wide" }
  add("Rip ${listed(rips, " and ")}.")
  section.strips
    .filter { it.thickness < section.planedTo }
    .groupBy { it.rip to it.thickness }
    .forEach { (cross, alike) ->
      val (rip, thickness) = cross
      val which = if (alike.size == 1) "strip" else "strips"
      add("Plane the ${f.formatFine(rip)} $which to ${f.formatFine(thickness)} thick.")
    }
  section.strips
    .map { strips.getValue(it.stripId).length }
    .filter { it < section.length }
    .groupingBy { it }
    .eachCount()
    .forEach { (length, n) -> add("Cut ${stripCount(n)} to ${f.format(length)} long.") }
}

private fun stripCount(n: Int): String = if (n == 1) "1 strip" else "$n strips"

/** `a`, `a and b` or `a, b and c`, with [last] before the final item. */
private fun listed(items: List<String>, last: String): String =
  if (items.size == 1) items.single()
  else items.dropLast(1).joinToString(", ") + last + items.last()

/** The sizes of what is left, the end first; null when nothing is. */
fun leavesText(leftovers: Leftovers, f: UnitFormatter): String? {
  val sizes = (listOf(leftovers.end) + leftovers.edges).filterNotNull().map { it.text(f) }
  return if (sizes.isEmpty()) null else "Leaves ${listed(sizes, ", and ")}"
}

/** Far enough under the sections' sizes that the whole length's label has a row of its own. */
private const val LENGTH_DROP = 4 * DIMENSION_GAP

/**
 * The piece's wide face, its length across with the labelled end at the left. Sections are cut from
 * the right, so the end left over keeps the label. A strip's box carries its id in [strips] plus
 * one, since people count from 1; the leftovers are hatched, and what is lost to the saw, the
 * jointed edge and the ends of short strips is left blank.
 */
fun cuttingDiagram(
  planned: PlannedPiece,
  strips: List<StripNeed>,
  woods: Woods,
  profile: ShopProfile,
  f: UnitFormatter,
): Diagram {
  val size = planned.piece.size
  val face =
    Face(
      strips.associate { it.id to it.length },
      woods.byId(planned.piece.woodId)?.raw?.base,
      // A rough board's allowance comes off the edge that is jointed.
      size.width - size.usable(profile).width,
      profile.kerf,
    )
  val top = MARGIN + LABEL_HEIGHT
  val bottom = top + size.width.inches
  val right = MARGIN + size.length.inches
  val sectionY = bottom + DIMENSION_GAP
  val left = leftovers(size, planned.sections, profile)
  val elements =
    mutableListOf<DiagramElement>(
      DiagramElement.Text(MARGIN, MARGIN + LABEL_HEIGHT / 2, planned.piece.label.toString()),
    )
  left.end?.let { elements += face.leftover(Length.ZERO, Length.ZERO, it) }
  var end = size.length
  for ((section, edge) in planned.sections.zip(left.edges)) {
    val start = end - section.length
    elements += face.section(section, edge, end)
    if (start > Length.ZERO) {
      val cut = MARGIN + maxOf(start - profile.kerf / 2, Length.ZERO).inches
      elements += DiagramElement.Line(cut, top, cut, bottom, dashed = true)
    }
    elements +=
      DiagramElement.Dimension(
        MARGIN + start.inches,
        sectionY,
        MARGIN + end.inches,
        sectionY,
        f.format(section.length),
      )
    end = start - profile.kerf
  }
  val lengthY = sectionY + LENGTH_DROP
  val widthX = right + DIMENSION_GAP
  elements += DiagramElement.Dimension(MARGIN, lengthY, right, lengthY, f.format(size.length))
  elements += DiagramElement.Dimension(widthX, top, widthX, bottom, f.format(size.width))
  return Diagram(widthX + MARGIN, lengthY + MARGIN, elements)
}

/**
 * The boxes on a piece's face, each placed by how far it is along the board from the labelled end
 * and across it from the top.
 */
private class Face(
  private val lengths: Map<Int, Length>,
  private val fill: Rgb?,
  private val jointed: Length,
  private val kerf: Length,
) {
  /** The strips of the section ending at [end], then its [edge] offcut beyond the last rip. */
  fun section(section: PlanSection, edge: PieceSize?, end: Length): List<DiagramElement.Box> {
    var y = jointed
    val strips =
      section.strips.map { strip ->
        val length = lengths.getValue(strip.stripId)
        val box = box(end - length, y, length, strip.rip, "${strip.stripId + 1}")
        y += strip.rip + kerf
        box
      }
    return strips + listOfNotNull(edge?.let { leftover(end - section.length, y, it) })
  }

  fun leftover(x: Length, y: Length, size: PieceSize): DiagramElement.Box =
    box(x, y, size.length, size.width, null).copy(hatched = true)

  private fun box(x: Length, y: Length, w: Length, h: Length, label: String?) =
    DiagramElement.Box(
      MARGIN + x.inches,
      MARGIN + LABEL_HEIGHT + y.inches,
      w.inches,
      h.inches,
      fill,
      label,
    )
}
