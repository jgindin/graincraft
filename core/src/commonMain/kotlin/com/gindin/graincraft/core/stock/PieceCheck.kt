package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.rating
import com.gindin.graincraft.core.fabrication.BLOCK_RANGE
import com.gindin.graincraft.core.fabrication.LENGTH_RANGE
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.fabrication.WIDTH_RANGE
import com.gindin.graincraft.core.fabrication.partOrientation
import com.gindin.graincraft.core.fabrication.thicknessRange
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.shop.longGrainFlattening
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.wood.Rating
import com.gindin.graincraft.core.wood.WoodSpecies

/**
 * The narrowest piece worth keeping. The plan counts a narrower leftover as used up too, because
 * nobody planes strips again to save a 1/8" sliver.
 */
internal val NARROWEST_WORTH_KEEPING = Length.inches(0, 3, 4)

/** What the keep-or-toss check makes of a piece. */
enum class Verdict {
  WORTH_KEEPING,

  /** Usable, but shorter than the owner's shortest piece worth keeping. */
  SHORT,

  /** Usable only by kinds of board whose rating says no cutting board should use this wood. */
  NOT_FOR_CUTTING_BOARDS,

  /** Long enough to keep, but no kind of board can use it. */
  NO_BOARD_CAN_USE,

  /**
   * Too short to keep with no kind of board that can use it, or narrower than
   * [NARROWEST_WORTH_KEEPING]. The plan may still cut a strip from a narrow one.
   */
  NOT_WORTH_KEEPING,
}

/** Why one kind of board can't use a piece. Each carries the size its reason names. */
sealed interface FitFailure {
  /** Every part is milled at least `minPanelLength` long. */
  data class TooShort(val minPanelLength: Length) : FitFailure

  /** Long enough to mill a part, but not for the shortest board once `endTrim` is off. */
  data class BoardTooShort(val endTrim: Length) : FitFailure

  data class EdgeTooNarrow(val needed: Length, val afterRoughAllowance: Boolean) : FitFailure

  data class FaceTooThin(val needed: Length) : FitFailure

  data class EndTooSmall(val larger: Length, val smaller: Length) : FitFailure
}

/** One kind of board's answer for a piece. */
sealed interface KindFit {
  val mode: GrainMode

  /**
   * The piece gives strips up to `stripWidth` wide (by `stripHeight`, for end grain) for boards up
   * to `boardThickness` thick and `boardLength` long (edge and face grain). `rating` is the wood's
   * rating for this kind, or null when the wood is unknown.
   */
  data class Fits(
    override val mode: GrainMode,
    val stripWidth: Length,
    val stripHeight: Length?,
    val boardThickness: Length?,
    val boardLength: Length?,
    val rating: Rating?,
  ) : KindFit {
    val recommendable: Boolean
      get() = rating != Rating.NOT_SUITABLE
  }

  data class Fails(override val mode: GrainMode, val reason: FitFailure) : KindFit
}

/** The check's answer: a verdict, then edge, face and end grain in that order. */
data class PieceCheck(
  val verdict: Verdict,
  val fits: List<KindFit>,
  val size: UsableSize,
  val shortestWorthKeeping: Length,
) {
  /** Nothing fits, and only because parts are milled longer than the piece: Shop can change it. */
  val lengthIsOnlyReason: Boolean
    get() = fits.all { it is KindFit.Fails && it.reason is FitFailure.TooShort }

  /** Some kind of board could use it, and its width alone makes it not worth keeping. */
  val widthIsOnlyReason: Boolean
    get() = verdict == Verdict.NOT_WORTH_KEEPING && fits.any { it is KindFit.Fits }
}

private val KINDS = listOf(GrainMode.EDGE_GRAIN, GrainMode.FACE_GRAIN, GrainMode.END_GRAIN)

/**
 * Which kinds of board can use a piece of `size` in this shop, and how big. The rules are the cut
 * list's: each kind's parts lie in their stock as [partOrientation] says, a part is milled at least
 * `minPanelLength` long, and long-grain boards add `edgeGrainFlattenAllowance` to their thickness.
 */
fun checkPiece(
  size: PieceSize,
  wood: WoodSpecies?,
  profile: ShopProfile,
): PieceCheck {
  val usable = size.usable(profile)
  val rough = size.thickness is PieceThickness.Rough
  val fits = KINDS.map { mode ->
    when (val fit = fitFor(mode, usable, rough, profile)) {
      is KindFit.Fits -> fit.copy(rating = wood?.let { mode.rating(it.suitability).rating })
      is KindFit.Fails -> fit
    }
  }
  val usableFits = fits.filterIsInstance<KindFit.Fits>()
  val keep = usable.length >= profile.shortestWorthKeeping
  val verdict =
    when {
      usableFits.isEmpty() -> if (keep) Verdict.NO_BOARD_CAN_USE else Verdict.NOT_WORTH_KEEPING
      size.width < NARROWEST_WORTH_KEEPING -> Verdict.NOT_WORTH_KEEPING
      usableFits.none { it.recommendable } -> Verdict.NOT_FOR_CUTTING_BOARDS
      keep -> Verdict.WORTH_KEEPING
      else -> Verdict.SHORT
    }
  return PieceCheck(verdict, fits, usable, profile.shortestWorthKeeping)
}

private fun fitFor(mode: GrainMode, size: UsableSize, rough: Boolean, p: ShopProfile): KindFit {
  val boardLength = minOf(size.length - p.endTrim, LENGTH_RANGE.endInclusive)
  return when {
    size.length < p.minPanelLength -> KindFit.Fails(mode, FitFailure.TooShort(p.minPanelLength))
    mode.partOrientation() == PartOrientation.CHEAPEST -> endGrainFit(mode, size, p)
    boardLength < LENGTH_RANGE.start -> KindFit.Fails(mode, FitFailure.BoardTooShort(p.endTrim))
    else -> longGrainFit(mode, size, rough, boardLength, p)
  }
}

/**
 * The board's thickness plus `edgeGrainFlattenAllowance` is a long-grain part's height; which of
 * the piece's dimensions becomes the height depends on how the part lies in its stock.
 */
private fun longGrainFit(
  mode: GrainMode,
  size: UsableSize,
  rough: Boolean,
  boardLength: Length,
  p: ShopProfile,
): KindFit {
  val thickest = p.surfacedThickness.values.max()
  val a = p.edgeGrainFlattenAllowance
  val range = thicknessRange(mode)
  return if (mode.partOrientation() == PartOrientation.EDGE_ON) {
    val boardThickness = minOf(size.width - a, range.endInclusive)
    if (boardThickness < range.start) {
      KindFit.Fails(mode, FitFailure.EdgeTooNarrow(range.start + a, afterRoughAllowance = rough))
    } else {
      KindFit.Fits(mode, minOf(size.thickness, thickest), null, boardThickness, boardLength, null)
    }
  } else {
    val boardThickness = minOf(size.thickness - a, thickest - a, range.endInclusive)
    if (boardThickness < range.start) KindFit.Fails(mode, FitFailure.FaceTooThin(range.start + a))
    else KindFit.Fits(mode, size.width, null, boardThickness, boardLength, null)
  }
}

/**
 * An end-grain panel strip takes whichever orientation is cheaper, so either dimension may be its
 * height, which carries the panel's flattening allowance. That allowance depends only on whether
 * the shop has a planer or drum sander, so the narrowest board stands in for the panel width.
 */
private fun endGrainFit(mode: GrainMode, size: UsableSize, p: ShopProfile): KindFit {
  val smallest = BLOCK_RANGE.start
  val larger = smallest + longGrainFlattening(WIDTH_RANGE.start, p).allowance
  return if (
    maxOf(size.thickness, size.width) < larger || minOf(size.thickness, size.width) < smallest
  ) {
    KindFit.Fails(mode, FitFailure.EndTooSmall(larger, smallest))
  } else {
    KindFit.Fits(mode, size.thickness, size.width, null, null, null)
  }
}
