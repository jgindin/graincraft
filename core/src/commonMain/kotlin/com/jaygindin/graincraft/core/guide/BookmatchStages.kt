package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.recipe.MilledPart
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.shop.FlatteningTool
import com.jaygindin.graincraft.core.units.Length

// A bookmatch's own stages: the blank resawn on the bandsaw, the sawn faces planed, and the halves
// opened like a book and glued. Flattening and trimming read as any long-grain board's.

/**
 * A blank `width` wide, `thickness` thick and `length` long, resawn into two halves `sawnHalf`
 * thick, which is also how far the fence stands from the blade, each then planed `cleanup` to
 * `planed`.
 */
internal data class ResawnBlank(
  val speciesId: String,
  /** Which way the blank's heart side faces before it is sawn. */
  val heartUp: Boolean?,
  val width: Length,
  val thickness: Length,
  val length: Length,
  val kerf: Length,
  val sawnHalf: Length,
  val cleanup: Length,
) {
  val planed: Length
    get() = sawnHalf - cleanup
}

/** One piece of the opened book, in glue-up order: a half, or the seam strip. */
internal data class BookPiece(val strip: GuideStrip, val half: BookHalf?)

internal enum class BookHalf {
  BOTTOM,
  TOP,
}

/**
 * The book glued as `panel`, made as `subPanels` (more than one when it is too wide for `tool`),
 * from `pieces` in glue-up order.
 */
internal data class Book(
  val panel: GuidePanel,
  val subPanels: List<GuidePanel>,
  val pieces: List<BookPiece>,
  val groups: List<List<Int>>,
  val tool: FlatteningTool,
)

/**
 * Reads a bookmatch's resaw and book glue-up from a recipe. `partOf` gives the milled part of a
 * milled strip's assembly, `toolOf` the tool that flattens a panel, and `register` records each
 * panel the book makes, so the flattening and trim stages find it by name.
 */
internal class BookReader(
  private val partOf: (String) -> MilledPart?,
  private val toolOf: (String) -> FlatteningTool,
  private val register: (GuidePanel) -> Unit,
) {
  /** Each resawn half, with the blank it was sawn from and which half it is. */
  private val halves = HashMap<String, Pair<ResawnBlank, BookHalf>>()

  /** Sawing the blank, then planing the halves' sawn faces. */
  fun resawStages(g: GuideContext, step: Step.Resaw): List<Stage> {
    val part = checkNotNull(partOf(step.from)) { "${step.from} is not a milled blank" }
    val blank =
      ResawnBlank(
        part.speciesId,
        part.strips.first().heartUp,
        part.width,
        part.height,
        part.length,
        step.kerf,
        step.sawnHalf(part.height),
        step.cleanup,
      )
    // A resaw names its top half, then its bottom half.
    step.names.zip(listOf(BookHalf.TOP, BookHalf.BOTTOM)) { name, side ->
      halves[name] = blank to side
    }
    return listOf(resaw(g, blank), planeSawnFaces(g, blank))
  }

  /**
   * The halves and any seam strip glued as a book, after any split. The halves keep the blank's
   * width and the seam strip its own; all are as thick as the planed halves.
   */
  fun openTheBook(g: GuideContext, steps: List<Step>): Stage {
    val glue = steps.filterIsInstance<Step.Glue>().single()
    val split = steps.filterIsInstance<Step.Split>().singleOrNull()
    val pieces =
      glue.placements.map { p ->
        // A half or board turned over in the cross-section shows its heart side the other way.
        fun placed(heartUp: Boolean?) = heartUp?.let { it != (p.transform.d < 0) }
        val half = halves[p.assembly]
        if (half != null) {
          val (blank, side) = half
          BookPiece(GuideStrip(blank.speciesId, blank.width, placed(blank.heartUp)), side)
        } else {
          val part = checkNotNull(partOf(p.assembly)) { "${p.assembly} is not milled" }
          val heartUp = placed(part.strips.first().heartUp)
          BookPiece(GuideStrip(part.speciesId, part.width, heartUp), null)
        }
      }
    val blank = halves.getValue(glue.placements.first().assembly).first
    fun panel(name: String, group: List<Int>, parent: String) =
      GuidePanel(
          name,
          mortar = false,
          strips = group.map { pieces[it].strip },
          millHeight = blank.planed,
          length = blank.length,
          parent = parent,
        )
        .also(register)
    val whole = panel(glue.into, pieces.indices.toList(), glue.into)
    val groups = split?.groups ?: listOf(pieces.indices.toList())
    val subPanels = split?.let { s -> s.names.zip(s.groups) { n, grp -> panel(n, grp, s.panel) } }
    val tool = toolOf(subPanels?.first()?.name ?: glue.into)
    return openTheBook(g, Book(whole, subPanels ?: listOf(whole), pieces, groups, tool))
  }
}

internal fun resaw(g: GuideContext, blank: ResawnBlank): Stage {
  val steps =
    listOf(
      "Stand the ${g.name(blank.speciesId)} blank on edge on the bandsaw, against a tall fence " +
        "set ${g.fine(blank.sawnHalf)} from the blade: half the blank's ${g.fine(blank.thickness)} " +
        "less half the ${g.fine(blank.kerf)} kerf.",
      "Resaw it down the middle of its thickness into two halves, each " +
        "${g.fine(blank.sawnHalf)} thick.",
      "Mark the two sawn faces, and keep the halves together the way they came off the saw: the " +
        "sawn faces become the board's top.",
    )
  val callouts =
    listOf(
      Callout(
        CalloutKind.WARNING,
        "Use a sharp, wide resaw blade and push the end of the blank through with a push block; " +
          "keep your hands out of the blade's path.",
      ),
      Callout(
        CalloutKind.TIP,
        "Feed slowly and steadily. If the blade drifts, angle the fence to match it rather than " +
          "steering the blank.",
      ),
    )
  return stage(StageKind.RESAW, "Resaw the blank", steps, callouts, resawDiagram(g, blank))
}

internal fun planeSawnFaces(g: GuideContext, blank: ResawnBlank): Stage {
  val steps =
    listOf(
      "Plane the sawn face of each half, sawn face up, taking ${g.fine(blank.cleanup)} off, until " +
        "each half is ${g.fine(blank.planed)} thick.",
    )
  val tip =
    Callout(
      CalloutKind.TIP,
      "Plane both halves at one setting, so they end the same thickness and meet flush.",
    )
  return stage(StageKind.PLANE_SAWN_FACES, "Plane the sawn faces", steps, listOf(tip))
}

internal fun openTheBook(g: GuideContext, book: Book): Stage {
  val seam = book.pieces.firstOrNull { it.half == null }?.strip
  val steps = mutableListOf<String>()
  steps +=
    "Open the halves like a book: turn the top half over about the edge that meets the seam, " +
      "so both sawn faces are up and the figure mirrors across the seam."
  // Sub-panels that are each one piece leave nothing to glue or clamp before they are joined.
  val glued = book.groups.any { it.size > 1 }
  if (book.subPanels.size > 1) {
    steps +=
      "The board is made as ${book.subPanels.size} sub-panels " +
        "(${joinAnd(book.subPanels.map { it.name })}), each narrow enough for the " +
        "${g.tool(book.tool)}; they are joined after flattening."
    steps += subPanelGlueStep(book)
  } else if (seam != null) {
    steps +=
      "Glue the two halves with the ${g.f(seam.millWidth)} ${g.name(seam.speciesId)} seam strip " +
        "between them: half, seam, half, ${g.f(book.panel.width)} wide."
  } else {
    steps += "Glue the two halves edge to edge, ${g.f(book.panel.width)} wide."
  }
  steps += bookArcsStep(seam)
  if (glued) {
    steps +=
      "Clamp with even pressure until glue beads along every joint, and let it cure as the " +
        "glue's label says."
  }
  val lineUp =
    Callout(
      CalloutKind.TIP,
      "Line the halves up end to end as they lay in the blank, so the figure meets at the seam.",
    )
  val clamps =
    Callout(
      CalloutKind.TIP,
      "Alternate clamps above and below the panel, and use cauls, so it stays flat.",
    )
  val callouts = listOfNotNull(lineUp, clamps.takeIf { glued })
  return stage(
    StageKind.OPEN_THE_BOOK,
    "Open the book and glue",
    steps,
    callouts,
    bookDiagram(g, book),
  )
}

/** Which sub-panels to glue up and from what, and which are a single piece already. */
private fun subPanelGlueStep(book: Book): String {
  val (several, single) = book.subPanels.zip(book.groups).partition { (_, group) -> group.size > 1 }
  val alone = single.map { (panel, group) ->
    "${panel.name} is ${pieceName(book.pieces[group[0]])}"
  }
  if (several.isEmpty()) {
    return "${joinAnd(alone)}; each is a single piece, so there is nothing to glue until they " +
      "are joined."
  }
  val glue =
    several.joinToString(" ") { (panel, group) ->
      "Glue up ${panel.name} from ${joinAnd(group.map { pieceName(book.pieces[it]) })}."
    }
  return if (alone.isEmpty()) glue else "$glue ${joinAnd(alone)}, a single piece."
}

/**
 * What the book diagram's arcs show. A seam strip is too narrow for its arc to be read, so which
 * way up it goes is said in words too.
 */
private fun bookArcsStep(seam: GuideStrip?): String {
  val arcs = "The arcs in the diagram show which way the growth rings curve on each end"
  val heartUp = seam?.heartUp ?: return "$arcs."
  val (side, place) = if (heartUp) "up" to "on top" else "down" to "underneath"
  return "$arcs: lay the seam strip heart side $side, with the face that was toward the tree's " +
    "pith $place."
}

private fun pieceName(piece: BookPiece): String =
  when (piece.half) {
    BookHalf.BOTTOM -> "the bottom half"
    BookHalf.TOP -> "the top half"
    null -> "the seam strip"
  }

/**
 * The blank's end as it stands on the bandsaw table: the fence on the left, the blank against it,
 * and the cut down its middle, with the fence's distance from the blade measured.
 */
private fun resawDiagram(g: GuideContext, blank: ResawnBlank): Diagram {
  val top = MARGIN + LABEL_HEIGHT
  val x0 = MARGIN
  val thickness = blank.thickness.inches
  val height = blank.width.inches
  val blade = x0 + blank.sawnHalf.inches
  val kerf = blank.kerf.inches
  val elements =
    listOf(
      DiagramElement.Text(x0, MARGIN + LABEL_HEIGHT / 2, "Fence"),
      DiagramElement.Line(x0, top - LABEL_HEIGHT / 2, x0, top + height),
      DiagramElement.Box(x0, top, thickness, height, colour(g, blank.speciesId), null),
      DiagramElement.Line(blade + kerf / 2, top, blade + kerf / 2, top + height, dashed = true),
      DiagramElement.Dimension(
        x0,
        top + height + DIMENSION_GAP,
        blade,
        top + height + DIMENSION_GAP,
        g.fine(blank.sawnHalf),
      ),
      DiagramElement.Dimension(
        x0,
        top + height + DIMENSION_GAP * 2,
        x0 + thickness,
        top + height + DIMENSION_GAP * 2,
        g.f(blank.thickness),
      ),
    )
  val legend = listOf(LegendEntry(colour(g, blank.speciesId), g.name(blank.speciesId)))
  return Diagram(
    thickness + 2 * MARGIN + LABEL_HEIGHT,
    top + height + DIMENSION_GAP * 2 + MARGIN,
    elements,
    legend,
  )
}

/**
 * The opened book's cross-section in glue-up order, the top half hatched as the one turned over,
 * with the panel's width measured.
 */
private fun bookDiagram(g: GuideContext, book: Book): Diagram {
  val top = MARGIN + LABEL_HEIGHT
  val height = book.panel.millHeight.inches
  val elements = mutableListOf<DiagramElement>()
  var x = MARGIN
  for (piece in book.pieces) {
    val w = piece.strip.millWidth.inches
    val fill = colour(g, piece.strip.speciesId)
    val turned = piece.half == BookHalf.TOP
    elements += DiagramElement.Box(x, top, w, height, fill, null, hatched = turned)
    piece.strip.heartUp?.let { elements += DiagramElement.Arc(x, top, w, height, it, fill) }
    x += w
  }
  val dimensionY = top + height + DIMENSION_GAP
  elements += DiagramElement.Dimension(MARGIN, dimensionY, x, dimensionY, g.f(book.panel.width))
  val noteY = dimensionY + DIMENSION_GAP + LABEL_HEIGHT
  elements += DiagramElement.Text(MARGIN, noteY, "The hatched half is turned over.")
  val legend =
    book.pieces.map { it.strip.speciesId }.distinct().map { LegendEntry(colour(g, it), g.name(it)) }
  return Diagram(x + MARGIN, noteY + MARGIN, elements, legend)
}
