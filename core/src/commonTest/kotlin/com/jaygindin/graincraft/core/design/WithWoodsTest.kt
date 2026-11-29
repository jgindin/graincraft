package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.patterns.BuildOutcome
import com.jaygindin.graincraft.core.patterns.builderFor
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.LengthUnit
import com.jaygindin.graincraft.core.units.UnitFormatter
import kotlin.test.Test
import kotlin.test.assertEquals

class WithWoodsTest {
  private val half = Length.inches(1, 1, 2)
  private val stripe = Length.inches(0, 1, 2)

  @Test
  fun stripesReplaceEachDistinctWoodEverywhereItAppears() {
    val pattern =
      PatternSpec.Stripes(
        listOf(
          Strip("black-walnut", half),
          Strip("hard-maple", half),
          Strip("black-walnut", half),
          Strip("american-cherry", half),
        ),
      )
    val out = pattern.withWoods(listOf("padauk", "ash", "purpleheart")) as PatternSpec.Stripes
    assertEquals(listOf("padauk", "ash", "padauk", "purpleheart"), out.strips.map { it.speciesId })
    assertEquals(pattern.strips.map { it.width }, out.strips.map { it.width })
    assertEquals(listOf("padauk", "ash", "purpleheart"), out.woodIds())
  }

  @Test
  fun checkerboardTakesWoodAThenB() {
    val out =
      PatternSpec.Checkerboard("black-walnut", "hard-maple", half)
        .withWoods(listOf("padauk", "ash"))
    assertEquals(PatternSpec.Checkerboard("padauk", "ash", half), out)
  }

  @Test
  fun brickTakesBrickThenMortar() {
    val brick =
      PatternSpec.Brick("american-cherry", "hard-maple", half, half, Length.inches(0, 1, 4))
    assertEquals(
      brick.copy(brickSpecies = "padauk", mortarSpecies = "ash"),
      brick.withWoods(listOf("padauk", "ash")),
    )
  }

  @Test
  fun aShorterListKeepsTheRemainingRolesAsTheyWere() {
    val pattern = PatternSpec.Checkerboard("black-walnut", "hard-maple", half)
    assertEquals(
      PatternSpec.Checkerboard("padauk", "hard-maple", half),
      pattern.withWoods(listOf("padauk")),
    )
  }

  @Test
  fun roleWoodsKeepsRepeatsAndMatchesTheBuildersRoleCount() {
    val fmt = UnitFormatter(LengthUnit.INCH, FractionPrecision.SIXTEENTH)
    val patterns =
      listOf(
        PatternSpec.Checkerboard("hard-maple", "hard-maple", half) to GrainMode.END_GRAIN,
        PatternSpec.Brick(
          "hard-maple",
          "hard-maple",
          Length.inches(3),
          half,
          Length.inches(0, 1, 4),
        ) to GrainMode.END_GRAIN,
        PatternSpec.Stripes(
          listOf(Strip("hard-maple", half), Strip("black-walnut", half), Strip("hard-maple", half)),
        ) to GrainMode.EDGE_GRAIN,
        PatternSpec.Basketweave(listOf("hard-maple", "black-walnut", "hard-maple"), half) to
          GrainMode.END_GRAIN,
        PatternSpec.PixelGrid(
          8,
          8,
          listOf("hard-maple", "black-walnut", "hard-maple"),
          List(64) { it % 2 },
        ) to GrainMode.END_GRAIN,
        PatternSpec.Chaotic(
          listOf("hard-maple", "black-walnut", "hard-maple"),
          Length.inches(0, 1, 2),
          half,
          Length.inches(1),
          half,
          seed = 3,
        ) to GrainMode.END_GRAIN,
      )
    patterns.forEach { (p, mode) ->
      val size = Dimensions(Length.inches(16), Length.inches(12), half)
      val built = builderFor(p).build(mode, size, ShopProfile(), fmt)
      assertEquals(
        (built as BuildOutcome.Ok).result.roles.size,
        p.roleWoods().size,
        p.toString(),
      )
    }
    assertEquals(listOf("hard-maple", "hard-maple"), patterns[0].first.roleWoods())
    assertEquals(listOf("hard-maple", "black-walnut"), patterns[2].first.roleWoods())
    assertEquals(listOf("hard-maple", "black-walnut"), patterns[3].first.roleWoods())
    // One role per palette entry, repeats and unused entries kept.
    assertEquals(
      listOf("hard-maple", "black-walnut", "hard-maple"),
      patterns[4].first.roleWoods(),
    )
    // One role per species entry, repeats kept.
    assertEquals(
      listOf("hard-maple", "black-walnut", "hard-maple"),
      patterns[5].first.roleWoods(),
    )
  }

  @Test
  fun chaoticReplacesSpeciesEntriesInOrder() {
    val chaotic =
      PatternSpec.Chaotic(
        listOf("hard-maple", "black-walnut", "hard-maple"),
        Length.inches(0, 1, 2),
        half,
        Length.inches(1),
        half,
        seed = 3,
      )
    assertEquals(
      chaotic.copy(species = listOf("padauk", "ash", "hard-maple")),
      chaotic.withWoods(listOf("padauk", "ash")),
    )
    assertEquals(
      chaotic.copy(species = listOf("padauk", "ash", "wenge")),
      chaotic.withWoods(listOf("padauk", "ash", "wenge", "extra")),
    )
  }

  @Test
  fun chevronRoleWoodsAreItsDistinctWoodsAsTheBuilderDeclares() {
    val chevron =
      PatternSpec.Chevron(
        listOf(
          Strip("hard-maple", stripe),
          Strip("black-walnut", stripe),
          Strip("hard-maple", stripe),
        ),
        half,
      )
    val size = Dimensions(Length.inches(16), Length.inches(12), half)
    val built = builderFor(chevron).build(GrainMode.END_GRAIN, size, ShopProfile(), Examples.fmt)
    assertEquals((built as BuildOutcome.Ok).result.roles.size, chevron.roleWoods().size)
    // As for stripes, one role per distinct wood.
    assertEquals(listOf("hard-maple", "black-walnut"), chevron.roleWoods())
  }

  @Test
  fun chevronReplacesEachDistinctWoodInEveryStrip() {
    val chevron =
      PatternSpec.Chevron(
        listOf(Strip("hard-maple", half), Strip("black-walnut", half), Strip("hard-maple", half)),
        Length.inches(1, 1, 2),
        angleDegrees = 33,
      )
    assertEquals(
      chevron.copy(
        strips = listOf(Strip("padauk", half), Strip("ash", half), Strip("padauk", half)),
      ),
      chevron.withWoods(listOf("padauk", "ash")),
    )
  }

  @Test
  fun pixelGridReplacesPaletteEntriesInOrder() {
    val grid =
      PatternSpec.PixelGrid(2, 1, listOf("hard-maple", "black-walnut", "hard-maple"), listOf(0, 1))
    assertEquals(
      grid.copy(palette = listOf("padauk", "ash", "hard-maple")),
      grid.withWoods(listOf("padauk", "ash")),
    )
    assertEquals(
      grid.copy(palette = listOf("padauk", "ash", "wenge")),
      grid.withWoods(listOf("padauk", "ash", "wenge", "extra")),
    )
  }

  @Test
  fun basketweaveReplacesEachDistinctWoodInEveryStrip() {
    val pattern =
      PatternSpec.Basketweave(listOf("black-walnut", "hard-maple", "black-walnut"), half)
    assertEquals(
      pattern.copy(cellStrips = listOf("padauk", "ash", "padauk")),
      pattern.withWoods(listOf("padauk", "ash")),
    )
    assertEquals(
      pattern.copy(cellStrips = listOf("padauk", "hard-maple", "padauk")),
      pattern.withWoods(listOf("padauk")),
    )
  }

  @Test
  fun withWoodsAcceptsARepeatedWoodAcrossStripesRoles() {
    val p =
      PatternSpec.Stripes(
        listOf(
          Strip("hard-maple", half),
          Strip("black-walnut", half),
          Strip("american-cherry", half),
        ),
      )
    val out = p.withWoods(listOf("padauk", "ash", "padauk")) as PatternSpec.Stripes
    assertEquals(listOf("padauk", "ash", "padauk"), out.strips.map { it.speciesId })
  }

  @Test
  fun cubesHaveOneRoleEachForTopLeftAndRight() {
    val cubes = PatternSpec.TumblingCubes("hard-maple", "black-walnut", "hard-maple", half)
    val size = Dimensions(Length.inches(16), Length.inches(12), half)
    val built = builderFor(cubes).build(GrainMode.END_GRAIN, size, ShopProfile(), Examples.fmt)
    assertEquals((built as BuildOutcome.Ok).result.roles.size, cubes.roleWoods().size)
    assertEquals(listOf("hard-maple", "black-walnut", "hard-maple"), cubes.roleWoods())
    assertEquals(
      PatternSpec.TumblingCubes("padauk", "ash", "hard-maple", half),
      cubes.withWoods(listOf("padauk", "ash")),
    )
    assertEquals(
      PatternSpec.TumblingCubes("padauk", "ash", "wenge", half),
      cubes.withWoods(listOf("padauk", "ash", "wenge", "extra")),
    )
  }
}
