package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.recipe.BevelRip
import com.jaygindin.graincraft.core.recipe.MilledPart
import com.jaygindin.graincraft.core.recipe.Recipe
import com.jaygindin.graincraft.core.recipe.RipLine
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShopLimitsTest {
  private fun part(height: Length, bevel: BevelRip? = null, stockWidth: Length = inch(2)) =
    MilledPart("walnut", 1, stockWidth, height, inch(12), emptyList(), listOf("1"), bevel = bevel)

  private fun recipe(vararg steps: Step) = Recipe(steps.toList(), "board", View.END_GRAIN_FACE)

  private fun crosscut(depth: Length) =
    Step.Crosscut("1", 2, inch(1), inch(0, 1, 8), listOf("1/0", "1/1"), depth)

  private fun rip(depth: Length) =
    Step.RipAssembly(
      "1",
      listOf(RipLine(Vec2(0.0, 0.0), Vec2(1.0, 0.0))),
      inch(0, 1, 8),
      listOf("a", "b"),
      depth,
    )

  @Test
  fun recipeWithinTheLimitsPasses() {
    val r = recipe(Step.Mill(listOf(part(inch(1)))), crosscut(inch(3)), rip(inch(3)))
    assertNull(shopLimitError(r, ShopProfile()))
  }

  @Test
  fun crosscutOverTheDepthFails() {
    assertEquals(
      CompileError.CutTooDeep("crosscutting panel 1 into slices", inch(3, 1, 2), inch(3)),
      shopLimitError(recipe(crosscut(inch(3, 1, 2))), ShopProfile()),
    )
  }

  @Test
  fun ripOverTheDepthFails() {
    assertEquals(
      CompileError.CutTooDeep("ripping panel 1 into pieces", inch(4), inch(3)),
      shopLimitError(recipe(rip(inch(4))), ShopProfile()),
    )
  }

  @Test
  fun bevelSteeperThanTheBladeTiltsFails() {
    val bevel = BevelRip(50.0, inch(1), stockOnEdge = false)
    assertEquals(
      CompileError.BladeTiltTooSteep("bevel-ripping the walnut blanks", 50.0, 45.0),
      shopLimitError(recipe(Step.Mill(listOf(part(inch(1), bevel)))), ShopProfile()),
    )
  }

  @Test
  fun tiltShrinksTheDepthOfCut() {
    val bevel = BevelRip(45.0, inch(1), stockOnEdge = false)
    // At 45 degrees the blade cuts 3" x cos 45 = 2.1213" deep (76,200,000 nm x 0.7071068).
    val reach = Length(53_881_537)
    assertEquals(
      CompileError.CutTooDeep("bevel-ripping the walnut blanks", inch(2, 1, 2), reach),
      shopLimitError(recipe(Step.Mill(listOf(part(inch(2, 1, 2), bevel)))), ShopProfile()),
    )
    assertNull(shopLimitError(recipe(Step.Mill(listOf(part(inch(2), bevel)))), ShopProfile()))
  }

  @Test
  fun bevelOnEdgeCutsThroughTheWidth() {
    val bevel = BevelRip(0.0, inch(1), stockOnEdge = true)
    assertEquals(
      CompileError.CutTooDeep("bevel-ripping the walnut blanks", inch(4), inch(3)),
      shopLimitError(
        recipe(Step.Mill(listOf(part(inch(1), bevel, stockWidth = inch(4))))),
        ShopProfile(),
      ),
    )
  }

  @Test
  fun aBevelThatRisesPartWayCutsOnlyThatDeep() {
    // A triangle bevel on edge rises only half the stock's 4" width, so 2" is within reach at 30°
    // (2.598"), where the whole width would not be.
    val bevel = BevelRip(30.0, inch(0, 1, 32), stockOnEdge = true, depth = inch(2))
    val part = part(inch(1), bevel, stockWidth = inch(4))
    assertNull(shopLimitError(recipe(Step.Mill(listOf(part))), ShopProfile()))
    val deep = part.copy(bevel = bevel.copy(depth = inch(2, 5, 8)))
    assertEquals(
      CompileError.CutTooDeep(
        "bevel-ripping the walnut blanks",
        inch(2, 5, 8),
        ShopProfile().depthAtTilt(30.0),
      ),
      shopLimitError(recipe(Step.Mill(listOf(deep))), ShopProfile()),
    )
  }
}
