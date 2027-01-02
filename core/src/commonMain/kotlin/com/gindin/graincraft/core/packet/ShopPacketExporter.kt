package com.gindin.graincraft.core.packet

import com.gindin.graincraft.core.audit.Issue
import com.gindin.graincraft.core.audit.Severity
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.fabrication.cutListTable
import com.gindin.graincraft.core.fabrication.formatBoardFeet
import com.gindin.graincraft.core.guide.CalloutKind
import com.gindin.graincraft.core.guide.LegendEntry
import com.gindin.graincraft.core.guide.Stage
import com.gindin.graincraft.core.guide.StageDiagramSvgBuilder
import com.gindin.graincraft.core.guide.StageStep
import com.gindin.graincraft.core.guide.withLumber
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.Shopping
import com.gindin.graincraft.core.stock.boardText
import com.gindin.graincraft.core.stock.fromPieces
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.Woods
import kotlin.math.roundToInt

internal const val STAGE_PIXELS_PER_INCH = 24.0
private const val PERCENT = 100
private const val UNKNOWN_SPECIES_FILL = "#BBBBBB"

private val STYLE =
  """
  body { font-family: -apple-system, Segoe UI, Helvetica, Arial, sans-serif; color: #000;
    background: #fff; margin: 0 auto; max-width: 8in; padding: 0.5in; line-height: 1.4; }
  h1 { font-size: 1.8em; margin: 0 0 0.3em; }
  h2 { font-size: 1.3em; margin: 1.6em 0 0.4em; border-bottom: 1px solid #000; }
  h3 { font-size: 1.05em; margin: 0.8em 0 0.2em; }
  table { border-collapse: collapse; width: 100%; margin: 0.4em 0; }
  th, td { text-align: left; padding: 0.2em 0.6em 0.2em 0; border-bottom: 1px solid #999; }
  svg { max-width: 100%; height: auto; }
  .swatch { display: inline-block; width: 0.9em; height: 0.9em; border: 1px solid #333;
    vertical-align: -0.1em; margin-right: 0.3em; }
  .species { margin-right: 1em; white-space: nowrap; }
  .legend { margin: 0.2em 0 0.6em; }
  .legend .species { white-space: normal; }
  table.steps th, table.steps td { border: 1px solid #999; padding: 0.2em 0.5em; }
  .callout { border: 1px solid #000; padding: 0.3em 0.6em; margin: 0.4em 0; }
  .warning { border-width: 2px; }
  .stage { margin-bottom: 1.2em; }
  .severity { font-weight: bold; }
  @media print {
    body { padding: 0; max-width: none; }
    .stage { break-inside: avoid; page-break-inside: avoid; }
    h2, h3 { break-after: avoid; page-break-after: avoid; }
    tr { break-inside: avoid; page-break-inside: avoid; }
  }
  """
    .trimIndent()

/** Escapes text for HTML content and attribute values. */
internal fun escapeHtml(s: String): String =
  s.replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&#39;")

/** A part of the page under its own heading. */
internal fun section(title: String, body: StringBuilder.() -> Unit): String = buildString {
  append("<section>\n<h2>$title</h2>\n")
  body()
  append("</section>\n")
}

/**
 * Builds the shop packet: one self-contained HTML page with inline CSS and SVG, which the user
 * opens in a browser to print or save as PDF. Every measurement goes through the formatter, so the
 * inch mark appears only where the user's units call for it.
 */
object ShopPacketExporter {
  /**
   * The packet of [compiled]. With a piece planned or offered in [lumber] it shows how to cut each
   * piece, its guide names them and its shopping list has only the rest, left out when that is
   * nothing; otherwise it is as without lumber. Either way the list says what is on it although the
   * owner has the wood. Without a shopping list in [lumber] it says why in its place.
   */
  fun html(
    compiled: CompiledDesign,
    woods: Woods,
    profile: ShopProfile,
    formatter: UnitFormatter,
    lumber: PacketLumber? = null,
  ): String {
    val planned = lumber?.takeIf(::givesSome)
    val ctx = PacketContext(compiled, woods, profile, formatter)
    val guide = planned?.let { compiled.withLumber(it.plan, woods, profile, formatter) } ?: compiled
    val name = escapeHtml(compiled.design.name)
    return buildString {
      appendLine("<!DOCTYPE html>")
      appendLine("""<html lang="en">""")
      appendLine("<head>")
      appendLine("""<meta charset="utf-8">""")
      appendLine("<title>$name - shop packet</title>")
      appendLine("<style>")
      appendLine(STYLE)
      appendLine("</style>")
      appendLine("</head>")
      appendLine("<body>")
      append(ctx.cover())
      append(ctx.issues())
      if (planned != null) append(fromYourLumber(planned, woods, profile, formatter))
      val rest = planned?.shopping
      if (planned == null || rest?.nothingToBuy == false) {
        append(ctx.shoppingList(rest, lumber?.notPlanned))
      }
      append(ctx.cutList(planned?.plan))
      for (stage in guide.stages) append(stageHtml(stage))
      append(ctx.settings())
      append("</body>\n</html>\n")
    }
  }

  /** Or might: what a board was started with is its own until it is planned again. */
  private fun givesSome(lumber: PacketLumber) =
    lumber.plan.pieces.isNotEmpty() || lumber.offer != null || lumber.shopping == null

  /** `"<name> - shop packet.html"`, with characters that are unsafe in file names replaced. */
  fun defaultFileName(designName: String): String {
    val safe = designName.replace(Regex("""[/\\:*?"<>|]"""), "-")
    return "$safe - shop packet.html"
  }
}

private class PacketContext(
  val compiled: CompiledDesign,
  val woods: Woods,
  val profile: ShopProfile,
  val formatter: UnitFormatter,
) {
  private fun f(length: Length): String = escapeHtml(formatter.format(length))

  private fun speciesName(id: String): String = escapeHtml(woods.byId(id)?.name ?: id)

  private fun fill(id: String): String =
    woods.byId(id)?.let { hex(it.raw.base) } ?: UNKNOWN_SPECIES_FILL

  private fun swatch(id: String) = """<span class="swatch" style="background:${fill(id)}"></span>"""

  fun cover(): String {
    val d = compiled.design
    val size = compiled.build.actual
    val mode =
      when (d.grainMode) {
        GrainMode.EDGE_GRAIN -> "Edge grain"
        GrainMode.END_GRAIN -> "End grain"
        GrainMode.FACE_GRAIN -> "Face grain"
      }
    val species = compiled.layout.pieces.map { it.speciesId }.distinct()
    return buildString {
      append("<header>\n<h1>${escapeHtml(d.name)}</h1>\n")
      append(boardDrawingSvg(compiled.layout, d.edges.cornerRadius, formatter, ::fill))
      append(
        "\n<p>Finished size: ${f(size.length)} × ${f(size.width)} × ${f(size.thickness)}</p>\n",
      )
      append("<p>Grain: $mode</p>\n<p>Species: ")
      append(
        species.joinToString("") {
          "<span class=\"species\">${swatch(it)}${speciesName(it)}</span>"
        },
      )
      append("</p>\n")
      for (note in compiled.build.notes) append("<p>${escapeHtml(note.text)}</p>\n")
      append("</header>\n")
    }
  }

  fun issues(): String =
    section("Issues") {
      if (compiled.issues.isEmpty()) append("<p>No issues found.</p>\n")
      for (issue in compiled.issues) append(issueHtml(issue))
    }

  /**
   * [rest] is what to buy when the owner's lumber gives some of the board, and [notPlanned] why any
   * of a wood they have is to buy.
   */
  fun shoppingList(rest: Shopping?, notPlanned: String?): String =
    section("Shopping list") {
      if (notPlanned != null) append("<p>${escapeHtml(notPlanned)}</p>\n")
      // The smallest board is known only for what a plan leaves to buy.
      val lines =
        rest?.lines?.map { it.lumber to it.boardText(formatter) }
          ?: compiled.lumber.byStock.map { it to null }
      append("<table>\n<tr><th>Species</th><th>Stock</th><th>Board feet</th></tr>\n")
      for ((s, board) in lines) {
        append("<tr><td>${swatch(s.speciesId)}${speciesName(s.speciesId)}")
        if (board != null) append("<br>${escapeHtml(board)}")
        append("</td>")
        append("<td>${s.stockLabel}</td><td>${formatBoardFeet(s.boardFeet)}</td></tr>\n")
      }
      val total = formatBoardFeet(rest?.total ?: compiled.lumber.total)
      append("<tr><th>Total</th><th></th><th>$total</th></tr>\n")
      append("</table>\n")
      append("<p>Includes ${percent(profile.millingWaste)} extra for milling waste.</p>\n")
    }

  /** [plan] is what the owner's lumber gives, when it gives any. */
  fun cutList(plan: LumberPlan?): String =
    section("Cut list") {
      val parts = compiled.cutList
      val table = cutListTable(parts, woods, formatter, plan?.fromPieces(parts).orEmpty())
      append("<table>\n<tr>")
      for (header in table.headers) append("<th>${escapeHtml(header)}</th>")
      append("</tr>\n")
      for (row in table.rows) {
        append("<tr><td>${swatch(row.speciesId)}${escapeHtml(row.cells.first())}</td>")
        for (cell in row.cells.drop(1)) append("<td>${escapeHtml(cell)}</td>")
        append("</tr>\n")
      }
      append("</table>\n<p>${escapeHtml(table.legend)}</p>\n")
    }

  fun settings(): String =
    section("Shop settings") {
      append("<table>\n")
      for ((k, v) in settingsRows(profile, formatter)) append("<tr><th>$k</th><td>$v</td></tr>\n")
      append("</table>\n")
    }
}

internal fun percent(fraction: Double): String = "${(fraction * PERCENT).roundToInt()}%"

private fun issueHtml(issue: Issue): String {
  val label =
    when (issue.severity) {
      Severity.INFO -> "Note"
      Severity.WARNING -> "Warning"
      Severity.AVOID -> "Avoid"
    }
  return """<div class="callout"><span class="severity">$label:</span> """ +
    "<strong>${escapeHtml(issue.title)}</strong> ${escapeHtml(issue.detail)}</div>\n"
}

private fun settingsRows(
  profile: ShopProfile,
  formatter: UnitFormatter,
): List<Pair<String, String>> {
  fun f(length: Length) = escapeHtml(formatter.format(length))
  // The bandsaw's cuts are finer than the user's precision may show: a 1/32" cleanup would read
  // 1/16".
  fun fine(length: Length) = escapeHtml(formatter.formatFine(length))
  fun optional(length: Length?) = length?.let(::f) ?: "none"
  val flatten = profile.endGrainFlattening
  return listOf(
    "Saw kerf" to f(profile.kerf),
    "Planer maximum width" to optional(profile.planerMaxWidth),
    "Drum sander maximum width" to optional(profile.drumSanderMaxWidth),
    "Crosscut capacity" to f(profile.crosscutMaxWidth),
    "End-grain flattening" to
      "${flatten.name.lowercase().replace('_', ' ')}, " +
        "allowance ${f(profile.endGrainFlattenAllowance[flatten] ?: Length.ZERO)}",
    "Long-grain panel flatten allowance" to f(profile.panelFlattenAllowance),
    "Edge- and face-grain flatten allowance" to f(profile.edgeGrainFlattenAllowance),
    "Bandsaw resaw height" to (profile.resawMaxHeight?.let(::fine) ?: "no bandsaw"),
    "Bandsaw kerf" to fine(profile.bandsawKerf),
    "Resaw cleanup (per face)" to fine(profile.resawCleanup),
    "End trim (total)" to f(profile.endTrim),
    "Side trim (per side)" to f(profile.edgeTrimPerSide),
    "Milling waste" to percent(profile.millingWaste),
    "Glue" to escapeHtml(profile.glue),
  ) +
    profile.surfacedThickness.entries
      .sortedBy { it.key.quarters }
      .map { "Surfaced ${it.key.label} stock" to f(it.value) }
}

private fun stageHtml(stage: Stage): String = buildString {
  appendLine("""<section class="stage">""")
  appendLine("<h2>Stage ${stage.number}. ${escapeHtml(stage.title)}</h2>")
  stage.diagram?.let {
    append(StageDiagramSvgBuilder.svg(it, STAGE_PIXELS_PER_INCH) + "\n")
    append(legendHtml(it.legend))
  }
  // A table cannot sit inside an <li> run, so the list is closed and reopened around it.
  var listOpen = false
  var numbered = 0
  for (step in stage.steps) {
    when (step) {
      is StageStep.Text -> {
        // A list reopened after a table carries on from the step before it.
        if (!listOpen) appendLine(if (numbered == 0) "<ol>" else """<ol start="${numbered + 1}">""")
        listOpen = true
        numbered++
        append("<li>${escapeHtml(step.text)}</li>\n")
      }
      is StageStep.Table -> {
        if (listOpen) append("</ol>\n")
        listOpen = false
        append(stepTableHtml(step))
      }
    }
  }
  if (listOpen) append("</ol>\n")
  for (c in stage.callouts) {
    val kind = if (c.kind == CalloutKind.WARNING) "Warning" else "Tip"
    val css = if (c.kind == CalloutKind.WARNING) "callout warning" else "callout"
    append("""<div class="$css"><span class="severity">$kind:</span> """)
    append("${escapeHtml(c.text)}</div>\n")
  }
  append("</section>\n")
}

/** The species legend under a drawing, in the page's own text so a name never overlaps another. */
internal fun legendHtml(legend: List<LegendEntry>): String {
  if (legend.isEmpty()) return ""
  return legend.joinToString("", "<div class=\"legend\">", "</div>\n") {
    val fill = it.fill?.let(::hex) ?: "none"
    """<span class="species"><span class="swatch" style="background:$fill"></span>""" +
      "${escapeHtml(it.name)}</span>"
  }
}

private fun stepTableHtml(table: StageStep.Table): String = buildString {
  appendLine("<p>${escapeHtml(table.intro)}</p>")
  appendLine("""<table class="steps">""")
  append("<thead><tr>")
  for (c in table.columns) append("<th>${escapeHtml(c)}</th>")
  append("</tr></thead>\n<tbody>\n")
  for (row in table.rows) {
    append("<tr>")
    for (cell in row) append("<td>${escapeHtml(cell)}</td>")
    append("</tr>\n")
  }
  append("</tbody>\n</table>\n")
}
