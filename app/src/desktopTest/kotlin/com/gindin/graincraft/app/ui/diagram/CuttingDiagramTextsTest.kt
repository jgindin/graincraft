package com.gindin.graincraft.app.ui.diagram

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.ui.editor.inchFormatter
import com.gindin.graincraft.app.ui.lumber.OwnersBoards
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.app.ui.theme.GrainCraftTheme
import com.gindin.graincraft.core.guide.DiagramElement
import com.gindin.graincraft.core.guide.LabelAlign
import com.gindin.graincraft.core.guide.PlacedLabel
import com.gindin.graincraft.core.guide.cuttingDiagram
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.planStrips
import com.gindin.graincraft.core.stock.stripsOf
import com.gindin.graincraft.core.units.FractionPrecision
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.LengthUnit
import com.gindin.graincraft.core.units.UnitFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class Case(val plan: LumberPlan, val f: UnitFormatter)

/** What is drawn for each of [cases] in the width a 360 dp phone gives it. */
@OptIn(ExperimentalTestApi::class)
private fun drawn(cases: List<Case>, check: (String, FittedDiagram) -> Unit) =
  runDesktopComposeUiTest(400, 300) {
    lateinit var measurer: TextMeasurer
    lateinit var style: TextStyle
    lateinit var density: Density
    setContent {
      GrainCraftTheme(dark = false) {
        measurer = rememberTextMeasurer(cacheSize = 64)
        style = MaterialTheme.typography.labelSmall
        density = LocalDensity.current
      }
    }
    waitForIdle()
    for (case in cases) {
      val planned = case.plan.pieces.single()
      val diagram =
        cuttingDiagram(
          planned,
          case.plan.strips,
          PreviewExamples.woods,
          OwnersBoards.wal8.profile,
          case.f,
        )
      val sizes = measureLabels(diagram, measurer, style, density)
      val what = diagram.elements.filterIsInstance<DiagramElement.Dimension>().map { it.label }
      check("$what", placedFor(diagram, 288.dp, sizes, density))
    }
  }

private fun overlap(a: PlacedLabel, b: PlacedLabel) =
  a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height

private fun assertReadable(what: String, drawing: FittedDiagram) {
  val placed = drawing.placed
  val labels = placed.labels
  for ((i, a) in labels.withIndex()) {
    for (b in labels.drop(i + 1)) assertTrue(!overlap(a, b), "$what: $a over $b")
  }
  assertEquals(emptyList(), labels.filter { it.leader != null }, what)
  for (letter in labels.filter { it.text.length <= 2 && it.text.all(Char::isUpperCase) }) {
    val atLeft = letter.fill != null && letter.align == LabelAlign.START
    assertTrue(atLeft, "$what: $letter is not at the left end of its strip")
  }
  val sizes = labels.mapNotNull { l ->
    (placed.shapes[l.owner ?: return@mapNotNull null] as? DiagramElement.Dimension)?.let {
      l to it
    }
  }
  val (width, widthLine) = sizes.last()
  assertTrue(width.x > widthLine.x1, "$what: the width $width by $widthLine")
  for ((label, line) in sizes.dropLast(1)) {
    assertTrue(label.y > line.y1, "$what: $label under $line")
    val middle = label.x + label.width / 2
    assertTrue(middle > line.x1, "$what: $label under $line")
    assertTrue(label.x >= line.x1 - 0.01, "$what: $label under $line")
  }
}

/** Every text of a cutting diagram can be read, and tied to what it measures, on a phone. */
class CuttingDiagramTextsTest {
  private val metric = UnitFormatter(LengthUnit.MILLIMETRE, FractionPrecision.SIXTEENTH)

  private fun cut(count: Int, section: Length, end: Length, f: UnitFormatter) =
    Case(OwnersBoards.sectionsOf(section, count, end).plan, f)

  private fun assertAllReadable(vararg cases: Case) = drawn(cases.toList(), ::assertReadable)

  @Test
  fun fourSectionsOf23AndAnEndOf3() = assertAllReadable(cut(4, inch(23), inch(3), inchFormatter))

  @Test
  fun fourSectionsOf23AndAnEndOf5AndAHalf() =
    assertAllReadable(cut(4, inch(23), inch(5, 1, 2), inchFormatter))

  @Test
  fun fourSectionsOf23AndAnEndOf5And15Sixteenths() =
    assertAllReadable(cut(4, inch(23), inch(5, 15, 16), inchFormatter))

  @Test
  fun fourSectionsOf7AndAnEndOf5AndAHalf() =
    assertAllReadable(cut(4, inch(7), inch(5, 1, 2), inchFormatter))

  @Test
  fun fourSectionsOf23AndAnEndOf127Millimetres() =
    assertAllReadable(cut(4, inch(23), inch(5), metric))

  @Test
  fun theOwnersBoardsAndTheExamples() {
    val a = stripsOf(PreviewExamples.compile(PreviewExamples.a).cutList)
    val examples =
      listOf(listOf(PlanLumber.wal14), PlanLumber.w, listOf(PlanLumber.map2)).map {
        planStrips(a, it, OwnersBoards.wal8.profile).plan
      }
    val plans =
      examples + listOf(OwnersBoards.che3, OwnersBoards.wal8, OwnersBoards.map3).map { it.plan }
    val each = plans.flatMap { plan -> plan.pieces.map { plan.copy(pieces = listOf(it)) } }
    drawn(each.flatMap { listOf(Case(it, inchFormatter), Case(it, metric)) }, ::assertReadable)
  }

  @Test
  fun aBoardOfAnyWidth() {
    val widths = (6..12).flatMap { listOf(inch(it), inch(it, 1, 4), inch(it, 15, 16)) }
    val cases = widths.flatMap { width ->
      (1..4).flatMap { count ->
        val plan = OwnersBoards.sectionsOf(inch(23), count, inch(3), width).plan
        listOf(Case(plan, inchFormatter), Case(plan, metric))
      }
    }
    drawn(cases, ::assertReadable)
  }

  @Test
  fun anySectionsAndEnd() {
    val ends = (1..30).map { inch(it) } + inch(1, 15, 16) + inch(5, 1, 2) + inch(5, 15, 16)
    val cases =
      listOf(inchFormatter, metric).flatMap { f ->
        (1..5).flatMap { count ->
          (7..48)
            .filter { it % 5 == 2 || it in listOf(23, 48) }
            .flatMap { length ->
              ends.map { cut(count, inch(length), it, f) }
            }
        }
      }
    drawn(cases, ::assertReadable)
  }
}
