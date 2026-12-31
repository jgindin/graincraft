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
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.app.ui.theme.GrainCraftTheme
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.guide.Diagram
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
        // Only a label inside its strip has the strip's fill.
        assertEquals(6, labels.count { it.fill != null }, what)
        // In less room than any screen gives it, the board's width has no place beside the board.
        if (width >= NARROWEST_SHOWN) {
          assertEquals(emptyList(), labels.filter { it.leader != null }, what)
        }
      }
      assertTrue(fitted.any { (_, _, drawing) -> drawing.dpPerInch < 15f }, "no near fit")
    }

  private companion object {
    /** Narrower than a phone, where the drawing scrolls, to wider than the results pane. */
    val WIDTHS = 240..420

    /** Under the results pane's width less the room round the drawing, and under a phone's. */
    const val NARROWEST_SHOWN = 285
  }
}
