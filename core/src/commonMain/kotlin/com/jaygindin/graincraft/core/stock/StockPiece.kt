package com.jaygindin.graincraft.core.stock

import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.Nominal
import com.jaygindin.graincraft.core.units.boardFeet
import kotlin.math.floor
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private const val BOARD_FOOT_DIVISOR = 144.0
private const val HALF = 0.5

/** Guards half-up rounding against products like 0.35 x 100 landing just under 35. */
private const val ROUNDING_EPSILON = 1e-9

private val SMALLEST = Length.inches(0, 1, 16)
private val LONGEST = Length.inches(240)
private val WIDEST = Length.inches(24)
private val THICKEST = Length.inches(4)
private val ROUGH_EDGE_ALLOWANCE = Length.inches(0, 1, 4)
private val SHORTEST_WORTH_KEEPING = Length.inches(12)

/**
 * How thick a piece is. Rough lumber is entered by its grade and used at the shop profile's
 * surfaced thickness for that grade, as the cut list assumes; a surfaced piece is used as measured.
 */
@Serializable
sealed interface PieceThickness {
  @Serializable @SerialName("rough") data class Rough(val nominal: Nominal) : PieceThickness

  @Serializable @SerialName("surfaced") data class Surfaced(val thickness: Length) : PieceThickness
}

/**
 * A piece's entered size. Thickness is between the board's wide faces and width between its edges;
 * they are never swapped, because which face shows edge grain and which face grain depends on them.
 * Length is the sound length, leaving out checked or split ends.
 */
@Serializable
data class PieceSize(val thickness: PieceThickness, val width: Length, val length: Length)

/** The rack's own settings, kept in the rack file. */
@Serializable
data class RackSettings(
  /** Taken off a rough piece's width: joint one edge, rip the other. */
  val roughEdgeAllowance: Length = ROUGH_EDGE_ALLOWANCE,
  /** Shorter pieces are not worth keeping, whatever a board could do with them. */
  val shortestWorthKeeping: Length = SHORTEST_WORTH_KEEPING,
)

/** What can actually be milled from a piece. */
data class UsableSize(val thickness: Length, val width: Length, val length: Length)

fun PieceSize.usable(profile: ShopProfile, settings: RackSettings): UsableSize =
  when (val t = thickness) {
    is PieceThickness.Surfaced -> UsableSize(t.thickness, width, length)
    is PieceThickness.Rough ->
      UsableSize(
        profile.surfacedThickness[t.nominal] ?: t.nominal.nominalThickness,
        maxOf(width - settings.roughEdgeAllowance, Length.ZERO),
        length,
      )
  }

/** The nominal thickness when rough, the measured one when surfaced. */
fun PieceSize.thicknessLength(): Length =
  when (val t = thickness) {
    is PieceThickness.Surfaced -> t.thickness
    is PieceThickness.Rough -> t.nominal.nominalThickness
  }

/**
 * Board feet of what is there, with no milling waste: rough lumber from its grade, as it is sold,
 * and a surfaced piece from its measured thickness.
 */
fun PieceSize.boardFeet(): Double =
  when (val t = thickness) {
    is PieceThickness.Rough -> boardFeet(t.nominal, width, length)
    is PieceThickness.Surfaced ->
      t.thickness.inches * width.inches * length.inches / BOARD_FOOT_DIVISOR
  }

/** Hundredths of the owner's currency, rounded half up. */
fun valueOf(boardFeet: Double, pricePerBoardFoot: Long): Long =
  floor(boardFeet * pricePerBoardFoot + HALF + ROUNDING_EPSILON).toLong()

enum class SizeError {
  TOO_SMALL,
  TOO_LONG,
  TOO_WIDE,
  TOO_THICK,
}

/** The bound the error names: the smallest any dimension may be, or the most for its kind. */
val SizeError.bound: Length
  get() =
    when (this) {
      SizeError.TOO_SMALL -> SMALLEST
      SizeError.TOO_LONG -> LONGEST
      SizeError.TOO_WIDE -> WIDEST
      SizeError.TOO_THICK -> THICKEST
    }

/**
 * The entry bounds, keyed `thickness`, `width` and `length`; empty when the size is fine. The
 * bounds keep a typo from making a nonsense piece; a file holding such a piece still loads.
 */
fun PieceSize.errors(): Map<String, SizeError> = buildMap {
  val t = thickness
  if (t is PieceThickness.Surfaced) {
    when {
      t.thickness < SMALLEST -> put("thickness", SizeError.TOO_SMALL)
      t.thickness > THICKEST -> put("thickness", SizeError.TOO_THICK)
    }
  }
  when {
    width < SMALLEST -> put("width", SizeError.TOO_SMALL)
    width > WIDEST -> put("width", SizeError.TOO_WIDE)
  }
  when {
    length < SMALLEST -> put("length", SizeError.TOO_SMALL)
    length > LONGEST -> put("length", SizeError.TOO_LONG)
  }
}

enum class RemovalReason {
  USED,
  DISCARDED,
  MISTAKE,
}

/** Why and when a piece left the rack. The piece stays in the file, so its label stays taken. */
@Serializable
data class Removal(val atMillis: Long, val reason: RemovalReason, val note: String = "")

/**
 * A piece of lumber in the rack. [id] never changes and is never shown; it is the piece's identity
 * for parent links and sync. [label] is what is pencilled on the board.
 */
@Serializable(with = StockPieceSerializer::class)
data class StockPiece(
  val id: String,
  val label: PieceLabel,
  val woodId: String,
  val size: PieceSize,
  val location: String = "",
  /** Hundredths of the owner's currency per board foot. */
  val pricePerBoardFoot: Long? = null,
  val note: String = "",
  val addedAtMillis: Long,
  val parentId: String? = null,
  val keptAnyway: Boolean = false,
  val removed: Removal? = null,
)
