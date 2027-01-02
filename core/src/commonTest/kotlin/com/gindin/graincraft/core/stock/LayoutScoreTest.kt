package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LayoutScoreTest {
  private val rules = LeftoverRules(ShopProfile())

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun section(length: Length, vararg cuts: Pair<Length, Length>) =
    PlanSection(length, cuts.mapIndexed { i, (t, rip) -> PlacedStrip(i, t, rip) })

  @Test
  fun volumesAreExactPastWhatALongHolds() {
    val nm = Length(1)
    assertEquals(Volume(0, 24), Volume.of(Length(2), Length(3), Length(4)))
    val most = Volume.of(inch(4), inch(24), inch(240))
    val oneLess = Volume.of(inch(4) - nm, inch(24), inch(240))
    assertEquals(Volume.of(nm, inch(24), inch(240)), most - oneLess)
    assertTrue(oneLess < most)
    assertEquals(most, oneLess + Volume.of(nm, inch(24), inch(240)))
    assertEquals(Volume.ZERO, most - most)
    // Turning a block over doesn't change its volume.
    assertEquals(most, Volume.of(inch(24), inch(4), inch(240)))
  }

  /**
   * WAL 14 is 2 × 6-1/4 × 50 in the rack. Two 23" sections leave 3-3/4", too short to keep. Beside
   * the one large strip is 6 − 1-9/16 − 1/8 = 4-5/16, beside the three others 6 − 4-1/2 − 3/8 =
   * 1-1/8. Both count as thick as the thickest section, 1-5/8.
   */
  @Test
  fun exampleV() {
    val large = inch(1, 5, 8) to inch(1, 9, 16)
    val small = inch(1, 9, 16) to inch(1, 1, 2)
    val cuts = listOf(section(inch(23), large), section(inch(23), small, small, small))
    val left = Volume.of(inch(1, 5, 8), inch(5, 7, 16), inch(23))
    assertEquals(
      LayoutScore(
        unplaced = 0,
        woodUsed = Volume.of(inch(2), inch(6, 1, 4), inch(50)) - left,
        pieces = 1,
        pieceLengths = inch(50),
        pieceWidths = inch(6, 1, 4),
        crosscuts = 2,
        planedAgain = 0,
        planerSettings = 2,
        largestLeftover = Volume.of(inch(1, 5, 8), inch(4, 5, 16), inch(23)),
      ),
      rules.score(PlanExamples.wal14.size, cuts),
    )
  }

  /**
   * A shop may say that its 4/4 is 1-1/4" once surfaced. Then the board was at least that thick, or
   * an offcut planed to 1-1/4" would be more wood than it was cut from. Two sections are 3 × 20 and
   * a kerf each, and leave two offcuts 2-3/4 wide.
   */
  @Test
  fun aBoardIsAsThickAsItCanBePlaned() {
    val shop =
      ShopProfile().let {
        it.copy(surfacedThickness = it.surfacedThickness + (Nominal.FOUR_QUARTER to inch(1, 1, 4)))
      }
    val thick = LeftoverRules(shop)
    val board =
      PlanExamples.wal14.copy(size = PlanExamples.rough(Nominal.FOUR_QUARTER, inch(6), inch(60)))
    val cut = section(inch(20), inch(1, 1, 4) to inch(2, 7, 8))
    val whole = Volume.of(inch(1, 1, 4), inch(6), inch(60))
    val edge = Volume.of(inch(1, 1, 4), inch(2, 3, 4), inch(20))
    val one = thick.score(board.size, listOf(cut))
    val two = thick.score(board.size, listOf(cut, cut))
    val end = Volume.of(inch(1, 1, 4), inch(6), inch(39, 7, 8))
    assertEquals(whole - edge - end, one.woodUsed)
    assertEquals(end, one.largestLeftover)
    val shorter = Volume.of(inch(1, 1, 4), inch(6), inch(19, 3, 4))
    assertEquals(whole - edge - edge - shorter, two.woodUsed)
  }

  /** 200 × 100 inches is more square nanometres than a `Long` holds. */
  @Test
  fun aVolumeIsExactWhereItsAreaOverflows() {
    val strips = List(100) { Volume.of(inch(1, 1, 16), inch(1), inch(200)) }
    assertEquals(
      strips.fold(Volume.ZERO, Volume::plus),
      Volume.of(inch(1, 1, 16), inch(100), inch(200)),
    )
    assertTrue(Volume.of(inch(1), inch(100), inch(200)) < Volume.of(inch(1), inch(100), inch(201)))
  }

  /** The end is as the piece was entered: 2 thick, 6-1/4 wide and 26-7/8 long. */
  @Test
  fun aLongEndIsSavedAtItsRoughSize() {
    val small = inch(1, 9, 16) to inch(1, 1, 2)
    val score = rules.score(PlanExamples.wal14.size, listOf(section(inch(23), small, small, small)))
    val end = Volume.of(inch(2), inch(6, 1, 4), inch(26, 7, 8))
    val edge = Volume.of(inch(1, 9, 16), inch(1, 1, 8), inch(23))
    assertEquals(Volume.of(inch(2), inch(6, 1, 4), inch(50)) - end - edge, score.woodUsed)
    assertEquals(end, score.largestLeftover)
  }

  @Test
  fun stripsThinnerThanTheirSectionArePlanedAgain() {
    val thick = inch(1, 5, 8) to inch(1)
    val thin = inch(1) to inch(1)
    val score =
      rules.score(
        PlanExamples.wal14.size,
        listOf(section(inch(20), thick, thin, thin), section(inch(20), thin)),
      )
    assertEquals(2, score.planedAgain)
    assertEquals(2, score.planerSettings)
    assertEquals(2, score.crosscuts)
  }

  @Test
  fun aSurfacedPieceIsNotPlanedToItsOwnThickness() {
    val asItIs = inch(1, 3, 4) to inch(1)
    val thinner = inch(1) to inch(1)
    fun settings(vararg cuts: Pair<Length, Length>) =
      rules.score(PlanExamples.wal20.size, listOf(section(inch(20), *cuts))).planerSettings
    assertEquals(0, settings(asItIs))
    assertEquals(1, settings(asItIs, thinner))
    assertEquals(
      1,
      rules.score(PlanExamples.wal14.size, listOf(section(inch(20), asItIs))).planerSettings,
    )
  }

  /** The shop keeps nothing under 12", and a sliver isn't wood saved though the check keeps it. */
  @Test
  fun keepsWhatTheCheckKeeps() {
    fun surfaced(t: Length, w: Length, l: Length) = PlanExamples.surfaced(t, w, l)
    assertTrue(rules.keeps(surfaced(inch(0, 1, 2), inch(1), inch(12))))
    assertFalse(rules.keeps(surfaced(inch(0, 1, 2), inch(1), inch(11, 15, 16))))
    val sliver = surfaced(inch(1, 9, 16), inch(0, 3, 4) - Length(1), inch(23))
    assertEquals(Verdict.WORTH_KEEPING, checkPiece(sliver, null, ShopProfile()).verdict)
    assertFalse(rules.keeps(sliver))
    // Its width is what counts, not its thickness.
    assertTrue(rules.keeps(surfaced(inch(1, 9, 16), inch(0, 3, 4), inch(23))))
    assertTrue(rules.keeps(surfaced(inch(0, 9, 16), inch(1, 7, 8), inch(23))))
    assertTrue(rules.keeps(PlanExamples.rough(Nominal.FOUR_QUARTER, inch(3), inch(20))))
  }

  @Test
  fun scoresOfTwoPiecesAddUpButForTheLargestLeftover() {
    val a = LayoutScore(1, Volume(0, 5), 1, inch(20), inch(4), 2, 3, 1, Volume(0, 9))
    val b = LayoutScore(2, Volume(0, 6), 1, inch(30), inch(5), 1, 1, 2, Volume(0, 7))
    assertEquals(
      LayoutScore(3, Volume(0, 11), 2, inch(50), inch(9), 3, 4, 3, Volume(0, 9)),
      a + b,
    )
  }
}
