package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.FractionPrecision
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.LengthUnit
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.units.UnitFormatter
import com.gindin.graincraft.core.wood.WoodCatalog
import kotlin.test.Test
import kotlin.test.assertEquals

/** The design's verdict and line texts, word for word. */
class PieceCheckTextTest {
  private val f = UnitFormatter(LengthUnit.INCH, FractionPrecision.SIXTEENTH)
  private val profile = ShopProfile()

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun surfaced(t: Length, w: Length, l: Length) =
    PieceSize(PieceThickness.Surfaced(t), w, l)

  private fun text(size: PieceSize, woodId: String?, p: ShopProfile = profile): List<String> {
    val wood = woodId?.let { WoodCatalog.byId(it) }
    val check = checkPiece(size, wood, p)
    return listOf(check.headline(f)) + check.lines(wood?.name, f)
  }

  private val l = PieceSize(PieceThickness.Rough(Nominal.FOUR_QUARTER), inch(6, 1, 4), inch(30))
  private val m = surfaced(inch(0, 13, 16), inch(3), inch(10))

  @Test
  fun worthKeeping() {
    assertEquals(
      listOf(
        "Worth keeping. Good for:",
        """Edge grain: strips up to 13/16" wide, boards up to 2-7/16" thick and 18" long.""",
        """Face grain: boards up to 3/4" thick, strips up to 2-1/2" wide and 18" long.""",
        """End grain: panel strips up to 13/16" × 2-1/2".""",
      ),
      text(surfaced(inch(0, 13, 16), inch(2, 1, 2), inch(20)), "black-walnut"),
    )
  }

  @Test
  fun tooShort() {
    assertEquals(
      listOf("Not worth keeping:", """Too short: parts are milled at least 12" long."""),
      text(m, "black-walnut"),
    )
    assertEquals(
      listOf(
        "No board can use it:",
        """Too short: parts are milled at least 12" long.""",
        "Lower Minimum panel length in Shop to use it.",
      ),
      text(m, "black-walnut", profile.copy(shortestWorthKeeping = inch(8))),
    )
  }

  /** A board could still use it, but which ones isn't what the owner needs to read. */
  @Test
  fun tooNarrow() {
    val rip = surfaced(inch(0, 13, 16), inch(0, 1, 2), inch(24))
    assertEquals(
      listOf("Not worth keeping:", """Narrower than 3/4"."""),
      text(rip, "black-walnut"),
    )
    assertEquals(listOf("Not worth keeping:", """Narrower than 3/4"."""), text(rip, null))
    val metric = UnitFormatter(LengthUnit.MILLIMETRE, FractionPrecision.SIXTEENTH)
    assertEquals(
      listOf("Narrower than 19.1 mm."),
      checkPiece(rip, null, profile).lines(null, metric),
    )
  }

  @Test
  fun short() {
    assertEquals(
      """Usable, but shorter than the 36" you keep. Good for:""",
      text(l, "american-cherry", profile.copy(shortestWorthKeeping = inch(36)))[0],
    )
  }

  @Test
  fun eachReason() {
    assertEquals(
      listOf(
        "No board can use it:",
        """Edge grain: too narrow. A strip stands on edge, so the thinnest board needs 13/16" """ +
          "of width.",
        """Face grain: too thin. The thinnest board needs 9/16" of thickness.""",
        """End grain: too small. The smallest end-grain strip is 5/16" × 1/4".""",
      ),
      text(surfaced(inch(0, 1, 8), inch(0, 1, 8), inch(30)), "black-walnut"),
    )
    val q = PieceSize(PieceThickness.Rough(Nominal.EIGHT_QUARTER), inch(1), inch(40))
    val check = checkPiece(q, WoodCatalog.byId("black-walnut"), profile)
    assertEquals(
      """Edge grain: too narrow. A strip stands on edge, so the thinnest board needs 13/16" """ +
        "of width, after the rough edge allowance.",
      check.fits[0].text("Black Walnut", f),
    )
  }

  @Test
  fun boardTooShort() {
    val shortShop = profile.copy(minPanelLength = inch(7))
    val check = checkPiece(surfaced(inch(1), inch(3), inch(7)), null, shortShop)
    assertEquals(
      listOf("""End grain: panel strips up to 1" × 3".""", "Wood unknown: rating not checked."),
      check.lines(null, f),
    )
    val stick = checkPiece(surfaced(inch(0, 1, 8), inch(0, 1, 8), inch(7)), null, shortShop)
    assertEquals(
      listOf(
        "Not worth keeping:",
        """Edge and face grain: too short for a 6" board after the 2" end trim.""",
        """End grain: too small. The smallest end-grain strip is 5/16" × 1/4".""",
      ),
      listOf(stick.headline(f)) + stick.lines(null, f),
    )
  }

  @Test
  fun ratings() {
    assertEquals(
      listOf(
        "Worth keeping. Good for:",
        """Edge grain: strips up to 13/16" wide, boards up to 3" thick and 28" long — use Red """ +
          "Oak with care for edge grain.",
        """Face grain: boards up to 3/4" thick, strips up to 6" wide and 28" long — use Red Oak """ +
          "with care for face grain.",
        """End grain: panel strips up to 13/16" × 6" — Red Oak is not recommended for end grain.""",
      ),
      text(l, "red-oak"),
    )
    assertEquals(
      listOf(
        "No cutting board should use it:",
        """Edge grain: strips up to 13/16" wide, boards up to 3" thick and 28" long — Eastern """ +
          "White Pine is not recommended for edge grain.",
        """Face grain: boards up to 3/4" thick, strips up to 6" wide and 28" long — Eastern """ +
          "White Pine is not recommended for face grain.",
        """End grain: panel strips up to 13/16" × 6" — Eastern White Pine is not recommended for """ +
          "end grain.",
      ),
      text(l, "eastern-white-pine"),
    )
    assertEquals(
      listOf("Not worth keeping:", """Too short: parts are milled at least 12" long."""),
      text(m, "eastern-white-pine"),
    )
  }

  @Test
  fun unknownWood() {
    assertEquals("Wood unknown: rating not checked.", text(l, null).last())
  }
}
