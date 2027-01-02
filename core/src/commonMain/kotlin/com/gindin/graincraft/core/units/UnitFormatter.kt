package com.gindin.graincraft.core.units

enum class FractionPrecision(val denominator: Int) {
  SIXTEENTH(16),
  THIRTY_SECOND(32),
}

/** The only route from a [Length] to text the user reads. */
class UnitFormatter(val unit: LengthUnit, val precision: FractionPrecision) {
  fun format(length: Length): String =
    when (unit) {
      LengthUnit.INCH -> formatInches(length)
      LengthUnit.MILLIMETRE -> formatMillimetres(length)
    }

  /**
   * A length that comes from an angle, which seldom lands on a ruler mark: inches as the nearest
   * 64th plus the true value to three decimals (`55/64" (0.866")`), millimetres to 0.1 as [format]
   * gives.
   */
  fun formatPrecise(length: Length): String =
    when (unit) {
      LengthUnit.INCH ->
        "${formatFraction(length, PRECISE_DENOMINATOR)} (${decimalInches(length)}\")"
      LengthUnit.MILLIMETRE -> formatMillimetres(length)
    }

  /**
   * A size the shop makes finer than the user's precision: a resaw fence, where a 32nd either way
   * would leave one half too thin, or one of many strips, whose roundings would add up. Inches to
   * the 64th, millimetres as [format] gives.
   */
  fun formatFine(length: Length): String =
    when (unit) {
      LengthUnit.INCH -> formatFraction(length, PRECISE_DENOMINATOR)
      LengthUnit.MILLIMETRE -> formatMillimetres(length)
    }

  /**
   * The smallest size to look for when buying, rounded up, never down, to a size worth measuring at
   * the lumber yard: the next 1/4", or 5 mm. A size over one by no more than the rounding of a sum
   * stays on it.
   */
  fun formatAtLeast(length: Length): String {
    val step = if (unit == LengthUnit.INCH) Length.NM_PER_INCH / 4 else BUYING_STEP_MM
    return formatFine(
      Length((length.nanometres + step - 1 - SUM_ROUNDING_NM).floorDiv(step) * step),
    )
  }

  private fun decimalInches(length: Length): String {
    val inch = Length.NM_PER_INCH
    val thousandths = (2 * length.nanometres * THOUSAND + inch).floorDiv(2 * inch)
    return "${thousandths / THOUSAND}.${(thousandths % THOUSAND).toString().padStart(3, '0')}"
  }

  private fun formatInches(length: Length): String = formatFraction(length, precision.denominator)

  private fun formatFraction(length: Length, d: Int): String {
    val step = Length.NM_PER_INCH / d
    val parts = (2 * length.nanometres + step).floorDiv(2 * step)
    val whole = parts / d
    val rem = (parts % d).toInt()
    if (rem == 0) return "$whole\""
    val g = gcd(rem, d)
    val fraction = "${rem / g}/${d / g}"
    return if (whole == 0L) "$fraction\"" else "$whole-$fraction\""
  }

  private fun formatMillimetres(length: Length): String {
    val tenths = (length.nanometres + HALF_TENTH_MM).floorDiv(TENTH_MM)
    return "${tenths / 10}.${tenths % 10} mm"
  }

  private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

  private companion object {
    const val PRECISE_DENOMINATOR = 64
    const val THOUSAND = 1000L
    const val TENTH_MM = 100_000L
    const val HALF_TENTH_MM = TENTH_MM / 2
    // Lengths are whole nanometres, so each one added up may be half a nanometre off.
    const val SUM_ROUNDING_NM = 10L
    const val BUYING_STEP_MM = 50 * TENTH_MM
  }
}
