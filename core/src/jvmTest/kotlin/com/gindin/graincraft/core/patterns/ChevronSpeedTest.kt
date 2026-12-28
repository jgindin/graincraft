package com.gindin.graincraft.core.patterns

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.recipe.RecipeEngine
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.measureTime

class ChevronSpeedTest {
  @Test
  fun largestChevronsUnderGuardAndFast() {
    // 1/8" stripes in 1/2" columns across the largest board: at 60° panel 1 is over 62" of 500
    // strips, split into six sub-panels, the most a bounded chevron makes.
    val strips =
      listOf(
        Strip("black-walnut", Examples.inch(0, 1, 8)),
        Strip("hard-maple", Examples.inch(0, 1, 8)),
      )
    for (angle in ANGLES) {
      val design =
        Examples.design(
          GrainMode.END_GRAIN,
          Dimensions(Examples.inch(36), Examples.inch(24), Examples.inch(1, 1, 2)),
          PatternSpec.Chevron(strips, Examples.inch(0, 1, 2), angle),
        )
      val run = run(build(design.grainMode, design.finished, design.pattern))
      val total = run.assemblies.values.sumOf { it.parts.size }
      assertTrue(total < RecipeEngine.MAX_PARTS, "$angle°: $total parts")
      fun compile() =
        DesignCompiler.compile(design, Woods(emptyList()), ShopProfile(), Examples.fmt)
      assertIs<CompileResult.Ok>(compile()) // warm-up, so the JIT is not what is timed
      val took = measureTime { assertIs<CompileResult.Ok>(compile()) }
      assertTrue(took.inWholeMilliseconds < LIMIT_MILLIS, "$angle°: took $took")
    }
  }

  private companion object {
    const val LIMIT_MILLIS = 2_000
    val ANGLES = listOf(30, 45, 59, 60)
  }
}
