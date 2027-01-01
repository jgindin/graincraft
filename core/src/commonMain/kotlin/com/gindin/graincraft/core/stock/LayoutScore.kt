package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.sum

/**
 * How good a layout of one wood's strips is. [BEST_LAYOUT_FIRST] compares two; what each part
 * counts is described there. Every part is a whole number, so every device agrees.
 */
internal data class LayoutScore(
  val unplaced: Int,
  val woodUsed: Volume,
  val pieces: Int,
  val pieceLengths: Length,
  val pieceWidths: Length,
  val crosscuts: Int,
  val planedAgain: Int,
  val planerSettings: Int,
  val largestLeftover: Volume,
) {
  /** The score of both layouts together, when they share no piece. */
  operator fun plus(o: LayoutScore) =
    LayoutScore(
      unplaced + o.unplaced,
      woodUsed + o.woodUsed,
      pieces + o.pieces,
      pieceLengths + o.pieceLengths,
      pieceWidths + o.pieceWidths,
      crosscuts + o.crosscuts,
      planedAgain + o.planedAgain,
      planerSettings + o.planerSettings,
      maxOf(largestLeftover, o.largestLeftover),
    )

  companion object {
    /** No piece cut, and this many strips placed nowhere. */
    fun uncut(unplaced: Int) =
      LayoutScore(unplaced, Volume.ZERO, 0, Length.ZERO, Length.ZERO, 0, 0, 0, Volume.ZERO)
  }
}

/**
 * The rules for the better of two layouts, the first difference deciding. This is the only place
 * that ranks them: wood comes before work, and another order is these lines in another order. But
 * the searches rely on two things to know when to give up. Rule 1 stays before rule 2, or leaving a
 * strip out would be a way to use less wood. And rule 6 stays last, as the only part that another
 * piece or section can improve, and only by making an earlier one worse.
 */
internal val BEST_LAYOUT_FIRST: Comparator<LayoutScore> =
  // 1. More strips placed.
  compareBy<LayoutScore> { it.unplaced }
    // 2. Less wood used up: what was in the pieces and isn't in a leftover worth keeping.
    .thenBy { it.woodUsed }
    // 3. Fewer pieces cut into; then shorter ones, then narrower ones, so long and wide boards stay
    // whole.
    .thenBy { it.pieces }
    .thenBy { it.pieceLengths }
    .thenBy { it.pieceWidths }
    // 4. Fewer crosscuts, which is one for each section.
    .thenBy { it.crosscuts }
    // 5. Fewer strips planed again after ripping; then fewer thicknesses to set the planer to, each
    // piece being worked on its own.
    .thenBy { it.planedAgain }
    .thenBy { it.planerSettings }
    // 6. The larger single leftover, of those worth keeping.
    .thenByDescending { it.largestLeftover }

// 7. Layouts equal by all of these: the search keeps the one it found first. It starts from the
// greedy layout and tries strips, pieces and places in a fixed order, the pieces by their labels.

/**
 * The narrowest leftover that a layout counts as saved wood. The keep-or-toss check asks for no
 * width of a piece thick enough for a face-grain board, but nobody planes strips again to save a
 * 1/8" sliver.
 */
private val NARROWEST_SAVED = Length.inches(0, 3, 4)

/** What is left of pieces and what it counts for, in one shop. */
internal class LeftoverRules(private val profile: ShopProfile) {
  private val kept = HashMap<PieceSize, Boolean>()

  /**
   * Whether a leftover of this size counts as saved: the keep-or-toss check would keep it, and it
   * is at least [NARROWEST_SAVED] wide. The check is asked without the wood, whose rating is the
   * same for the board the leftover comes from.
   */
  fun keeps(size: PieceSize): Boolean =
    kept.getOrPut(size) {
      size.width >= NARROWEST_SAVED &&
        checkPiece(size, null, profile).verdict == Verdict.WORTH_KEEPING
    }

  /**
   * How thick a piece and its end count. Rough lumber is as thick as its name says, or as the shop
   * can surface it to where that is more, so that no offcut is more wood than it was cut from.
   */
  fun stockThickness(size: PieceSize): Length =
    maxOf(size.thicknessLength(), size.usable(profile).thickness)

  /**
   * Scores a piece of this [size] cut into [sections]. Wood is measured as it is in the rack: rough
   * lumber at its [stockThickness] and full width. So everything the cutting takes counts as used
   * up: the strips, every kerf, the edge that is jointed off, the ends of strips shorter than their
   * section and the leftovers not worth keeping.
   *
   * What the planer takes off an edge offcut counts too, or a wide thick board would be planed down
   * for one thin strip as if that cost nothing. But each of a piece's offcuts counts as if it were
   * as thick as the piece's thickest section. Otherwise a thin strip would be put beside thicker
   * ones, and planed again, only to leave another offcut a little thicker.
   */
  fun score(size: PieceSize, sections: List<PlanSection>): LayoutScore {
    val along = sections.map { it.length }.sum() + profile.kerf * sections.size
    val thickest = sections.maxOf { it.planedTo }
    val settings = planerSettings(size, sections.flatMap { s -> s.strips.map { it.thickness } })
    return sections.zip(leftovers(size, sections, profile).edges).fold(
      piece(size, along, settings),
    ) { sum, (section, edge) ->
      sum + section(edge, thickest, section.strips.count { it.thickness < section.planedTo })
    }
  }

  /** What a piece adds to a score by itself, when its sections take [along], kerfs and all. */
  fun piece(size: PieceSize, along: Length, planerSettings: Int): LayoutScore {
    val stock = stockThickness(size)
    val end = endLeft(size, along)?.takeIf(::keeps)
    val saved = end?.let { Volume.of(stock, it.width, it.length) } ?: Volume.ZERO
    return LayoutScore(
      unplaced = 0,
      woodUsed = Volume.of(stock, size.width, size.length) - saved,
      pieces = 1,
      pieceLengths = size.length,
      pieceWidths = size.width,
      crosscuts = 0,
      planedAgain = 0,
      planerSettings = planerSettings,
      largestLeftover = saved,
    )
  }

  /** What a section adds: its [edge] offcut is taken off the wood used, as thick as [countsAs]. */
  fun section(edge: PieceSize?, countsAs: Length, planedAgain: Int): LayoutScore {
    val kept = edge?.takeIf(::keeps)
    return LayoutScore.uncut(0)
      .copy(
        woodUsed =
          Volume.ZERO - (kept?.let { Volume.of(countsAs, it.width, it.length) } ?: Volume.ZERO),
        crosscuts = 1,
        planedAgain = planedAgain,
        largestLeftover = kept?.volume() ?: Volume.ZERO,
      )
  }
}

/**
 * How often the planer is set for a piece whose strips have these thicknesses. A surfaced piece may
 * have one of them as it is.
 */
internal fun planerSettings(size: PieceSize, thicknesses: List<Length>): Int {
  val asItIs = (size.thickness as? PieceThickness.Surfaced)?.thickness
  return thicknesses.distinct().count { it != asItIs }
}

internal fun PieceSize.volume() = Volume.of(thicknessLength(), width, length)

/** How many bits of a number are multiplied at a time. */
private const val HALF = 31
private const val LOW_HALF = (1L shl HALF) - 1
private const val LOW = (1L shl 2 * HALF) - 1

/** More than any lumber: miles of it, and 7 feet thick. */
private val LONGEST_MEASURED = Length(1L shl 42)
private val THICKEST_MEASURED = Length(1L shl HALF)

/**
 * The size a piece is planned with. A file may hold a piece of any size, and a mistyped one over
 * the largest that a [Volume] is made for is taken to be just that large.
 */
internal fun PieceSize.measured(): PieceSize {
  val t = thickness
  return PieceSize(
    if (t is PieceThickness.Surfaced) PieceThickness.Surfaced(minOf(t.thickness, THICKEST_MEASURED))
    else t,
    minOf(width, LONGEST_MEASURED),
    minOf(length, LONGEST_MEASURED),
  )
}

/**
 * An exact volume in cubic nanometres: [high] times 2^62, and [low], which is under 2^62. A `Long`
 * holds no board's volume, and not every board's area. It is exact for sizes up to the largest that
 * is [measured].
 */
internal data class Volume(val high: Long, val low: Long) : Comparable<Volume> {
  operator fun plus(o: Volume) = carried(high + o.high, low + o.low)

  operator fun minus(o: Volume) = carried(high - o.high, low - o.low)

  override fun compareTo(other: Volume): Int =
    if (high != other.high) high.compareTo(other.high) else low.compareTo(other.low)

  companion object {
    val ZERO = Volume(0, 0)

    fun of(thickness: Length, width: Length, length: Length): Volume {
      val w = width.nanometres
      val l = length.nanometres
      val area =
        carried((w shr HALF) * (l shr HALF), (w and LOW_HALF) * (l and LOW_HALF)) +
          shifted((w shr HALF) * (l and LOW_HALF)) +
          shifted((w and LOW_HALF) * (l shr HALF))
      val t = thickness.nanometres
      return carried(area.high * t, (area.low and LOW_HALF) * t) + shifted((area.low shr HALF) * t)
    }

    /** [n] times 2^31. */
    private fun shifted(n: Long) = Volume(n shr HALF, (n and LOW_HALF) shl HALF)

    private fun carried(high: Long, low: Long) = Volume(high + (low shr 2 * HALF), low and LOW)
  }
}
