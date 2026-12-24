package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.wood.Rgb

/**
 * One shape in a build diagram, in inches from the diagram's top-left corner. Diagrams are drawn on
 * screen and as SVG, so the coordinates are plain numbers rather than `Length`s.
 */
sealed interface DiagramElement {
  /** A rectangle; a null `fill` is an outline only, and `hatched` marks a rotated slice. */
  data class Box(
    val x: Double,
    val y: Double,
    val w: Double,
    val h: Double,
    val fill: Rgb?,
    val label: String?,
    val hatched: Boolean = false,
  ) : DiagramElement

  /**
   * A closed shape through `points` in order, for pieces that are not rectangles, such as a
   * bevelled strip's cross-section; the fill, label and hatching mean what they do on a [Box].
   */
  data class Polygon(
    val points: List<Pair<Double, Double>>,
    val fill: Rgb?,
    val label: String?,
    val hatched: Boolean = false,
  ) : DiagramElement

  data class Line(
    val x1: Double,
    val y1: Double,
    val x2: Double,
    val y2: Double,
    val dashed: Boolean = false,
  ) : DiagramElement

  data class Text(val x: Double, val y: Double, val text: String) : DiagramElement

  /** A measured distance from one point to another, with its formatted length as `label`. */
  data class Dimension(
    val x1: Double,
    val y1: Double,
    val x2: Double,
    val y2: Double,
    val label: String,
  ) : DiagramElement
}

/** One species in a diagram's legend; a null `fill` is drawn as an outline only. */
data class LegendEntry(val fill: Rgb?, val name: String)

/**
 * A build diagram `width × height` inches. The `legend` is kept apart from the drawing, so each
 * renderer lays its names out in the text it really draws rather than in guessed inches.
 */
data class Diagram(
  val width: Double,
  val height: Double,
  val elements: List<DiagramElement>,
  val legend: List<LegendEntry> = emptyList(),
)

enum class CalloutKind {
  WARNING,
  TIP,
}

/** A highlighted note on a stage: a safety `WARNING` or a piece of shop advice. */
data class Callout(val kind: CalloutKind, val text: String)

enum class StageKind {
  BUY_AND_MILL,
  PREPARE,
  RIP_BEVELS,
  RESAW,
  PLANE_SAWN_FACES,
  OPEN_THE_BOOK,
  GLUE_PANELS,
  FLATTEN_PANELS,
  CROSSCUT,
  RIP_ASSEMBLY,
  ARRANGE_AND_GLUE,
  FLATTEN_BOARD,
  TRIM,
  EDGE_DETAILS,
  FINISH,
}

/** One step of a stage: a sentence, or a table that lists parts the way a bench check wants. */
sealed interface StageStep {
  data class Text(val text: String) : StageStep

  /** `intro` is the sentence above the table; every row has one cell per column. */
  data class Table(val intro: String, val columns: List<String>, val rows: List<List<String>>) :
    StageStep {
    init {
      require(rows.all { it.size == columns.size }) { "Every row needs one cell per column." }
    }
  }
}

/**
 * The step as one line of text: a table as its intro then "col: cell, …" per row, joined by "; ".
 */
fun StageStep.plainText(): String =
  when (this) {
    is StageStep.Text -> text
    is StageStep.Table ->
      listOf(intro)
        .plus(
          rows
            .map { row -> columns.indices.joinToString(", ") { "${columns[it]}: ${row[it]}" } }
            .joinToString("; "),
        )
        .filter { it.isNotEmpty() }
        .joinToString(" ")
  }

/** One stage of the build guide; `number` counts only the stages the board needs. */
data class Stage(
  val number: Int,
  val kind: StageKind,
  val title: String,
  val steps: List<StageStep>,
  val callouts: List<Callout>,
  val diagram: Diagram?,
)
