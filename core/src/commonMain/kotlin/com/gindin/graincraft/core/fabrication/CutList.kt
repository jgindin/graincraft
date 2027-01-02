package com.gindin.graincraft.core.fabrication

import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.recipe.BevelRip
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.units.boardFeet
import kotlin.math.floor
import kotlinx.serialization.Serializable

private const val BOARD_FOOT_DIVISOR = 144.0
private const val TENTHS = 10
private val QUARTER_INCH = Length.inches(0, 1, 4)

/**
 * Wider boards are sold, but few yards have them in every wood and thickness, so a wider part is
 * glued up from narrower boards instead of bought as one.
 */
internal val WIDE_LUMBER = Length.inches(12)

/** Guards half-up rounding against products like 0.35 x 10 landing just under 3.5. */
private const val ROUNDING_EPSILON = 1e-9

/**
 * `count` identical milled parts of `width × height × length`. Each is cut from `stock` planed to
 * `fromThickness` and ripped to `ripWidth`. A null `stock` means both cross-section dimensions are
 * thicker than any stock in the profile: laminate the part or buy thicker stock. Such a part has
 * `fromThickness` as the smaller dimension and `ripWidth` as the other, and is priced as rough
 * stock `fromThickness` thick rounded up to the next quarter inch. A `bevel` part is a blank that
 * is bevel-ripped once milled, so its sizes come from the angle. `orientation` is how the part may
 * lie in any stock, so lumber on hand can be matched to it.
 */
data class CutPart(
  val speciesId: String,
  val count: Int,
  val width: Length,
  val height: Length,
  val length: Length,
  val stock: Nominal?,
  val fromThickness: Length,
  val ripWidth: Length,
  val laminated: Boolean,
  val panelNames: List<String>,
  val orientation: PartOrientation,
  val bevel: BevelRip? = null,
)

/** Board feet to buy for one species, milling waste included. */
data class SpeciesLumber(val speciesId: String, val boardFeet: Double)

/**
 * Board feet to buy of one species in one rough thickness, milling waste included. A null `stock`
 * is for the parts no stock in the profile is thick enough for.
 */
data class StockLumber(val speciesId: String, val stock: Nominal?, val boardFeet: Double) {
  /** What to ask for at the lumberyard, as in `"8/4"`. */
  val stockLabel: String
    get() = stock?.label ?: "laminated or thicker"
}

/**
 * `byStock` splits each species of `bySpecies` by thickness, thinnest first, because each thickness
 * is bought as its own boards. `total` is the unrounded sum of either.
 */
data class Lumber(
  val bySpecies: List<SpeciesLumber>,
  val byStock: List<StockLumber>,
  val total: Double,
)

/** Board feet with the profile's milling waste, its species in order of first appearance. */
fun lumber(parts: List<CutPart>, profile: ShopProfile): Lumber {
  fun boardFeet(of: List<CutPart>) = of.sumOf {
    it.count * partBoardFeet(it, profile.kerf) * (1 + profile.millingWaste)
  }
  val species = parts.groupBy { it.speciesId }
  val bySpecies = species.map { (id, of) -> SpeciesLumber(id, boardFeet(of)) }
  val byStock = species.flatMap { (id, of) ->
    of
      .groupBy { it.stock }
      .map { (stock, cut) -> StockLumber(id, stock, boardFeet(cut)) }
      .sortedBy { it.stock?.quarters ?: Int.MAX_VALUE }
  }
  return Lumber(bySpecies, byStock, bySpecies.sumOf { it.boardFeet })
}

/** One decimal, rounded half up: `"5.5 BF"`. */
fun formatBoardFeet(bf: Double): String {
  val tenths = floor(bf * TENTHS + 0.5 + ROUNDING_EPSILON).toLong()
  return "${tenths / TENTHS}.${tenths % TENTHS} BF"
}

/** A milled part's species and cross-section, the same for every copy of it. */
internal data class PartSize(
  val speciesId: String,
  val width: Length,
  val height: Length,
  val length: Length,
  val laminated: Boolean,
)

/** How a part lies in its stock. */
@Serializable
enum class PartOrientation {
  /** Its edge shows on the board's face, so its width is the stock thickness. */
  EDGE_ON,

  /** Its wide face shows on the board's face, so its height is the stock thickness. */
  FLAT,

  /** Whichever way needs fewer board feet. */
  CHEAPEST,
}

/**
 * How the parts of each grain's boards lie in their stock. The cut list and the lumber rack's
 * keep-or-toss check both read this, so a piece the check calls usable is one the cut list could
 * cut from.
 */
internal fun GrainMode.partOrientation(): PartOrientation =
  when (this) {
    GrainMode.EDGE_GRAIN -> PartOrientation.EDGE_ON
    GrainMode.FACE_GRAIN -> PartOrientation.FLAT
    GrainMode.END_GRAIN -> PartOrientation.CHEAPEST
  }

/**
 * The stock a part is cut from, lying as `orientation` says. A part no stock fits the cheapest way
 * is thicker than the profile's stock.
 */
internal fun cutPart(
  size: PartSize,
  count: Int,
  panelNames: List<String>,
  orientation: PartOrientation,
  profile: ShopProfile,
): CutPart {
  fun part(stock: Nominal?, from: Length, rip: Length) =
    CutPart(
      size.speciesId,
      count,
      size.width,
      size.height,
      size.length,
      stock,
      from,
      rip,
      size.laminated,
      panelNames,
      orientation,
    )

  val width = size.width
  val height = size.height
  return when (orientation) {
    PartOrientation.EDGE_ON -> part(thinnestStock(width, profile), width, height)
    PartOrientation.FLAT -> part(thinnestStock(height, profile), height, width)
    PartOrientation.CHEAPEST -> {
      val choice = cheapestOrientation(width, height, profile)
      if (choice != null) part(choice.stock, choice.from, choice.rip)
      else part(null, minOf(width, height), maxOf(width, height))
    }
  }
}

/** Null when neither dimension fits any stock in the profile. */
private fun cheapestOrientation(width: Length, height: Length, profile: ShopProfile): Orientation? =
  listOfNotNull(
      thinnestStock(width, profile)?.let { Orientation(it, width, height) },
      thinnestStock(height, profile)?.let { Orientation(it, height, width) },
    )
    .minWithOrNull(compareBy<Orientation> { it.cost(profile.kerf) }.thenBy { it.stock.quarters })

private class Orientation(val stock: Nominal, val from: Length, val rip: Length) {
  /** Proportional to board feet, in exact integers so ties are exact. */
  fun cost(kerf: Length): Long = stock.quarters * (rip + kerf).nanometres
}

private fun thinnestStock(thickness: Length, profile: ShopProfile): Nominal? =
  profile.surfacedThickness.entries
    .filter { it.value >= thickness }
    .minByOrNull { it.key.quarters }
    ?.key

/**
 * A part with no stock is priced as rough stock `fromThickness` thick, rounded up to the next
 * quarter inch, since lumber is sold in quarters.
 */
private fun partBoardFeet(part: CutPart, kerf: Length): Double {
  val rip = part.ripWidth + kerf
  val stock = part.stock
  return if (stock != null) boardFeet(stock, rip, part.length)
  else
    roundUpToQuarter(part.fromThickness).inches * rip.inches * part.length.inches /
      BOARD_FOOT_DIVISOR
}

private fun roundUpToQuarter(l: Length): Length {
  val q = QUARTER_INCH.nanometres
  return Length((l.nanometres + q - 1) / q * q)
}
