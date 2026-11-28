package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.recipe.RecipeEngine
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.measureTime

class PixelGridSpeedTest {
  @Test
  fun largestGridUnderGuardAndFast() {
    // 96 × 144 cells of 1/4" on the largest board, painted at random with all 8 woods, so nearly
    // every row is its own panel: the most parts a bounded pixel grid makes.
    val random = Random(SEED)
    val palette =
      listOf(
        "black-walnut",
        "hard-maple",
        "american-cherry",
        "white-oak",
        "purpleheart",
        "african-padauk",
        "sapele",
        "white-ash",
      )
    val pattern =
      PatternSpec.PixelGrid(96, 144, palette, List(96 * 144) { random.nextInt(palette.size) })
    val design =
      Examples.design(
        GrainMode.END_GRAIN,
        Dimensions(Examples.inch(36), Examples.inch(24), Examples.inch(1)),
        pattern,
      )
    val run = run(build(design.grainMode, design.finished, pattern))
    val total = run.assemblies.values.sumOf { it.parts.size }
    assertTrue(total < RecipeEngine.MAX_PARTS, "$total parts")
    fun compile() = DesignCompiler.compile(design, Woods(emptyList()), ShopProfile(), Examples.fmt)
    assertIs<CompileResult.Ok>(compile()) // warm-up, so the JIT is not what is timed
    val took = measureTime { assertIs<CompileResult.Ok>(compile()) }
    assertTrue(took.inWholeMilliseconds < LIMIT_MILLIS, "took $took")
  }

  private companion object {
    const val SEED = 15
    const val LIMIT_MILLIS = 2_000
  }
}
