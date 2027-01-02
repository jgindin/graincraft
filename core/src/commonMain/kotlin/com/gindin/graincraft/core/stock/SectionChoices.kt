package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.units.Length

/** So many strips of a kind, each lying the same way. */
internal class Rips(val kind: Int, val way: Way, val count: Int)

/** Strips that share a section, and what that makes of it, whatever board it is cut from. */
internal class SectionChoice(
  val amount: Int,
  val length: Length,
  val across: Length,
  val kerf: Length,
  val rips: List<Rips>,
  /** What the strips are planed to, as [SectionChoices.thicknessesIn] reads it. */
  val thicknesses: Long,
) {
  val planedTo = rips.maxOf { it.way.thickness }
  val planedAgain = rips.filter { it.way.thickness < planedTo }.sumOf { it.count }

  /** What is left beside the strips on a board this [wide]. */
  fun edge(wide: Length) = edgeLeft(planedTo, wide - across - kerf, length)

  /** The section with its strips taken from those [left] of each kind. */
  fun section(left: List<MutableList<StripNeed>>) =
    PlanSection(
      length,
      rips.flatMap { r ->
        List(r.count) { PlacedStrip(left[r.kind].removeAt(0).id, r.way.thickness, r.way.rip) }
      },
    )
}

/** About how much more work it is to put a choice together than any other step. */
private const val STEPS_PER_CHOICE = 3

/** Every set of strips, and way for each to lie, that goes side by side on some board. */
internal class SectionChoices(
  private val amounts: Amounts,
  boards: List<Board>,
  private val kerf: Length,
  private val steps: Steps,
) {
  private val widest = boards.maxOf { it.usable.width }
  private val ways =
    amounts.kinds.flatMapIndexed { k, kind ->
      kind.ways.filter { way -> boards.any { way.fits(it.usable) } }.map { k to it }
    }

  /** What a strip may be planed to. */
  val thicknesses: List<Length> = ways.map { it.second.thickness }.distinct().sorted()

  /**
   * Those whose first strip is of each kind, which is the longest in them. The fullest come first,
   * so that they are preferred where it makes no difference.
   */
  val byLongest: List<List<SectionChoice>>

  init {
    val found = mutableListOf<SectionChoice>()
    addWith(found, emptyList(), Length.ZERO, 0)
    // Sorting out a part of them would be for nothing.
    if (steps.gone) found.clear()
    byLongest =
      amounts.kinds.indices.map { k ->
        found
          .filter { it.rips.first().kind == k }
          .let(::withoutWorse)
          .sortedByDescending { choice -> choice.rips.sumOf { it.count } }
      }
  }

  /** Leaves out those that another gives the same strips as, no wider and with no more planing. */
  private fun withoutWorse(choices: List<SectionChoice>) =
    choices
      .groupBy { it.amount to it.thicknesses }
      .values
      .flatMap { same ->
        same.filterIndexed { i, a ->
          same.withIndex().none { (j, b) ->
            b.across <= a.across &&
              b.planedAgain <= a.planedAgain &&
              (j < i || b.across < a.across || b.planedAgain < a.planedAgain)
          }
        }
      }

  fun bitOf(thickness: Length) = 1L shl thicknesses.indexOf(thickness)

  /** The thicknesses a set of bits stands for. */
  fun thicknessesIn(bits: Long) = thicknesses.filterIndexed { i, _ -> bits and (1L shl i) != 0L }

  /**
   * Adds [rips], [across] wide with a kerf after each, and all that the ways from [next] on add.
   */
  private fun addWith(
    found: MutableList<SectionChoice>,
    rips: List<Rips>,
    across: Length,
    next: Int,
  ) {
    steps.take(STEPS_PER_CHOICE)
    if (steps.gone) return
    if (rips.isNotEmpty()) found += choice(rips, across - kerf)
    for (i in next..ways.lastIndex) {
      val (kind, way) = ways[i]
      val others = rips.filter { it.kind == kind }.sumOf { it.count }
      val most = amounts.kinds[kind].strips.size - others
      for (count in 1..most) {
        val wide = across + (way.rip + kerf) * count
        if (wide - kerf > widest) break
        addWith(found, rips + Rips(kind, way, count), wide, i + 1)
      }
    }
  }

  private fun choice(rips: List<Rips>, across: Length) =
    SectionChoice(
      amount = rips.sumOf { amounts.numberOf(it.kind, it.count) },
      length = amounts.kinds[rips.first().kind].strip.length,
      across = across,
      kerf = kerf,
      rips = rips,
      thicknesses = rips.fold(0L) { bits, r -> bits or bitOf(r.way.thickness) },
    )
}
