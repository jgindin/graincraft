package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.wood.Rating
import com.gindin.graincraft.core.wood.WoodCatalog
import com.gindin.graincraft.core.wood.WoodSpecies
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The design's worked examples K to U, with the default shop. */
class PieceCheckTest {
  private val profile = ShopProfile()
  private val walnut = WoodCatalog.byId("black-walnut")
  private val cherry = WoodCatalog.byId("american-cherry")
  private val maple = WoodCatalog.byId("hard-maple")
  private val redOak = WoodCatalog.byId("red-oak")
  private val pine = WoodCatalog.byId("eastern-white-pine")

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun surfaced(t: Length, w: Length, l: Length) =
    PieceSize(PieceThickness.Surfaced(t), w, l)

  private fun rough(n: Nominal, w: Length, l: Length) = PieceSize(PieceThickness.Rough(n), w, l)

  private val edge = GrainMode.EDGE_GRAIN
  private val face = GrainMode.FACE_GRAIN
  private val end = GrainMode.END_GRAIN

  private fun edgeFits(strip: Length, t: Length, l: Length, r: Rating? = Rating.RECOMMENDED) =
    KindFit.Fits(edge, strip, null, t, l, r)

  private fun faceFits(strip: Length, t: Length, l: Length, r: Rating? = Rating.RECOMMENDED) =
    KindFit.Fits(face, strip, null, t, l, r)

  private fun endFits(t: Length, w: Length, r: Rating? = Rating.RECOMMENDED) =
    KindFit.Fits(end, t, w, null, null, r)

  private val k = surfaced(inch(0, 13, 16), inch(2, 1, 2), inch(20))
  private val l = rough(Nominal.FOUR_QUARTER, inch(6, 1, 4), inch(30))
  private val m = surfaced(inch(0, 13, 16), inch(3), inch(10))

  @Test
  fun exampleK() {
    val check = checkPiece(k, walnut, profile)
    assertEquals(Verdict.WORTH_KEEPING, check.verdict)
    assertEquals(
      listOf(
        edgeFits(inch(0, 13, 16), inch(2, 7, 16), inch(18)),
        faceFits(inch(2, 1, 2), inch(0, 3, 4), inch(18), Rating.RECOMMENDED),
        endFits(inch(0, 13, 16), inch(2, 1, 2)),
      ),
      check.fits,
    )
    assertFalse(check.lengthIsOnlyReason)
  }

  @Test
  fun exampleL() {
    val check = checkPiece(l, cherry, profile)
    assertEquals(Verdict.WORTH_KEEPING, check.verdict)
    assertEquals(UsableSize(inch(0, 13, 16), inch(6), inch(30)), check.size)
    assertEquals(
      listOf(
        edgeFits(inch(0, 13, 16), inch(3), inch(28)),
        faceFits(inch(6), inch(0, 3, 4), inch(28)),
        endFits(inch(0, 13, 16), inch(6)),
      ),
      check.fits,
    )
  }

  @Test
  fun exampleM() {
    val tooShort = FitFailure.TooShort(inch(12))
    val check = checkPiece(m, walnut, profile)
    assertEquals(Verdict.NOT_WORTH_KEEPING, check.verdict)
    assertEquals(
      listOf(edge, face, end).map { KindFit.Fails(it, tooShort) },
      check.fits,
    )
    assertTrue(check.lengthIsOnlyReason)

    val keepEight = profile.copy(shortestWorthKeeping = inch(8))
    val kept = checkPiece(m, walnut, keepEight)
    assertEquals(Verdict.NO_BOARD_CAN_USE, kept.verdict)
    assertTrue(kept.lengthIsOnlyReason)

    val shortShop = profile.copy(minPanelLength = inch(10))
    val fits = checkPiece(m, walnut, shortShop.copy(shortestWorthKeeping = inch(8)))
    assertEquals(Verdict.WORTH_KEEPING, fits.verdict)
    assertEquals(
      listOf(
        edgeFits(inch(0, 13, 16), inch(2, 15, 16), inch(8)),
        faceFits(inch(3), inch(0, 3, 4), inch(8)),
        endFits(inch(0, 13, 16), inch(3)),
      ),
      fits.fits,
    )
  }

  @Test
  fun exampleN() {
    val check = checkPiece(surfaced(inch(0, 1, 4), inch(3), inch(24)), maple, profile)
    assertEquals(Verdict.WORTH_KEEPING, check.verdict)
    assertEquals(
      listOf(
        edgeFits(inch(0, 1, 4), inch(2, 15, 16), inch(22)),
        KindFit.Fails(face, FitFailure.FaceTooThin(inch(0, 9, 16))),
        endFits(inch(0, 1, 4), inch(3)),
      ),
      check.fits,
    )
  }

  @Test
  fun exampleO() {
    val check = checkPiece(surfaced(inch(0, 13, 16), inch(0, 1, 2), inch(24)), walnut, profile)
    assertEquals(Verdict.NOT_WORTH_KEEPING, check.verdict)
    assertEquals(
      listOf(
        KindFit.Fails(edge, FitFailure.EdgeTooNarrow(inch(0, 13, 16), afterRoughAllowance = false)),
        faceFits(inch(0, 1, 2), inch(0, 3, 4), inch(22)),
        endFits(inch(0, 13, 16), inch(0, 1, 2)),
      ),
      check.fits,
    )
  }

  @Test
  fun exampleP() {
    val check = checkPiece(surfaced(inch(0, 1, 8), inch(0, 1, 8), inch(30)), walnut, profile)
    assertEquals(Verdict.NO_BOARD_CAN_USE, check.verdict)
    assertEquals(
      listOf(
        KindFit.Fails(edge, FitFailure.EdgeTooNarrow(inch(0, 13, 16), afterRoughAllowance = false)),
        KindFit.Fails(face, FitFailure.FaceTooThin(inch(0, 9, 16))),
        KindFit.Fails(end, FitFailure.EndTooSmall(inch(0, 5, 16), inch(0, 1, 4))),
      ),
      check.fits,
    )
    assertFalse(check.lengthIsOnlyReason)
  }

  @Test
  fun exampleQ() {
    val check = checkPiece(rough(Nominal.EIGHT_QUARTER, inch(1), inch(40)), walnut, profile)
    assertEquals(Verdict.WORTH_KEEPING, check.verdict)
    assertEquals(
      listOf(
        KindFit.Fails(edge, FitFailure.EdgeTooNarrow(inch(0, 13, 16), afterRoughAllowance = true)),
        faceFits(inch(0, 3, 4), inch(1, 11, 16), inch(36)),
        endFits(inch(1, 3, 4), inch(0, 3, 4)),
      ),
      check.fits,
    )
  }

  @Test
  fun exampleS() {
    val check = checkPiece(surfaced(inch(3), inch(4), inch(24)), walnut, profile)
    assertEquals(
      listOf(
        edgeFits(inch(1, 3, 4), inch(3), inch(22)),
        faceFits(inch(4), inch(1, 11, 16), inch(22)),
        endFits(inch(3), inch(4)),
      ),
      check.fits,
    )
  }

  @Test
  fun capsAtThickestStock() {
    val thick =
      profile.copy(
        surfacedThickness = profile.surfacedThickness + (Nominal.EIGHT_QUARTER to inch(2)),
      )
    val check = checkPiece(surfaced(inch(3), inch(4), inch(24)), walnut, thick)
    assertEquals(edgeFits(inch(2), inch(3), inch(22)), check.fits[0])
    assertEquals(faceFits(inch(4), inch(1, 15, 16), inch(22)), check.fits[1])
  }

  @Test
  fun exampleT() {
    val stick = surfaced(inch(0, 5, 16), inch(0, 1, 4), inch(20))
    val noPlaner = profile.copy(planerMaxWidth = null, drumSanderMaxWidth = null)
    val check = checkPiece(stick, walnut, noPlaner)
    assertEquals(Verdict.NO_BOARD_CAN_USE, check.verdict)
    assertEquals(
      KindFit.Fails(end, FitFailure.EndTooSmall(inch(0, 3, 8), inch(0, 1, 4))),
      check.fits[2],
    )

    val withPlaner = checkPiece(stick, walnut, profile)
    assertEquals(Verdict.NOT_WORTH_KEEPING, withPlaner.verdict)
    assertEquals(endFits(inch(0, 5, 16), inch(0, 1, 4)), withPlaner.fits[2])
  }

  @Test
  fun exampleU() {
    val oak = checkPiece(l, redOak, profile)
    assertEquals(Verdict.WORTH_KEEPING, oak.verdict)
    assertEquals(
      listOf(Rating.CAUTION, Rating.CAUTION, Rating.NOT_SUITABLE),
      oak.fits.map { (it as KindFit.Fits).rating },
    )

    assertEquals(Verdict.NOT_FOR_CUTTING_BOARDS, checkPiece(l, pine, profile).verdict)
    assertEquals(Verdict.NOT_WORTH_KEEPING, checkPiece(m, pine, profile).verdict)
  }

  @Test
  fun shortVerdict() {
    val keepLong = profile.copy(shortestWorthKeeping = inch(24))
    assertEquals(Verdict.SHORT, checkPiece(k, walnut, keepLong).verdict)
    // Too short to keep doesn't hide that no cutting board should use it.
    assertEquals(Verdict.NOT_FOR_CUTTING_BOARDS, checkPiece(k, pine, keepLong).verdict)
    val exactlyKept = profile.copy(shortestWorthKeeping = inch(20))
    assertEquals(Verdict.WORTH_KEEPING, checkPiece(k, walnut, exactlyKept).verdict)
  }

  /** The width as typed counts, and the plan may still cut strips from what isn't worth keeping. */
  @Test
  fun narrowerThanThreeQuartersIsNotWorthKeeping() {
    fun verdict(size: PieceSize, wood: WoodSpecies? = walnut, p: ShopProfile = profile) =
      checkPiece(size, wood, p).verdict
    val narrow = surfaced(inch(1, 3, 4), inch(0, 3, 4) - Length(1), inch(30))
    assertEquals(Verdict.NOT_WORTH_KEEPING, verdict(narrow))
    assertTrue(checkPiece(narrow, walnut, profile).fits.any { it is KindFit.Fits })
    assertEquals(Verdict.WORTH_KEEPING, verdict(surfaced(inch(1, 3, 4), inch(0, 3, 4), inch(30))))
    // A thin piece can be wide enough, and the rough edge isn't taken off first.
    assertEquals(Verdict.WORTH_KEEPING, verdict(surfaced(inch(0, 1, 4), inch(3), inch(24))))
    assertEquals(
      Verdict.WORTH_KEEPING,
      verdict(rough(Nominal.EIGHT_QUARTER, inch(0, 7, 8), inch(30))),
    )
    // Neither the wood nor a length the owner keeps less of hides the width.
    assertEquals(Verdict.NOT_WORTH_KEEPING, verdict(narrow, pine))
    assertEquals(Verdict.NOT_WORTH_KEEPING, verdict(narrow, null))
    assertEquals(
      Verdict.NOT_WORTH_KEEPING,
      verdict(narrow, p = profile.copy(shortestWorthKeeping = inch(36))),
    )
  }

  @Test
  fun boardTooShortAfterEndTrim() {
    val shortShop = profile.copy(minPanelLength = inch(7))
    val check = checkPiece(surfaced(inch(1), inch(3), inch(7)), walnut, shortShop)
    val tooShort = FitFailure.BoardTooShort(inch(2))
    assertEquals(KindFit.Fails(edge, tooShort), check.fits[0])
    assertEquals(KindFit.Fails(face, tooShort), check.fits[1])
    assertTrue(check.fits[2] is KindFit.Fits)
  }

  @Test
  fun unknownWoodChecksSizeOnly() {
    val check = checkPiece(l, null, profile)
    assertEquals(Verdict.WORTH_KEEPING, check.verdict)
    assertTrue(check.fits.all { it is KindFit.Fits && it.rating == null })
  }
}
