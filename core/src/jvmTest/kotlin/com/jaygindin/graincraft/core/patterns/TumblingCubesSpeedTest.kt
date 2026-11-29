package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.measureTime

class TumblingCubesSpeedTest {
  @Test
  fun largestCubesCompileFast() {
    // 1/2" cubes across the largest board: 48 rows of a band of 117 pieces in three sub-panels.
    val design =
      Examples.design(
        GrainMode.END_GRAIN,
        Dimensions(Examples.inch(36), Examples.inch(24), Examples.inch(1, 1, 2)),
        PatternSpec.TumblingCubes(
          "hard-maple",
          "black-walnut",
          "american-cherry",
          Examples.inch(0, 1, 2),
        ),
      )
    fun compile() = DesignCompiler.compile(design, Woods(emptyList()), ShopProfile(), Examples.fmt)
    assertIs<CompileResult.Ok>(compile()) // warm-up, so the JIT is not what is timed
    val took = measureTime { assertIs<CompileResult.Ok>(compile()) }
    assertTrue(took.inWholeMilliseconds < LIMIT_MILLIS, "took $took")
  }

  private companion object {
    const val LIMIT_MILLIS = 2_000
  }
}
