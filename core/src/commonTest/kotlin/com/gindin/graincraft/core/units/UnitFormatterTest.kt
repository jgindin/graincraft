package com.gindin.graincraft.core.units

import kotlin.test.Test
import kotlin.test.assertEquals

class UnitFormatterTest {
  private val sixteenths = UnitFormatter(LengthUnit.INCH, FractionPrecision.SIXTEENTH)
  private val thirtySeconds = UnitFormatter(LengthUnit.INCH, FractionPrecision.THIRTY_SECOND)
  private val metric = UnitFormatter(LengthUnit.MILLIMETRE, FractionPrecision.SIXTEENTH)

  @Test
  fun sixteenths() {
    assertEquals("1-3/4\"", sixteenths.format(inch(1, 3, 4)))
    assertEquals("13\"", sixteenths.format(inch(13)))
    assertEquals("1/8\"", sixteenths.format(inch(0, 3, 32)))
    assertEquals("1-9/16\"", sixteenths.format(inch(1, 9, 16)))
    assertEquals("0\"", sixteenths.format(inch(0, 1, 64)))
  }

  @Test
  fun thirtySeconds() {
    assertEquals("3/32\"", thirtySeconds.format(inch(0, 3, 32)))
  }

  @Test
  fun millimetres() {
    assertEquals("44.5 mm", metric.format(Length.millimetres(44.5)))
    assertEquals("25.4 mm", metric.format(inch(1)))
  }

  @Test
  fun preciseImperialGivesSixtyFourthsAndThreeDecimals() {
    assertEquals("55/64\" (0.866\")", sixteenths.formatPrecise(Length(21_997_045)))
    assertEquals("1-3/64\" (1.047\")", sixteenths.formatPrecise(Length(26_600_000)))
    assertEquals("1\" (1.000\")", sixteenths.formatPrecise(inch(1)))
    assertEquals("0\" (0.000\")", sixteenths.formatPrecise(Length.ZERO))
  }

  @Test
  fun preciseImperialRoundsAtTheHalfSixtyFourth() {
    // 63/128" is 12,501,562.5 nm: one nm below rounds down to 31/64", the next one up to 1/2".
    assertEquals("31/64\" (0.492\")", sixteenths.formatPrecise(Length(12_501_562)))
    assertEquals("1/2\" (0.492\")", sixteenths.formatPrecise(Length(12_501_563)))
  }

  @Test
  fun preciseMetricIsTenthsOfAMillimetre() {
    assertEquals("22.0 mm", metric.formatPrecise(Length(21_997_045)))
  }

  @Test
  fun fineImperialGivesSixtyFourthsWhateverThePrecision() {
    assertEquals("27/32\"", sixteenths.formatFine(inch(0, 27, 32)))
    assertEquals("1-3/64\"", sixteenths.formatFine(Length(26_600_000)))
    assertEquals("1/32\"", sixteenths.formatFine(inch(0, 1, 32)))
    assertEquals("22.0 mm", metric.formatFine(Length(21_997_045)))
  }

  /** The next quarter inch up, whatever the precision, and a size already on one is as it is. */
  @Test
  fun aLeastImperialSizeIsTheNextQuarterInch() {
    assertEquals("2\"", sixteenths.formatAtLeast(inch(1, 13, 16)))
    assertEquals("1-3/4\"", sixteenths.formatAtLeast(inch(1, 3, 4)))
    assertEquals("2\"", sixteenths.formatAtLeast(inch(1, 49, 64)))
    assertEquals("23\"", sixteenths.formatAtLeast(inch(23)))
    assertEquals("1/4\"", sixteenths.formatAtLeast(inch(0, 1, 64)))
  }

  /** A third of 10" is rounded to the nanometre, so three of them are 1 nm over 10". */
  @Test
  fun aLeastSizeIgnoresTheRoundingOfSums() {
    val third = Length(84_666_667)
    assertEquals(inch(10) + Length(1), third * 3)
    assertEquals("10\"", sixteenths.formatAtLeast(third * 3))
    assertEquals("45.0 mm", metric.formatAtLeast(Length(45_000_003)))
    assertEquals("10-1/4\"", sixteenths.formatAtLeast(inch(10) + Length(1_000)))
  }

  @Test
  fun aLeastMetricSizeIsTheNextFiveMillimetres() {
    assertEquals("50.0 mm", metric.formatAtLeast(Length(45_100_000)))
    assertEquals("45.0 mm", metric.formatAtLeast(Length(45_000_000)))
    assertEquals("585.0 mm", metric.formatAtLeast(inch(23)))
  }
}
