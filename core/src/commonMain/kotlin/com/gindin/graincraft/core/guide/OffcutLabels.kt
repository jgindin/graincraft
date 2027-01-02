package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.stock.LabelledLeftovers
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.units.UnitFormatter

/** What is left beside the strips of the section with the index [section]. */
private class Offcut(val section: Int, val size: PieceSize, val label: PieceLabel)

/**
 * Which label to pencil on each edge offcut that gets one. The steps come right after the rips that
 * free the offcuts, before they can be mixed up. Only neighbours of one size share a step, so
 * offcuts recorded in the order of the steps get these labels.
 */
internal fun offcutLabels(leftovers: LabelledLeftovers, f: UnitFormatter): List<CuttingStep> {
  val labelled =
    leftovers.sizes.edges.zip(leftovers.edges).mapIndexedNotNull { i, (size, label) ->
      if (size != null && label != null) Offcut(i, size, label) else null
    }
  val runs =
    labelled.fold(emptyList<List<Offcut>>()) { runs, offcut ->
      val last = runs.lastOrNull()
      if (last != null && last.last().size == offcut.size) runs.dropLast(1) + listOf(last + offcut)
      else runs + listOf(listOf(offcut))
    }
  return runs.map { run ->
    val size = run.first().size
    val each = "${f.format(size.width)} × ${f.format(size.length)}"
    val what = if (run.size == 1) "$each offcut" else "${inWords(run.size)} $each offcuts"
    // When every section leaves one alike, there is no other to tell them from.
    val from =
      if (run.size == leftovers.edges.size) "" else " from ${sectionNames(run.map { it.section })}"
    CuttingStep("Pencil ${joinAnd(run.map { "${it.label}" })} on the $what$from.")
  }
}

private val NUMBER_WORDS = listOf("two", "three", "four", "five", "six", "seven", "eight", "nine")

/** `two`, because a figure before a size reads as part of it; from ten on, a figure. */
private fun inWords(n: Int): String = NUMBER_WORDS.getOrNull(n - 2) ?: "$n"
