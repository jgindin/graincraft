package com.gindin.graincraft.core.packet

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.Examples.inch
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.EdgeProfile
import com.gindin.graincraft.core.design.EdgeTreatments
import com.gindin.graincraft.core.design.FlatteningMethod
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.JuiceGroove
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.fabrication.cutListTable
import com.gindin.graincraft.core.guide.LegendEntry
import com.gindin.graincraft.core.guide.StageKind
import com.gindin.graincraft.core.guide.StageStep
import com.gindin.graincraft.core.readTestResource
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.FractionPrecision
import com.gindin.graincraft.core.units.LengthUnit
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ShopPacketExporterTest {
  private val woods = Woods(emptyList())
  private val profile = ShopProfile()
  private val fmt = Examples.fmt

  private fun compile(design: BoardDesign, formatter: UnitFormatter = fmt): CompiledDesign =
    (DesignCompiler.compile(design, woods, profile, formatter) as CompileResult.Ok).compiled

  private fun html(design: BoardDesign = Examples.a, formatter: UnitFormatter = fmt): String =
    ShopPacketExporter.html(compile(design, formatter), woods, profile, formatter)

  /**
   * Examples A, B and C, and the variations the build guide words differently, each with the packet
   * saved under `resources/packets/`: the stages, drawings, issues and lists all show.
   */
  private val captured by lazy {
    val edges =
      EdgeTreatments(
        cornerRadius = inch(0, 1, 2),
        edgeProfile = EdgeProfile.CHAMFER,
        edgeProfileSize = inch(0, 1, 8),
        juiceGroove = JuiceGroove(inch(0, 1, 2), inch(0, 1, 4), inch(0, 3, 4)),
        fingerGrips = true,
        feet = true,
      )
    val padauk =
      Examples.design(
        GrainMode.EDGE_GRAIN,
        Examples.b.finished,
        PatternSpec.Stripes(
          listOf(Strip("african-padauk", inch(4)), Strip("hard-maple", inch(4, 1, 4))),
        ),
      )
    val endGrainStripes =
      Examples.b.copy(
        grainMode = GrainMode.END_GRAIN,
        pattern = (Examples.b.pattern as PatternSpec.Stripes).copy(rowHeight = inch(1)),
      )
    val noPlaner = ShopProfile(planerMaxWidth = null, drumSanderMaxWidth = inch(10))
    val belt =
      ShopProfile(planerMaxWidth = null, endGrainFlattening = FlatteningMethod.BELT_AND_ORBITAL)
    listOf(
      Triple("a", Examples.a, profile),
      Triple("b", Examples.b, profile),
      Triple("c", Examples.c, profile),
      Triple("a-edges", Examples.a.copy(edges = edges), profile),
      Triple("b-split", Examples.b, ShopProfile(planerMaxWidth = inch(6))),
      Triple("padauk", padauk, profile),
      Triple("end-grain-stripes", endGrainStripes, profile),
      Triple(
        "a-drum-sander",
        Examples.a,
        ShopProfile(endGrainFlattening = FlatteningMethod.DRUM_SANDER),
      ),
      Triple("c-drum-sander", Examples.c, noPlaner),
      Triple("c-belt", Examples.c, belt),
    )
  }

  @Test
  fun rendersTheCapturedPackets() {
    for ((name, design, shop) in captured) {
      val compiled = DesignCompiler.compile(design, woods, shop, fmt)
      val page = ShopPacketExporter.html((compiled as CompileResult.Ok).compiled, woods, shop, fmt)
      assertEquals(readTestResource("packets/$name.html"), page, name)
    }
  }

  @Test
  fun hasEverySection() {
    val compiled = compile(Examples.a)
    val page = ShopPacketExporter.html(compiled, woods, profile, fmt)
    for (heading in listOf("Issues", "Shopping list", "Cut list", "Shop settings")) {
      assertTrue(page.contains(">$heading<"), heading)
    }
    for (stage in compiled.stages) assertTrue(page.contains(escapeHtml(stage.title)), stage.title)
  }

  private fun settings(shop: ShopProfile): String =
    ShopPacketExporter.html(compile(Examples.b), woods, shop, fmt).substringAfter(">Shop settings<")

  @Test
  fun shopSettingsListTheBandsawToTheSixtyFourth() {
    val table = settings(ShopProfile(resawMaxHeight = inch(6, 1, 32), bandsawKerf = inch(0, 3, 64)))
    for (row in
      listOf(
        "<tr><th>Bandsaw resaw height</th><td>6-1/32\"</td></tr>",
        "<tr><th>Bandsaw kerf</th><td>3/64\"</td></tr>",
        "<tr><th>Resaw cleanup (per face)</th><td>1/32\"</td></tr>",
      )) {
      assertTrue(row.replace("\"", escapeHtml("\"")) in table, "$row in $table")
    }
  }

  @Test
  fun shopSettingsSayWhenThereIsNoBandsaw() {
    val table = settings(ShopProfile(resawMaxHeight = null))
    assertTrue("<tr><th>Bandsaw resaw height</th><td>no bandsaw</td></tr>" in table, table)
  }

  @Test
  fun flattenAllowanceIsNamedForBothLongGrainBoards() {
    val table = settings(profile)
    assertTrue("<th>Edge- and face-grain flatten allowance</th>" in table, table)
  }

  @Test
  fun boardDrawingIsInline() {
    val compiled = compile(Examples.a)
    val page = ShopPacketExporter.html(compiled, woods, profile, fmt)
    val firstSvg = page.indexOf("<svg")
    assertTrue(firstSvg >= 0)
    val firstStage = page.indexOf(escapeHtml(compiled.stages.first().title))
    assertTrue(firstSvg < firstStage)
    val drawing = page.substring(firstSvg, page.indexOf("</svg>", firstSvg))
    assertEquals(compiled.layout.pieces.size, drawing.split("<rect").size - 1)
  }

  @Test
  fun eachStageLegendFollowsItsDrawing() {
    val compiled = compile(Examples.a)
    val page = ShopPacketExporter.html(compiled, woods, profile, fmt)
    val glue = compiled.stages.single { it.kind == StageKind.GLUE_PANELS }
    val legend = assertNotNull(glue.diagram).legend
    assertEquals(2, legend.size)
    val expected =
      "</svg>\n" +
        """<div class="legend">""" +
        legend.joinToString("") {
          """<span class="species"><span class="swatch" style="background:""" +
            hex(assertNotNull(it.fill)) +
            "\"></span>${escapeHtml(it.name)}</span>"
        } +
        "</div>"
    assertTrue(expected in page, expected)
    val legends = page.split("<div class=\"legend\">").size - 1
    assertEquals(compiled.stages.count { it.diagram?.legend?.isNotEmpty() == true }, legends)
  }

  @Test
  fun legendNamesAreEscapedAndOutlineOnlyWithoutAFill() {
    val html = legendHtml(listOf(LegendEntry(null, "R&D <x>")))
    assertTrue("background:none" in html, html)
    assertTrue("R&amp;D &lt;x&gt;" in html, html)
  }

  @Test
  fun roundedCornersClipTheDrawing() {
    val rounded = Examples.a.copy(edges = EdgeTreatments(cornerRadius = Examples.inch(0, 1, 2)))
    assertTrue(html(rounded).contains("clip-path"))
    assertFalse(html().contains("clip-path"))
  }

  @Test
  fun selfContained() {
    val page = html()
    for (banned in listOf("src=", "href=\"http", "<link", "<script")) {
      assertFalse(page.contains(banned), banned)
    }
  }

  @Test
  fun printStyles() {
    assertTrue(html().contains("@media print"))
  }

  @Test
  fun legendNamesWrapWhileTheWoodsLineKeepsEachNameWhole() {
    val page = html()
    assertTrue(".species { margin-right: 1em; white-space: nowrap; }" in page)
    assertTrue(".legend .species { white-space: normal; }" in page)
  }

  @Test
  fun escapesNames() {
    val page = html(Examples.a.copy(name = "<Board & \"Co\">"))
    assertTrue(page.contains("&lt;Board &amp; &quot;Co&quot;&gt;"))
    assertFalse(page.contains("<Board"))
  }

  @Test
  fun metricPacket() {
    val metric = UnitFormatter(LengthUnit.MILLIMETRE, FractionPrecision.SIXTEENTH)
    val page = html(Examples.a, metric)
    assertTrue(page.contains("457.2 mm"))
    val text = page.replace(Regex("<[^>]*>"), "")
    assertFalse(Regex("\\d(\"|&quot;)").containsMatchIn(text))
  }

  @Test
  fun showsBoardFeetAndSettings() {
    val page = html()
    assertTrue(page.contains("2.7 BF"))
    assertTrue(page.contains("5.5 BF"))
    assertTrue(page.contains("Titebond III"))
    assertTrue(page.contains("30%"))
  }

  @Test
  fun theShoppingListHasALineForEachThickness() {
    val page = html(Examples.c)
    assertTrue(page.contains("Hard Maple</td><td>4/4</td><td>2.6 BF</td>"), page)
    assertTrue(page.contains("Hard Maple</td><td>8/4</td><td>0.5 BF</td>"), page)
  }

  @Test
  fun defaultFileNameReplacesPathCharacters() {
    assertEquals(
      "Walnut-Maple - shop packet.html",
      ShopPacketExporter.defaultFileName("Walnut/Maple"),
    )
    assertEquals("a-b-c - shop packet.html", ShopPacketExporter.defaultFileName("a\\b:c"))
  }

  @Test
  fun cutListUsesTheSharedTableWithItsNotes() {
    val compiled = compile(Examples.b)
    val first = compiled.cutList.first()
    val parts = listOf(first.copy(laminated = true), first.copy(stock = null))
    val page = ShopPacketExporter.html(compiled.copy(cutList = parts), woods, profile, fmt)
    val table = cutListTable(parts, woods, fmt)
    for (header in table.headers) assertTrue(
      page.contains("<th>${escapeHtml(header)}</th>"),
      header,
    )
    assertFalse(page.contains("thickness × width"))
    assertTrue(page.contains(escapeHtml(table.legend)))
    for (row in table.rows) {
      for (cell in row.cells.drop(1)) assertTrue(
        page.contains("<td>${escapeHtml(cell)}</td>"),
        cell,
      )
    }
    assertTrue(page.contains("glued from two boards"))
    assertTrue(page.contains("laminate or buy thicker stock"))
  }

  @Test
  fun tableStepIsAnHtmlTable() {
    val compiled = compile(Examples.a)
    val table =
      StageStep.Table(
        "Glue these & check.",
        listOf("Strip", "Wood"),
        listOf(listOf("1", "Black & <b>, Walnut | x")),
      )
    val stage = compiled.stages.first()
    val withTable =
      compiled.copy(
        stages = listOf(stage.copy(steps = stage.steps + table)) + compiled.stages.drop(1),
      )
    val out = ShopPacketExporter.html(withTable, woods, profile, fmt)
    assertTrue("<p>Glue these &amp; check.</p>" in out, out)
    assertTrue("<th>Strip</th><th>Wood</th>" in out, out)
    assertTrue("<td>Black &amp; &lt;b&gt;, Walnut | x</td>" in out, out)
    assertEquals(out.split("<ol").size, out.split("</ol>").size, "every list that opens closes")
  }

  @Test
  fun numberingContinuesAfterATable() {
    val compiled = compile(Examples.a)
    val table = StageStep.Table("Glue these.", listOf("Strip"), listOf(listOf("1")))
    val stage =
      compiled.stages
        .first()
        .copy(
          steps =
            listOf(StageStep.Text("One."), StageStep.Text("Two."), table, StageStep.Text("Four.")),
        )
    val out =
      ShopPacketExporter.html(
        compiled.copy(stages = listOf(stage)),
        woods,
        profile,
        fmt,
      )
    assertTrue("</table>\n" + """<ol start="3">""" + "\n<li>Four.</li>" in out, out)
    assertFalse("<ol start=\"1\">" in out, out)
  }

  @Test
  fun coverNamesEachGrain() {
    assertTrue("<p>Grain: End grain</p>" in html(Examples.a))
    assertTrue("<p>Grain: Edge grain</p>" in html(Examples.b))
    assertTrue("<p>Grain: Face grain</p>" in html(Examples.exampleG))
  }
}
