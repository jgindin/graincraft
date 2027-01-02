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
import com.gindin.graincraft.core.guide.StageDiagramSvgBuilder
import com.gindin.graincraft.core.guide.StageKind
import com.gindin.graincraft.core.guide.StageStep
import com.gindin.graincraft.core.guide.cuttingDiagram
import com.gindin.graincraft.core.readTestResource
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.PlanExamples
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.leftoversOf
import com.gindin.graincraft.core.stock.notPlannedText
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.shoppingFor
import com.gindin.graincraft.core.stock.stripsOf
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

  private fun lumberOf(
    plan: LumberPlan,
    rack: List<StockPiece>,
    held: Boolean,
    offer: LumberPlan? = null,
  ): PacketLumber {
    val toBuy = (offer ?: plan).unplaced
    val owned = rack.map { it.woodId }.toSet()
    return PacketLumber(
      plan,
      Rack(rack).leftoversOf(plan, profile),
      shoppingFor(toBuy, profile),
      held,
      offer,
      notPlannedText(toBuy, owned, woods),
    )
  }

  /** The packet of [design] with what [pieces] give of it. */
  private fun planned(
    vararg pieces: StockPiece,
    design: BoardDesign = Examples.a,
    held: Boolean = false,
  ): String {
    val compiled = compile(design)
    val plan = planLumber(stripsOf(compiled.cutList), pieces.toList(), profile)
    val lumber = lumberOf(plan, pieces.toList(), held)
    return ShopPacketExporter.html(compiled, woods, profile, fmt, lumber)
  }

  private val wal9 = PlanExamples.wal9.copy(location = "bin <2>")

  /** The page's text, a line for each element that has any. */
  private fun String.texts(): List<String> =
    replace(Regex("<[^>]*>"), "").lines().filter { it.isNotBlank() }

  private fun check(label: String, left: String) =
    "Check that $label is still on the $left piece left over. Pencil it on again if your mark " +
      "was on a part you cut off."

  @Test
  fun aStepsLinesAreInItsListItem() {
    val compiled = compile(Examples.a)
    val page =
      ShopPacketExporter.html(
        compiled,
        woods,
        profile,
        fmt,
        lumberOf(PlanExamples.wal8, PlanExamples.wal8.pieces.map { it.piece }, held = true),
      )
    val step =
      "<li>Rip 3 strips 1-9/16\" wide from each of sections 1, 2 and 3:<br>Section 1: X, Y and Z" +
        "<br>Section 2: AA, AB and AC<br>Section 3: AD, AE and A</li>"
    assertTrue(step.replace("\"", "&quot;") in page, page)
  }

  @Test
  fun exampleWShowsHowToCutEachPieceBeforeTheShoppingList() {
    val page = planned(PlanExamples.wal14, wal9)
    val section = page.substringAfter("<h2>From your lumber</h2>").substringBefore("</section>")
    assertTrue(page.substringAfter(section).startsWith("</section>\n<section>\n<h2>Shopping list"))
    val text = section.replace(Regex("<svg.*</svg>"), "").texts()
    assertEquals(
      listOf(
          "These pieces are not held for this board.",
          """WAL 9 · 1-3/4" × 1-3/4" × 24" surfaced · bin <2>""",
          "Crosscut 23\" from one end.",
          "Plane to 1-5/8\".",
          "Rip 1 strip 1-9/16\" wide: A.",
          """Leaves 1-3/4" × 1-3/4" × 7/8" (scrap), and 1-5/8" × 1/16" × 23" (scrap)""",
          """WAL 14 · 8/4 × 6-1/4" × 50" rough""",
          "Crosscut 23\" from one end.",
          "Joint one edge, and plane to 1-9/16\".",
          "Rip 3 strips 1-1/2\" wide: E, F and G.",
          "Pencil WAL 14.1 on the 1-1/8\" × 23\" offcut.",
          check("WAL 14", "26-7/8\""),
          """Leaves 8/4 × 6-1/4" × 26-7/8" (WAL 14), and 1-9/16" × 1-1/8" × 23" (WAL 14.1)""",
        )
        .map(::escapeHtml),
      text,
    )
    assertFalse("<2>" in page)
  }

  /** The drawing is the Lumber tab's, so its strips have the same letters. */
  @Test
  fun eachPieceHasItsCuttingDiagramAndIsKeptOnOnePage() {
    val page = planned(PlanExamples.wal14, wal9)
    val strips = stripsOf(compile(Examples.a).cutList)
    val plan = planLumber(strips, listOf(PlanExamples.wal14, wal9), profile)
    val pieces =
      page
        .substringAfter("<h2>From your lumber</h2>")
        .substringBefore("</section>")
        .split("<div class=\"stage\">")
        .drop(1)
    assertEquals(2, pieces.size)
    for ((piece, html) in plan.pieces.zip(pieces)) {
      val diagram = cuttingDiagram(piece, strips, woods, profile, fmt)
      assertTrue(StageDiagramSvgBuilder.svg(diagram, STAGE_PIXELS_PER_INCH) in html, html)
    }
    assertTrue(".stage { break-inside: avoid; page-break-inside: avoid; }" in page)
  }

  @Test
  fun thePacketsGuideNamesThePiecesAndItsShoppingListLeavesThemOut() {
    val page = planned(PlanExamples.wal14, wal9)
    val how = """Cut strips E, F and G from WAL 14, by its steps under "From your lumber"."""
    assertTrue("<td>${escapeHtml(how)}</td>" in page)
    val list = page.substringAfter("<h2>Shopping list</h2>").substringBefore("</section>")
    assertFalse("Black Walnut" in list, list)
    val board = escapeHtml("Boards at least 2\" wide and 23\" long")
    assertTrue("Hard Maple<br>$board</td><td>8/4</td><td>2.7 BF</td>" in list, list)
    assertTrue("<th>Total</th><th></th><th>2.7 BF</th>" in list, list)
  }

  /** As the guide does, which would otherwise be told to buy what the rack gives. */
  @Test
  fun theCutListNamesThePiecesAndOnlyTheStockToBuy() {
    val cutList =
      planned(PlanExamples.wal14, wal9)
        .substringAfter("<h2>Cut list</h2>")
        .substringBefore("</section>")
        .lines()
    val walnut = cutList.filter { "Black Walnut" in it }
    assertEquals(2, walnut.size)
    assertTrue("<td>WAL 9</td>" in walnut[0], walnut[0])
    assertTrue("<td>WAL 14</td>" in walnut[1], walnut[1])
    val maple = cutList.filter { "Hard Maple" in it }
    assertTrue(maple.isNotEmpty() && maple.all { "<td>8/4 stock, " in it }, "$maple")
  }

  private fun LumberPlan.cut(vararg ids: String) =
    copy(
      pieces = pieces.map { if (it.piece.id in ids) it.copy(cut = true, strips = strips) else it },
    )

  /** A piece can be there twice, and each has its own steps and leftovers. */
  @Test
  fun aCutThatIsDoneIsNotPrintedAmongThoseToMake() {
    val compiled = compile(Examples.a)
    val rack = listOf(PlanExamples.wal14, wal9)
    val plan = planLumber(stripsOf(compiled.cutList), rack, profile)
    val (nine, fourteen) = plan.pieces
    val end = fourteen.copy(piece = nine.piece.copy(size = fourteen.piece.size))
    fun page(plan: LumberPlan) =
      ShopPacketExporter.html(
        compiled,
        woods,
        profile,
        fmt,
        lumberOf(plan, rack, held = true),
      )
    val made = nine.copy(cut = true, strips = plan.strips)
    val twice = page(plan.copy(pieces = listOf(made, end)))
    val section = twice.substringAfter("<h2>From your lumber</h2>").substringBefore("</section>")
    assertEquals(1, section.split("<h3>WAL 9").size - 1)
    assertTrue(escapeHtml("Rip 3 strips") in section)
    assertFalse(escapeHtml("Rip 1 strip ") in section)
    assertTrue(escapeHtml("Pencil WAL 9.1 on") in section, section)

    val done = page(plan.cut("wal9", "wal14"))
    assertFalse("From your lumber" in done)
    assertTrue("are already cut, from WAL 14." in done)
    // What is cut is still not to buy.
    val list = done.substringAfter("<h2>Shopping list</h2>").substringBefore("</section>")
    assertFalse("Black Walnut" in list)
  }

  @Test
  fun heldPiecesHaveNoNote() {
    val page = planned(wal9, held = true)
    assertTrue("<h2>From your lumber</h2>" in page)
    assertFalse("not held" in page)
  }

  @Test
  fun aBoardWhollyFromTheRackHasNoShoppingList() {
    val size = PlanExamples.surfaced(inch(1, 3, 4), inch(8), inch(60))
    val page =
      planned(
        PlanExamples.wal14.copy(size = size),
        PlanExamples.map3.copy(size = size),
      )
    assertFalse("Shopping list" in page || "buy" in page)
    fun headings(html: String) =
      Regex("<h2>(.*?)</h2>").findAll(html).map { it.groupValues[1] }.toList()
    assertEquals(headings(planned(PlanExamples.wal14)) - "Shopping list", headings(page))
  }

  /** An empty rack, and a piece too short for any strip, which it says on the shopping list. */
  @Test
  fun aPlanWithNoPiecesPrintsThePacketAsWithoutLumber() {
    assertEquals(html(), planned())
    val note = "<p>Not planned from your lumber: 4 Black Walnut strips.</p>\n"
    val tooShort = planned(PlanExamples.wal20)
    assertTrue("<h2>Shopping list</h2>\n$note<table>" in tooShort)
    assertEquals(html(), tooShort.replace(note, ""))
  }

  private fun String.sectionOf(title: String) =
    substringAfter("<h2>$title</h2>").substringBefore("</section>")

  /** `WAL 14` when it is enough for two strips only. */
  private val two =
    PlanExamples.wal14.copy(
      size = PlanExamples.wal14.size.copy(width = inch(4), length = inch(30)),
    )

  /** Two of a row's three strips come from the piece, and the third is to buy. */
  @Test
  fun aRowPartlyFromTheRackSaysWhatIsNotPlanned() {
    val page = planned(two, wal9)
    val row = page.sectionOf("Cut list").lines().single { "WAL 14" in it }
    assertTrue("<td>3</td>" in row, row)
    assertTrue("<td>WAL 14, and the rest from 8/4 stock" in row, row)
    val list = page.sectionOf("Shopping list")
    val note = "<p>Not planned from your lumber: 1 Black Walnut strip.</p>"
    assertTrue(list.trim().startsWith(note), list)
    assertTrue("Black Walnut<br>" in list, list)
  }

  /** The same row of a board in progress, whose third strip a free piece could give. */
  @Test
  fun whatAFreePieceCouldGiveIsNamedAndNotToBuy() {
    val compiled = compile(Examples.a)
    val held = planLumber(stripsOf(compiled.cutList), listOf(two), profile)
    assertEquals(2, held.unplaced.count { it.woodId == "black-walnut" })
    val offer = planLumber(held.unplaced, listOf(wal9), profile)
    fun page(held: LumberPlan, offer: LumberPlan?) =
      ShopPacketExporter.html(
        compiled,
        woods,
        profile,
        fmt,
        lumberOf(held, listOf(two, wal9), held = true, offer),
      )
    val page = page(held, offer)
    val yours = page.sectionOf("From your lumber").trim()
    assertTrue(yours.startsWith("<p>WAL 9 can give 1 strip.</p>"), yours)
    assertEquals(1, yours.split("<h3>").size - 1)
    val list = page.sectionOf("Shopping list")
    assertTrue("Not planned from your lumber: 1 Black Walnut strip." in list, list)

    // A board that holds nothing to cut can be offered some too.
    val none = held.copy(pieces = emptyList(), unplaced = held.strips)
    val all = listOf(PlanExamples.wal14, wal9)
    val offered = page(none, planLumber(none.unplaced, all, profile))
    assertTrue("<p>WAL 14 can give 3 strips.</p>" in offered.sectionOf("From your lumber"))
    assertFalse("Black Walnut" in offered.sectionOf("Shopping list"))
  }
}
