package com.jaygindin.graincraft.app.ui.diagram

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.testutil.InstantDiagrams
import com.jaygindin.graincraft.app.ui.editor.BuildTab
import com.jaygindin.graincraft.app.ui.editor.RESULTS_PANE_WIDTH
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewHost
import com.jaygindin.graincraft.app.ui.theme.GrainCraftTheme
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.guide.Diagram
import com.jaygindin.graincraft.core.guide.DiagramElement
import com.jaygindin.graincraft.core.wood.Rgb
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Every stage diagram of [designs], named by example and stage. */
private fun diagramsOf(vararg designs: Pair<String, BoardDesign>): List<Pair<String, Diagram>> =
  designs.flatMap { (name, design) ->
    PreviewExamples.compile(design).stages.mapNotNull { stage ->
      stage.diagram?.let { "$name stage ${stage.number}" to it }
    }
  }

@OptIn(ExperimentalTestApi::class)
class DiagramCanvasTest {
  private val diagrams =
    diagramsOf("A" to PreviewExamples.a, "B" to PreviewExamples.b, "C" to PreviewExamples.c)

  private val allDiagrams =
    with(PreviewExamples) {
      diagramsOf(
        "A" to a,
        "B" to b,
        "C" to c,
        "D" to d,
        "E" to e,
        "E2" to e2,
        "F" to f,
        "G" to g,
        "H" to h,
      )
    }

  /** The theme's label style, a text measurer and the density, as the canvas has them. */
  private class Tools(val measurer: TextMeasurer, val style: TextStyle, val density: Density) {
    /** A dimension's 4 px tick, in inches at the scale [diagram] is drawn in [width]. */
    fun tick(diagram: Diagram, width: Dp): Double =
      4.0 / (fit(diagram, width).dpPerInch * density.density)

    fun fit(diagram: Diagram, width: Dp): FittedDiagram =
      placedFor(diagram, width, measureLabels(diagram, measurer, style, density), density)
  }

  @Composable
  private fun tools() =
    Tools(rememberTextMeasurer(), MaterialTheme.typography.labelSmall, LocalDensity.current)

  /** The width a diagram has in the Build tab's pane, measured from the tab itself. */
  private val buildTabWidth: Dp by lazy {
    var width = 0.dp
    runDesktopComposeUiTest(800, 1600) {
      val compiled = PreviewExamples.compile(PreviewExamples.a)
      val one = compiled.copy(stages = listOf(compiled.stages.first { it.diagram != null }))
      setContent {
        PreviewHost { BuildTab(one, Modifier.width(RESULTS_PANE_WIDTH).fillMaxHeight()) }
      }
      waitForIdle()
      val node = onNodeWithTag("diagram-area").fetchSemanticsNode()
      width = (node.size.width / density.density).dp
    }
    return@lazy width
  }

  private fun themeTools(): Tools {
    lateinit var tools: Tools
    runDesktopComposeUiTest(400, 300) {
      setContent { GrainCraftTheme(dark = false) { tools = tools() } }
      waitForIdle()
    }
    return tools
  }

  @Test
  fun everyExampleHasDiagrams() {
    // Glue-up, crosscut and arrangement for each end-grain board; at least the glue-up for B.
    assertTrue(
      diagrams.count { it.first.startsWith("A") } >= 3,
      diagrams.map { it.first }.toString(),
    )
    assertTrue(diagrams.count { it.first.startsWith("B") } >= 1)
    assertTrue(diagrams.count { it.first.startsWith("C") } >= 3)
  }

  @Test
  fun drawsEveryStageDiagramAtItsPlacedBounds() {
    for ((name, diagram) in diagrams) {
      runDesktopComposeUiTest(800, 900) {
        lateinit var tools: Tools
        setContent {
          GrainCraftTheme(dark = false) {
            tools = tools()
            InstantDiagrams { DiagramCanvas(diagram, Modifier.width(600.dp)) }
          }
        }
        waitForIdle()
        val bounds = onNodeWithTag("diagram-canvas").fetchSemanticsNode().size
        val fitted = tools.fit(diagram, 600.dp)
        val px = fitted.dpPerInch * tools.density.density
        val width = px * fitted.placed.width
        val height = px * fitted.placed.height
        assertTrue(abs(bounds.width - width) <= 1.0, "$name width ${bounds.width} vs $width")
        assertTrue(abs(bounds.height - height) <= 1.0, "$name height ${bounds.height} vs $height")
      }
    }
  }

  @Test
  fun fitsTheWidthOrScrollsAtTheReadableMinimum() {
    val tools = themeTools()
    for ((name, diagram) in allDiagrams) {
      for (width in listOf(buildTabWidth, 600.dp)) {
        val fitted = tools.fit(diagram, width)
        val drawn = fitted.dpPerInch * fitted.placed.width
        // Fitted to the width, unless that is under 15 dp an inch: then wider, and it scrolls,
        // except that a drawing at most 8 dp too wide there is fitted a little under it.
        if (drawn <= width.value + 1e-2) {
          assertTrue(fitted.dpPerInch >= 14f, "$name at ${fitted.dpPerInch} dp an inch")
        } else {
          assertEquals(15f, fitted.dpPerInch, "$name is $drawn dp wide in $width")
          assertTrue(drawn > width.value + 8f, "$name is $drawn dp wide in $width")
        }
      }
    }
  }

  @Test
  fun theCrowdedDiagramsFitTheBuildTab() {
    val tools = themeTools()
    // A's arrangement is a few dp too wide at the floor, so it is fitted a little under it rather
    // than scroll for a sliver; its labels keep within the room, so the "12-1/4\"" beside its
    // right edge is never cut off past the area.
    val (_, arrangement) = allDiagrams.single { it.first == "A stage 6" }
    val placed = tools.fit(arrangement, buildTabWidth)
    val arranged = placed.dpPerInch * placed.placed.width
    assertTrue(arranged <= buildTabWidth.value + 1e-2, "A stage 6 is $arranged dp")
    assertTrue(placed.dpPerInch in 14f..15f, "A stage 6 at ${placed.dpPerInch} dp an inch")
    val room = maxOf(buildTabWidth.value.toDouble(), arrangement.width * placed.dpPerInch)
    for (label in placed.placed.labels) {
      val right = (label.x + label.width) * placed.dpPerInch
      assertTrue(label.x >= 0 && right <= room + 1e-3, "$label ends at $right dp of $room")
    }
    // F's and H's glue-ups fit above the 15 dp an inch floor without scrolling.
    for (name in listOf("F stage 3", "H stage 3")) {
      val (_, glue) = allDiagrams.single { it.first == name }
      val fit = tools.fit(glue, buildTabWidth)
      val drawn = fit.dpPerInch * fit.placed.width
      assertTrue(drawn <= buildTabWidth.value + 1e-3, "$name is $drawn dp at ${fit.dpPerInch}")
    }
    val (_, diagram) = allDiagrams.single { it.first == "D stage 3" }
    val fitted = tools.fit(diagram, buildTabWidth)
    // The blanks are stacked, so the long one and its labels fit well above the floor.
    assertTrue(fitted.dpPerInch > 22f, "at ${fitted.dpPerInch} dp an inch")
    assertTrue(fitted.dpPerInch * fitted.placed.width <= buildTabWidth.value + 1e-3)
    assertTrue(fitted.placed.labels.all { it.leader == null }, "${fitted.placed.labels}")
  }

  @Test
  fun aDiagramWiderThanItsRoomShowsAScrollbar() {
    val fill = Rgb.hex("#5C4033")
    val wide = Diagram(40.0, 2.0, listOf(DiagramElement.Box(0.0, 0.0, 40.0, 0.25, fill, null)))
    val narrow = Diagram(4.0, 2.0, listOf(DiagramElement.Box(0.0, 0.0, 4.0, 0.25, fill, null)))
    runDesktopComposeUiTest(800, 900) {
      var diagram by mutableStateOf(wide)
      setContent {
        GrainCraftTheme(dark = false) {
          InstantDiagrams { DiagramCanvas(diagram, Modifier.width(300.dp)) }
        }
      }
      // At the 15 dp an inch floor, 40" is 600 dp, so it scrolls.
      onNodeWithTag("diagram-scrollbar").assertExists()
      diagram = narrow
      waitForIdle()
      onNodeWithTag("diagram-scrollbar").assertDoesNotExist()
    }
  }

  @Test
  fun labelsKeepTheThemeSize() {
    val tools = themeTools()
    assertEquals(11f, tools.style.fontSize.value)
    for ((name, diagram) in allDiagrams) {
      for (width in listOf(380.dp, 1000.dp)) {
        val fitted = tools.fit(diagram, width)
        val px = fitted.dpPerInch * tools.density.density
        for (label in fitted.placed.labels) {
          val line = tools.measurer.measure(label.text, tools.style, density = tools.density)
          assertEquals(
            line.size.height.toDouble(),
            label.height * px,
            1e-3,
            "$name at $width: ${label.text}",
          )
        }
      }
    }
  }

  @Test
  fun everyLabelIsClearInTheBuildTab() {
    val tools = themeTools()
    for ((name, diagram) in allDiagrams) {
      for (width in listOf(buildTabWidth, RESULTS_PANE_WIDTH)) {
        assertClear("$name at $width", tools.fit(diagram, width).placed, tools.tick(diagram, width))
      }
    }
  }

  @Test
  fun widensTheScaleOnceWhenPlacingOutgrowsTheWidth() {
    // A box too small for its label, pressed against the right edge: the label goes above it,
    // past the drawing's width, so the first fit is too wide and the scale is fitted again.
    val box = DiagramElement.Box(9.5, 2.0, 0.5, 0.5, Rgb.hex("#5C4033"), "a long label here")
    val diagram = Diagram(10.0, 3.0, listOf(box))
    val tools = themeTools()
    val fitted = tools.fit(diagram, 600.dp)
    assertTrue(fitted.placed.width > diagram.width, "placed ${fitted.placed.width}")
    assertTrue(fitted.dpPerInch < 60f, "at ${fitted.dpPerInch}")
    assertTrue(fitted.dpPerInch * fitted.placed.width <= 600.0 + 1e-3)
  }

  @Test
  fun fillsAPolygonInsideItsCornersOnly() {
    val fill = Rgb.hex("#5C4033")
    val triangle = DiagramElement.Polygon(listOf(0.5 to 0.5, 3.5 to 0.5, 0.5 to 1.5), fill, null)
    val diagram = Diagram(4.0, 2.0, listOf(triangle))
    runDesktopComposeUiTest(800, 900) {
      setContent {
        GrainCraftTheme(dark = false) {
          InstantDiagrams { DiagramCanvas(diagram, Modifier.width(400.dp)) }
        }
      }
      waitForIdle()
      val image = onNodeWithTag("diagram-canvas").captureToImage()
      val pixels = image.toPixelMap()
      val perInch = image.width / diagram.width
      fun at(x: Double, y: Double) = pixels[(x * perInch).toInt(), (y * perInch).toInt()]
      assertEquals(Color(fill.argb), at(1.0, 0.8))
      // Inside the triangle's bounding box but past its long side.
      assertNotEquals(Color(fill.argb), at(3.0, 1.3))
    }
  }
}
