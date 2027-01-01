package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.wood.Rgb

/**
 * One shape in a build diagram, in inches from the diagram's top-left corner. Diagrams are drawn on
 * screen and as SVG, so the coordinates are plain numbers rather than `Length`s.
 */
sealed interface DiagramElement {
  /**
   * A rectangle; a null `fill` is an outline only, and `hatched` marks a rotated slice. Its label
   * is in its middle, or at its left end with an `atLeft`.
   */
  data class Box(
    val x: Double,
    val y: Double,
    val w: Double,
    val h: Double,
    val fill: Rgb?,
    val label: String?,
    val hatched: Boolean = false,
    val atLeft: LabelAtLeft? = null,
  ) : DiagramElement

  /**
   * A closed shape through `points` in order, for pieces that are not rectangles, such as a
   * bevelled strip's cross-section; the fill, label, hatching and `atLeft` mean what they do on a
   * [Box].
   */
  data class Polygon(
    val points: List<Pair<Double, Double>>,
    val fill: Rgb?,
    val label: String?,
    val hatched: Boolean = false,
    val atLeft: LabelAtLeft? = null,
  ) : DiagramElement

  /**
   * A growth ring on a face-grain board's end, drawn across the box `x`, `y`, `w`, `h` of that end:
   * it bows up over a heart side that is down, and down under one that is up. `fill` is the wood it
   * is drawn on, for the ink.
   */
  data class Arc(
    val x: Double,
    val y: Double,
    val w: Double,
    val h: Double,
    val heartUp: Boolean,
    val fill: Rgb?,
  ) : DiagramElement {
    /** The quadratic curve every renderer draws, inside the box. */
    fun curve(): Curve {
      val ends = y + h * if (heartUp) NEAR else FAR
      val apex = y + h * if (heartUp) FAR else NEAR
      // A quadratic curve's middle lies halfway to its control point.
      return Curve(
        x + w * INSET to ends,
        x + w / 2 to 2 * apex - ends,
        x + w * (1 - INSET) to ends,
      )
    }

    private companion object {
      /** The share of the end's width left clear at each side of the arc. */
      const val INSET = 0.1
      const val NEAR = 0.25
      const val FAR = 0.75
    }
  }

  /** A quadratic curve's end points and the control point that bends it, each as x to y. */
  data class Curve(
    val start: Pair<Double, Double>,
    val control: Pair<Double, Double>,
    val end: Pair<Double, Double>,
  )

  data class Line(
    val x1: Double,
    val y1: Double,
    val x2: Double,
    val y2: Double,
    val dashed: Boolean = false,
  ) : DiagramElement

  data class Text(val x: Double, val y: Double, val text: String) : DiagramElement

  /**
   * A measured distance from one point to another, with its formatted length as `label`. A level
   * one's label goes above its line where there is room, or below it first if `labelBelow`.
   */
  data class Dimension(
    val x1: Double,
    val y1: Double,
    val x2: Double,
    val y2: Double,
    val label: String,
    val labelBelow: Boolean = false,
  ) : DiagramElement
}

/**
 * A label at the left end of its shape, so that labels of shapes of any length stand in a column.
 * With no room there, it goes outside and its leader comes to [leaderTo]: a shape may be drawn in
 * several parts, and another one of them may be easier to reach than the one with the label.
 */
data class LabelAtLeft(val leaderTo: Pair<Double, Double>)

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
  MILL,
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
