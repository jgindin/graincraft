package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import kotlin.math.roundToLong
import kotlin.test.assertIs

/** A design's strips and one of the racks they are planned from. */
internal class RealCase(
  val name: String,
  val rack: String,
  val strips: List<StripNeed>,
  val pieces: List<StockPiece>,
  val shop: ShopProfile,
) {
  override fun toString() = "$name, $rack"
}

internal val REAL_CASES: List<RealCase> by lazy {
  RealDesigns.all.flatMap { real ->
    val strips = stripsOf(assertIs<CompileResult.Ok>(real.compile(), real.name).compiled.cutList)
    RealRacks.of(strips, real.shop).map { (rack, pieces) ->
      RealCase(real.name, rack, strips, pieces, real.shop)
    }
  }
}

/**
 * The cases that take seconds each, and five times as long on Wasm. Every target counts the same
 * steps and so makes the same plans, so these are planned on the JVM only, by `SlowPlansTest`.
 */
internal val SLOW_CASES =
  setOf(
    "edge 16 widths of walnut, mixed",
    "edge 16 widths of walnut, large",
    "end pixel initials, short",
    "end pixel initials, mixed",
    "end pixel initials, large",
  )

/** Every other case as the app plans it, made once for all the tests that look at them. */
internal val REAL_PLANS: Map<RealCase, LumberSearch> by lazy {
  REAL_CASES.filter { "$it" !in SLOW_CASES }.associateWith(::planned)
}

internal fun planned(case: RealCase) = searchLumber(case.strips, case.pieces, case.shop)

/** What is wrong with these plans: one can't be cut, or doesn't score what is recorded for it. */
internal fun changesIn(plans: Map<RealCase, LumberSearch>): List<String> {
  val recorded = PlanRow.read(RECORDED_PLANS)
  return plans.mapNotNull { (case, found) ->
    assertCanBeCut(found.plan, case.pieces, case.shop)
    val row = PlanRow.of(case, found)
    val before = recorded[case.name to case.rack]
    if (row.toString() == before.toString()) return@mapNotNull null
    val change = before?.let(row::comparedTo) ?: 0
    val how = if (change < 0) "better" else if (change > 0) "WORSE" else "changed"
    "$how: $row\n  was: $before"
  }
}

/** The same cases as far as the quick search gets. */
internal val QUICK_PLANS: Map<RealCase, LumberSearch> by lazy {
  REAL_PLANS.keys.associateWith { searchLumber(it.strips, it.pieces, it.shop, QUICK) }
}

/**
 * What one plan scores: the parts of its [LayoutScore], in inches. The woods are laid out each by
 * itself, so a plan can only be better than another if one of its woods is, and their sums compare
 * as they do.
 *
 * @property best `yes` when the search went through every layout, so that no plan is better.
 */
internal class PlanRow(
  val design: String,
  val rack: String,
  val parts: List<String>,
  val best: String,
) {
  override fun toString(): String =
    (listOf(design.padEnd(NAME), rack.padEnd(RACK)) +
        parts.zip(HEADINGS).map { (part, heading) -> part.padStart(heading.length) } +
        best)
      .joinToString(" ")
      .trimEnd()

  companion object {
    private const val NAME = 55
    private const val RACK = 6

    /** The parts in the order they are compared. Only of the last is more better. */
    private val HEADINGS =
      listOf(
        "unplaced",
        "in3 used",
        "pieces",
        "  long",
        "  wide",
        "crosscuts",
        "replaned",
        "settings",
        "left in3",
      )

    val heading = PlanRow("design", "rack", HEADINGS, "best").toString()

    fun of(case: RealCase, found: LumberSearch): PlanRow {
      val s = scoreOf(found.plan, case.shop)
      val parts =
        listOf(
          "${s.unplaced}",
          hundredths(s.woodUsed),
          "${s.pieces}",
          hundredths(s.pieceLengths),
          hundredths(s.pieceWidths),
          "${s.crosscuts}",
          "${s.planedAgain}",
          "${s.planerSettings}",
          hundredths(s.largestLeftover),
        )
      return PlanRow(case.name, case.rack, parts, if (found.exhaustive) "yes" else "no")
    }

    private const val TWO_TO_THE_62 = 4611686018427387904.0
    private const val CUBIC_INCH = 1.6387064e22

    private fun hundredths(v: Volume) = hundredths((v.high * TWO_TO_THE_62 + v.low) / CUBIC_INCH)

    private fun hundredths(l: Length) = hundredths(l.inches)

    private fun hundredths(inches: Double): String {
      val n = (inches * 100).roundToLong()
      return "${n / 100}.${(n % 100).toString().padStart(2, '0')}"
    }

    /** The rows of a table that [tableOf] made, by design and rack. */
    fun read(table: String): Map<Pair<String, String>, PlanRow> =
      table.trim().lines().drop(1).associate { line ->
        val cells = line.drop(NAME).trim().split(Regex(" +"))
        val design = line.take(NAME).trim()
        (design to cells[0]) to PlanRow(design, cells[0], cells.drop(1).dropLast(1), cells.last())
      }

    fun tableOf(rows: List<PlanRow>) = (listOf(heading) + rows).joinToString("\n")
  }

  /** Under 0 when this plan is better than [o], by the first part that differs; 0 when equal. */
  fun comparedTo(o: PlanRow): Int {
    val (mine, other) = parts.zip(o.parts).firstOrNull { (a, b) -> a != b } ?: return 0
    val better = mine.toDouble().compareTo(other.toDouble())
    return if (parts.dropLast(1) == o.parts.dropLast(1)) -better else better
  }
}
