package com.gindin.graincraft.app.ui.diagram

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.gindin.graincraft.app.testutil.stockPiece
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.app.ui.editor.inchFormatter
import com.gindin.graincraft.app.ui.lumber.OwnersBoards
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.app.ui.theme.GrainCraftTheme
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.guide.Diagram
import com.gindin.graincraft.core.guide.DiagramElement
import com.gindin.graincraft.core.guide.cuttingDiagram
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The core stretches a cutting diagram for the size this canvas draws its labels. */
@OptIn(ExperimentalTestApi::class)
class CuttingDiagramTest {
  /** Six strips [rip] wide, three to a section, from a 50" piece. */
  private fun cutting(rip: Length): Diagram {
    val thickness = inch(0, 3, 4)
    val strips =
      List(6) {
        val part = PartOrientation.EDGE_ON
        StripNeed(it, "hard-maple", thickness, rip, inch(23), part, listOf("1"))
      }
    val size = surfaced(thickness, rip * 3 + inch(0, 1, 2), inch(50))
    val plan =
      planLumber(strips, listOf(stockPiece("map", "MAP 1", "hard-maple", size)), ShopProfile())
    val piece = plan.pieces.single()
    return cuttingDiagram(piece, plan.strips, PreviewExamples.woods, ShopProfile(), inchFormatter)
  }

  @Test
  fun aNarrowStripsNumberIsInsideItInAnyWidth() =
    runDesktopComposeUiTest(400, 300) {
      val rips = listOf(inch(0, 3, 8), inch(0, 1, 2), inch(1))
      val fitted = mutableListOf<Triple<Length, Int, FittedDiagram>>()
      setContent {
        GrainCraftTheme(dark = false) {
          val measurer = rememberTextMeasurer()
          val style = MaterialTheme.typography.labelSmall
          val density = LocalDensity.current
          for (rip in rips) {
            val diagram = cutting(rip)
            val sizes = measureLabels(diagram, measurer, style, density)
            for (width in WIDTHS) {
              fitted += Triple(rip, width, placedFor(diagram, width.dp, sizes, density))
            }
          }
        }
      }
      waitForIdle()
      assertEquals(rips.size * WIDTHS.count(), fitted.size)
      for ((rip, width, drawing) in fitted) {
        val what = "$rip at $width dp"
        val labels = drawing.placed.labels
        // Only a label inside its strip has the strip's fill, or the piece's name inside its end.
        assertEquals(6, labels.count { it.fill != null && !it.onHatching }, what)
        // In less room than any screen gives it, the board's width has no place beside the board.
        if (width >= NARROWEST_SHOWN) {
          assertEquals(emptyList(), labels.filter { it.leader != null }, what)
        }
      }
      assertTrue(fitted.any { (_, _, drawing) -> drawing.dpPerInch < 15f }, "no near fit")
    }

  /** The two boards the owner could not read, in the width the results pane gives them. */
  @Test
  fun theOwnersBoardsShowWholeWithEveryLabelInItsPlace() =
    runDesktopComposeUiTest(400, 300) {
      val fitted = mutableListOf<FittedDiagram>()
      setContent {
        GrainCraftTheme(dark = false) {
          val measurer = rememberTextMeasurer()
          val style = MaterialTheme.typography.labelSmall
          val density = LocalDensity.current
          for (lumber in listOf(OwnersBoards.che3, OwnersBoards.wal8)) {
            val plan = lumber.plan
            val diagram =
              cuttingDiagram(
                plan.pieces.single(),
                plan.strips,
                PreviewExamples.woods,
                lumber.profile,
                inchFormatter,
              )
            val sizes = measureLabels(diagram, measurer, style, density)
            fitted += placedFor(diagram, OWNERS_ROOM.dp, sizes, density)
          }
        }
      }
      waitForIdle()
      for (drawing in fitted) {
        val placed = drawing.placed
        assertEquals(emptyList(), placed.labels.filter { it.leader != null })
        val letters = placed.labels.filter { it.text.all(Char::isLetter) }
        assertTrue(letters.isNotEmpty() && letters.all { it.fill != null }, "$letters")
        assertTrue(placed.width * drawing.dpPerInch <= OWNERS_ROOM + 0.1, "${placed.width}")
      }
      val numbers = fitted.last().placed.labels.filter { it.text.toIntOrNull() != null }
      assertEquals(listOf("1", "2", "3", "4"), numbers.map { it.text })
      assertEquals(1, numbers.map { it.y }.distinct().size, "in one row: $numbers")
      val name = fitted.last().placed.labels.first { it.text.startsWith("WAL 8,") }
      assertTrue(name.y + name.height < numbers.first().y)
    }

  /** The owner misread this very size, so it stands level with the middle of its line. */
  @Test
  fun theMeasuredWidthStandsBesideItsLineOnAPhone() =
    runDesktopComposeUiTest(400, 300) {
      val lumber = OwnersBoards.wal8
      lateinit var drawing: FittedDiagram
      setContent {
        GrainCraftTheme(dark = false) {
          val diagram =
            cuttingDiagram(
              lumber.plan.pieces.single(),
              lumber.plan.strips,
              PreviewExamples.woods,
              lumber.profile,
              inchFormatter,
            )
          val style = MaterialTheme.typography.labelSmall
          val density = LocalDensity.current
          val sizes = measureLabels(diagram, rememberTextMeasurer(), style, density)
          drawing = placedFor(diagram, NARROW_PHONE.dp, sizes, density)
        }
      }
      waitForIdle()
      val placed = drawing.placed
      val label = placed.labels.single { it.text == "5-1/2\"" }
      val line = placed.shapes[label.owner!!] as DiagramElement.Dimension
      assertTrue(label.x > line.x1, "$label beside $line")
      assertEquals((line.y1 + line.y2) / 2, label.y + label.height / 2, 0.01)
      assertEquals(emptyList(), placed.labels.filter { it.leader != null })
      assertTrue(placed.width * drawing.dpPerInch <= NARROW_PHONE + 0.1, "${placed.width}")
    }

  private companion object {
    /** A 350 dp card, less the padding of the card and of the drawing. */
    const val OWNERS_ROOM = 310

    /** A 360 dp phone, less the same. */
    const val NARROW_PHONE = 288

    /** Narrower than a phone, where the drawing scrolls, to wider than the results pane. */
    val WIDTHS = 240..420

    /** Under the results pane's width less the room round the drawing, and under a phone's. */
    const val NARROWEST_SHOWN = 285
  }
}
