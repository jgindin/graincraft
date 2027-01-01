package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.fabrication.StockLumber
import com.gindin.graincraft.core.fabrication.WIDE_LUMBER
import com.gindin.graincraft.core.fabrication.lumber
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.UnitFormatter

/**
 * One wood and thickness to buy. Every strip of the line can be cut from a board [minWidth] by
 * [minLength]; [minWidth] is null when a part is too wide to ask for as one board, so it is glued
 * up.
 */
data class ToBuy(val lumber: StockLumber, val minWidth: Length?, val minLength: Length)

/** The shopping list, and its board feet in all. */
data class Shopping(val lines: List<ToBuy>, val total: Double) {
  val nothingToBuy: Boolean
    get() = lines.isEmpty()
}

/** What to buy for [strips], by the cut list's board-feet rules, milling waste included. */
fun shoppingFor(strips: List<StripNeed>, profile: ShopProfile): Shopping {
  val parts = partsOf(strips, profile)
  val bought = lumber(parts, profile)
  val lines =
    bought.byStock.map { line ->
      val cut = parts.filter { it.speciesId == line.speciesId && it.stock == line.stock }
      val rip = cut.maxOf { it.ripWidth }
      val minWidth = if (rip > WIDE_LUMBER) null else rip + profile.roughEdgeAllowance
      ToBuy(line, minWidth, cut.maxOf { it.length })
    }
  return Shopping(lines, bought.total)
}

/**
 * The smallest board to look for. A size to buy at least is given to the 64th, because one rounded
 * down to the owner's precision could be too small.
 */
fun ToBuy.boardText(f: UnitFormatter): String {
  val length = f.formatFine(minLength)
  return minWidth?.let { "Boards at least ${f.formatFine(it)} wide and $length long" }
    ?: "Glue up from narrower boards, at least $length long"
}
