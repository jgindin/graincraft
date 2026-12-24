package com.jaygindin.graincraft.core.stock

import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.Nominal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StockPieceTest {
  private val profile = ShopProfile()
  private val settings = RackSettings()

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun surfaced(t: Length, w: Length, l: Length) =
    PieceSize(PieceThickness.Surfaced(t), w, l)

  private fun rough(n: Nominal, w: Length, l: Length) = PieceSize(PieceThickness.Rough(n), w, l)

  /** Example K. */
  private val k = surfaced(inch(0, 13, 16), inch(2, 1, 2), inch(20))

  /** Example L. */
  private val l = rough(Nominal.FOUR_QUARTER, inch(6, 1, 4), inch(30))

  /** Example Q. */
  private val q = rough(Nominal.EIGHT_QUARTER, inch(1), inch(40))

  @Test
  fun roughUsesSurfacedThicknessAndEdgeAllowance() {
    assertEquals(UsableSize(inch(0, 13, 16), inch(6), inch(30)), l.usable(profile, settings))
    assertEquals(UsableSize(inch(1, 3, 4), inch(0, 3, 4), inch(40)), q.usable(profile, settings))
  }

  @Test
  fun surfacedIsUsedAsEntered() {
    assertEquals(UsableSize(inch(0, 13, 16), inch(2, 1, 2), inch(20)), k.usable(profile, settings))
  }

  @Test
  fun roughEdgeAllowanceComesFromTheSettings() {
    val wider = RackSettings(roughEdgeAllowance = inch(0, 1, 2))
    assertEquals(inch(5, 3, 4), l.usable(profile, wider).width)
  }

  @Test
  fun boardFeetRoughFromNominalSurfacedFromThickness() {
    assertEquals(187.5 / 144, l.boardFeet(), 1e-9)
    assertEquals(40.625 / 144, k.boardFeet(), 1e-9)
    assertEquals(80.0 / 144, q.boardFeet(), 1e-9)
  }

  @Test
  fun thicknessLengthIsNominalWhenRough() {
    assertEquals(inch(2), q.thicknessLength())
    assertEquals(inch(0, 13, 16), k.thicknessLength())
  }

  @Test
  fun valueRoundsHalfUp() {
    assertEquals(1237L, valueOf(l.boardFeet(), 950))
    assertEquals(1L, valueOf(1.0, 1))
    assertEquals(1L, valueOf(0.5, 1))
    assertEquals(0L, valueOf(0.49, 1))
    assertEquals(35L, valueOf(0.35, 100))
  }

  @Test
  fun sizeErrors() {
    assertEquals(
      mapOf("width" to SizeError.TOO_SMALL),
      surfaced(inch(1), inch(0, 1, 32), inch(20)).errors(),
    )
    assertEquals(
      mapOf("length" to SizeError.TOO_LONG),
      surfaced(inch(1), inch(4), inch(241)).errors(),
    )
    assertEquals(
      mapOf("width" to SizeError.TOO_WIDE),
      surfaced(inch(1), inch(25), inch(20)).errors(),
    )
    assertEquals(
      mapOf("thickness" to SizeError.TOO_THICK),
      surfaced(inch(4, 1, 16), inch(4), inch(20)).errors(),
    )
    assertEquals(
      mapOf("thickness" to SizeError.TOO_SMALL),
      surfaced(inch(0, 1, 32), inch(4), inch(20)).errors(),
    )
    assertTrue(rough(Nominal.EIGHT_QUARTER, inch(4), inch(20)).errors().isEmpty())
    assertTrue(surfaced(inch(4), inch(24), inch(240)).errors().isEmpty())
    assertTrue(surfaced(inch(0, 1, 16), inch(0, 1, 16), inch(0, 1, 16)).errors().isEmpty())
  }

  @Test
  fun eachErrorNamesItsBound() {
    assertEquals(inch(0, 1, 16), SizeError.TOO_SMALL.bound)
    assertEquals(inch(240), SizeError.TOO_LONG.bound)
    assertEquals(inch(24), SizeError.TOO_WIDE.bound)
    assertEquals(inch(4), SizeError.TOO_THICK.bound)
  }

  @Test
  fun aLeftoverFitsOnlyWithinItsParent() {
    val parent = rough(Nominal.FOUR_QUARTER, inch(6), inch(30))
    assertTrue(surfaced(inch(1), inch(6), inch(30)).fitsIn(parent))
    assertFalse(surfaced(inch(1, 1, 16), inch(6), inch(30)).fitsIn(parent))
    assertFalse(surfaced(inch(1), inch(6, 1, 16), inch(30)).fitsIn(parent))
    assertFalse(surfaced(inch(1), inch(6), inch(31)).fitsIn(parent))
  }
}
