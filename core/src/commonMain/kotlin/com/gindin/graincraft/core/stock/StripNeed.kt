package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.fabrication.CutPart
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.fabrication.PartSize
import com.gindin.graincraft.core.fabrication.cutPart
import com.gindin.graincraft.core.recipe.BevelRip
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import kotlinx.serialization.Serializable

/**
 * One strip to find lumber for: a single copy of a [CutPart], without the stock the cut list would
 * buy for it, which a rack piece replaces.
 */
@Serializable
data class StripNeed(
  val id: Int,
  val woodId: String,
  val width: Length,
  val height: Length,
  val length: Length,
  val orientation: PartOrientation,
  val panelNames: List<String>,
  val laminated: Boolean = false,
  val bevel: BevelRip? = null,
)

/** Every copy of every part, numbered from 0 in cut-list order. */
fun stripsOf(parts: List<CutPart>): List<StripNeed> =
  parts
    .flatMap { part -> List(part.count) { part } }
    .mapIndexed { id, p ->
      StripNeed(
        id,
        p.speciesId,
        p.width,
        p.height,
        p.length,
        p.orientation,
        p.panelNames,
        p.laminated,
        p.bevel,
      )
    }

/** For each of [parts], the places of its copies in the list that [stripsOf] gives. */
private fun placesOf(parts: List<CutPart>): List<IntRange> {
  var next = 0
  return parts.map { part ->
    val first = next
    next += part.count
    first until next
  }
}

/**
 * For each of [parts], the ids of its copies among [strips], which are in cut-list order. An id is
 * not always a place: a board that was planned again keeps the ids of the strips already cut. Null
 * stands for a copy the list is too short to have.
 */
internal fun stripIdsOf(parts: List<CutPart>, strips: List<StripNeed>): List<List<Int?>> =
  placesOf(parts).map { places -> places.map { strips.getOrNull(it)?.id } }

/** No M, which is the brick pattern's mortar panel, and no I or O, which read as 1 and 0. */
private const val LETTERS = "ABCDEFGHJKLNPQRSTUVWXYZ"

/**
 * What the cutting diagrams and steps and the milling rows call a strip, from its id: [LETTERS],
 * then `AA`, `AB` and so on with the same ones. Letters, because the glue-up tables number the
 * strips by their place in the panel. A number below zero, as a damaged file could have, gets a
 * minus before its letters.
 */
fun stripLetters(id: Int): String {
  if (id < 0) return "-" + stripLetters(id.inv())
  val last = LETTERS[id % LETTERS.length].toString()
  return if (id < LETTERS.length) last else stripLetters(id / LETTERS.length - 1) + last
}

/** The strips as cut list rows, those alike but for the id counted in one row. */
fun partsOf(strips: List<StripNeed>, profile: ShopProfile): List<CutPart> =
  strips
    .groupingBy { it.copy(id = 0) }
    .eachCount()
    .map { (strip, count) ->
      val size = PartSize(strip.woodId, strip.width, strip.height, strip.length, strip.laminated)
      cutPart(size, count, strip.panelNames, strip.orientation, profile).copy(bevel = strip.bevel)
    }

/** One way a strip may lie: the thickness it takes from the stock, and the width it rips. */
internal data class Way(val thickness: Length, val rip: Length)

internal fun StripNeed.ways(): List<Way> {
  val onEdge = Way(width, height)
  val flat = Way(height, width)
  return when (orientation) {
    PartOrientation.EDGE_ON -> listOf(onEdge)
    PartOrientation.FLAT -> listOf(flat)
    PartOrientation.CHEAPEST -> listOf(onEdge, flat)
  }
}

/**
 * Whether a strip sawn as [placed] says, from a piece of [woodId], has this one's wood, width and
 * height, and lies a way it may. Its length is for the caller to compare: [placed] has none.
 */
internal fun StripNeed.canLieAs(placed: PlacedStrip, woodId: String): Boolean =
  this.woodId == woodId && Way(placed.thickness, placed.rip) in ways()

/** Whether the strip can be cut from lumber of this size, lying any way it may. */
fun StripNeed.fits(size: UsableSize): Boolean =
  length <= size.length && ways().any { it.thickness <= size.thickness && it.rip <= size.width }
