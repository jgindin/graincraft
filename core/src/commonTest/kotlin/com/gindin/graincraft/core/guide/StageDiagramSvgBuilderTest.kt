package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.wood.Rgb
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StageDiagramSvgBuilderTest {
  private val diagram =
    Diagram(
      width = 10.0,
      height = 4.0,
      elements =
        listOf(
          DiagramElement.Box(0.5, 0.5, 2.0, 1.0, Rgb.hex("#5C4033"), "R&D <1A> \"x\""),
          DiagramElement.Box(2.5, 0.5, 1.5, 1.0, Rgb.hex("#F2E3C6"), null, hatched = true),
          DiagramElement.Box(4.0, 0.5, 1.5, 1.0, null, "plain"),
          DiagramElement.Line(1.0, 2.0, 1.0, 3.0, dashed = true),
          DiagramElement.Line(2.0, 2.0, 2.0, 3.0),
          DiagramElement.Text(6.0, 2.0, "Rows 2 & 4 <rotated>"),
          DiagramElement.Dimension(0.5, 3.5, 4.0, 3.5, "3-1/2\""),
        ),
    )

  private val svg = StageDiagramSvgBuilder.svg(diagram)

  @Test
  fun startsWithSvg() {
    assertTrue(svg.startsWith("<svg"), svg)
  }

  @Test
  fun isWellFormed() {
    XmlChecker(svg).check()
  }

  @Test
  fun escapesLabels() {
    assertTrue("R&amp;D &lt;1A&gt;" in svg, svg)
    assertTrue("Rows 2 &amp; 4 &lt;rotated&gt;" in svg, svg)
  }

  @Test
  fun oneRectPerBox() {
    assertEquals(3, Regex("<rect").findAll(svg).count())
  }

  @Test
  fun dashedLinesAreDashed() {
    assertEquals(1, Regex("stroke-dasharray").findAll(svg).count())
  }

  @Test
  fun scalesByPixelsPerInch() {
    val unlabelled = diagram.copy(elements = diagram.elements.take(1).map { it.unlabelled() })
    val out = StageDiagramSvgBuilder.svg(unlabelled)
    assertTrue("""width="240"""" in out && """height="96"""" in out, out)
    assertTrue("width=\"120\"" in StageDiagramSvgBuilder.svg(unlabelled, pixelsPerInch = 12.0))
  }

  private fun DiagramElement.unlabelled() =
    if (this is DiagramElement.Box) copy(label = null) else this

  @Test
  fun labelsAreAFixedSizeWhateverTheScale() {
    for (ppi in listOf(12.0, 24.0, 48.0)) {
      assertTrue("font-size=\"11\"" in StageDiagramSvgBuilder.svg(diagram, ppi))
    }
    val (w, h) = StageDiagramSvgBuilder.labelMeasure(24.0).size("12345")
    assertEquals(5 * 0.6 * 11 / 24, w, 1e-9)
    assertEquals(1.2 * 11 / 24, h, 1e-9)
  }

  @Test
  fun labelInkFollowsTheFillItSitsOn() {
    val two =
      Diagram(
        6.0,
        2.0,
        listOf(
          DiagramElement.Box(0.5, 0.5, 2.0, 1.0, Rgb.hex("#3B2A20"), "dark"),
          DiagramElement.Box(3.0, 0.5, 2.0, 1.0, Rgb.hex("#F2E3C6"), "light"),
        ),
      )
    val out = StageDiagramSvgBuilder.svg(two)
    assertTrue("fill=\"#F7F1E8\">dark</text>" in out, out)
    assertTrue("fill=\"#2A211A\">light</text>" in out, out)
  }

  @Test
  fun aLabelPastTheTopGrowsTheDrawingUpAndLeft() {
    val out = StageDiagramSvgBuilder.svg(diagram)
    // The box's long label fits neither inside it nor on the page above it, so the drawing grows
    // up and left to hold it above the box, and everything moves to match.
    assertTrue("""<rect x="19.92" y="21.84" width="48" height="24"""" in out, out)
    assertTrue("""<text x="43.92" y="14.88" text-anchor="middle"""" in out, out)
    assertTrue(">R&amp;D &lt;1A&gt; &quot;x&quot;</text>" in out, out)
    assertTrue("""width="288.24" height="115.68"""" in out, out)
    // Each label is drawn once.
    assertEquals(4, Regex("<text").findAll(out).count(), out)
  }

  @Test
  fun aLeaderIsAThinPolyline() {
    // Three labels for one square: one goes above, one below, and the third to a tier with a
    // leader that goes round the side rather than through the other two squares.
    val fill = Rgb.hex("#5C4033")
    val square = { name: String -> DiagramElement.Box(0.0, 0.0, 1.0, 1.0, fill, name) }
    val out =
      StageDiagramSvgBuilder.svg(Diagram(1.0, 1.0, listOf(square("a"), square("b"), square("c"))))
    val leader =
      Regex("""<polyline points="([^"]*)" fill="none" stroke="#333333" stroke-width="0.5"/>""")
    val points = assertNotNull(leader.find(out), out).groupValues[1].split(" ")
    assertEquals(3, points.size, out)
  }

  @Test
  fun aLabelIsDrawnFromTheEdgeItIsAlignedTo() {
    val beside =
      Diagram(
        6.0,
        3.0,
        listOf(
          DiagramElement.Dimension(1.0, 1.0, 1.0, 2.0, "12"),
          DiagramElement.Dimension(5.0, 1.0, 5.0, 2.0, "34"),
          DiagramElement.Box(5.1, 0.5, 1.0, 2.0, Rgb.hex("#5C4033"), null),
        ),
      )
    val out = StageDiagramSvgBuilder.svg(beside)
    // Right of the first line: drawn from the box's left edge, 4.32 px past the line at x = 24.
    assertTrue(
      """<text x="28.32" y="""" in out && """text-anchor="start" fill="#333333">12<""" in out,
      out,
    )
    // The second's right side is wood, so it sits to the left, drawn from its right edge.
    assertTrue(
      """<text x="115.68" y="""" in out && """text-anchor="end" fill="#333333">34<""" in out,
      out,
    )
  }

  @Test
  fun exampleDBevelRipIsWellFormedWithEveryLabelOnce() {
    val result = DesignCompiler.compile(Examples.d, Woods(emptyList()), ShopProfile(), Examples.fmt)
    assertTrue(result is CompileResult.Ok, "expected Ok but was $result")
    val diagram = result.compiled.stages.single { it.kind == StageKind.RIP_BEVELS }.diagram!!
    val out = StageDiagramSvgBuilder.svg(diagram, 24.0)
    XmlChecker(out).check()
    val labels = place(diagram, StageDiagramSvgBuilder.labelMeasure(24.0)).labels
    assertEquals(labels.size, Regex("<text").findAll(out).count(), out)
  }

  @Test
  fun noExternalReferences() {
    assertFalse("http" in svg.replace("http://www.w3.org/2000/svg", ""), svg)
  }

  @Test
  fun exampleDiagramsAreWellFormedWithOneRectPerBox() {
    for (design in listOf(Examples.a, Examples.c)) {
      val result = DesignCompiler.compile(design, Woods(emptyList()), ShopProfile(), Examples.fmt)
      assertTrue(result is CompileResult.Ok, "expected Ok but was $result")
      for (diagram in result.compiled.stages.mapNotNull { it.diagram }) {
        val out = StageDiagramSvgBuilder.svg(diagram)
        XmlChecker(out).check()
        val boxes = diagram.elements.count { it is DiagramElement.Box }
        assertEquals(boxes, Regex("<rect").findAll(out).count())
      }
    }
  }

  @Test
  fun polygonRendersAsSvgPath() {
    val bevel =
      Diagram(
        width = 4.0,
        height = 2.0,
        elements =
          listOf(
            DiagramElement.Polygon(
              listOf(0.5 to 0.5, 2.5 to 0.5, 2.0 to 1.5, 1.0 to 1.5),
              Rgb.hex("#5C4033"),
              "A&B",
            ),
            DiagramElement.Polygon(listOf(3.0 to 0.5, 3.5 to 1.5, 2.5 to 1.5), null, null, true),
          ),
      )
    val out = StageDiagramSvgBuilder.svg(bevel)
    XmlChecker(out).check()
    assertTrue("""<path d="M12 12L60 12L48 36L24 36Z" fill="#5C4033"""" in out, out)
    assertTrue("""<path d="M72 12L84 36L60 36Z" fill="url(#hatch-none)"""" in out, out)
    assertTrue("<pattern id=\"hatch-none\"" in out, out)
    // The label is centred in the polygon's bounds: its top is half its 13.2 px height above the
    // middle, and the baseline four fifths of the height below the top.
    assertTrue("""<text x="36" y="27.96"""" in out && "A&amp;B" in out, out)
    assertFalse("<rect" in out, out)
  }

  @Test
  fun theCheckerCatchesBadXml() {
    for (bad in listOf("<svg><g></svg>", "<svg>R&D</svg>", "<svg>a > b</svg>", "<svg x=1/>")) {
      assertFailsWith<IllegalStateException>(bad) { XmlChecker(bad).check() }
    }
  }

  /** Hatching through the letters makes them hard to read. */
  @Test
  fun aNameOnHatchingStandsOnPlainWood() {
    fun named(hatched: Boolean) =
      StageDiagramSvgBuilder.svg(
        Diagram(
          6.0,
          3.0,
          listOf(
            DiagramElement.Box(0.0, 0.0, 6.0, 3.0, Rgb.hex("#F2E3C6"), "WAL 8", hatched = hatched),
          ),
        ),
      )
    val ground = Regex("""<rect [^>]*fill="#F2E3C6" stroke="none"/><text [^>]*>WAL 8</text>""")
    assertTrue(ground.containsMatchIn(named(hatched = true)), named(hatched = true))
    assertFalse(ground.containsMatchIn(named(hatched = false)))
  }
}

/**
 * A small XML well-formedness check: tags balance, attribute values are quoted, and `&`, `<` and
 * `>` appear in text and attribute values only as entities. Throws on the first problem.
 */
private class XmlChecker(private val xml: String) {
  private val stack = ArrayDeque<String>()
  private var at = 0
  private var rootClosed = false

  fun check() {
    while (at < xml.length) {
      when (xml[at]) {
        '<' -> tag()
        '>' -> error("raw '>' in text at $at")
        '&' -> entity(xml, at++)
        else -> at++
      }
    }
    check(stack.isEmpty()) { "unclosed ${stack.joinToString()}" }
  }

  private fun tag() {
    check(!rootClosed) { "content after the root element at $at" }
    val end = tagEnd(at)
    val body = xml.substring(at + 1, end)
    if (body.startsWith("/")) close(body.drop(1).trim()) else open(body)
    at = end + 1
  }

  private fun close(name: String) {
    check(stack.removeLastOrNull() == name) { "unbalanced </$name> at $at" }
    rootClosed = stack.isEmpty()
  }

  private fun open(body: String) {
    val inner = body.removeSuffix("/")
    val name = inner.takeWhile { !it.isWhitespace() }
    check(name.isNotEmpty()) { "empty tag name at $at" }
    attributes(inner.drop(name.length))
    if (body.endsWith("/")) rootClosed = stack.isEmpty() else stack.addLast(name)
  }

  /** The index of the `>` that ends the tag at `start`, skipping quoted attribute values. */
  private fun tagEnd(start: Int): Int {
    var quoted = false
    var j = start + 1
    while (j < xml.length && (quoted || xml[j] != '>')) {
      check(quoted || xml[j] != '<') { "'<' inside the tag at $start" }
      if (xml[j] == '"') quoted = !quoted
      j++
    }
    check(j < xml.length) { "unterminated tag at $start" }
    return j
  }

  private fun attributes(text: String) {
    var rest = text
    while (rest.isNotBlank()) {
      val match = ATTRIBUTE.find(rest)?.takeIf { it.range.first == 0 }
      checkNotNull(match) { "bad attribute '$rest'" }
      val value = match.groupValues[1]
      check('<' !in value && '>' !in value) { "raw '<' or '>' in attribute" }
      value.indices.filter { value[it] == '&' }.forEach { entity(value, it) }
      rest = rest.substring(match.range.last + 1)
    }
  }

  private fun entity(s: String, index: Int) =
    check(ENTITIES.any { s.startsWith(it, index) }) { "raw '&' at $index" }

  companion object {
    private val ATTRIBUTE = Regex("""\s+[A-Za-z_:][-A-Za-z0-9_:.]*="([^"]*)"""")
    private val ENTITIES = listOf("&amp;", "&lt;", "&gt;", "&quot;", "&apos;")
  }
}
