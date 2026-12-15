package com.jaygindin.graincraft.core.guide

import com.jaygindin.graincraft.core.Examples
import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.packet.STAGE_PIXELS_PER_INCH
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.measureTime

class LabelPlacerSpeedTest {
  @Test
  fun largestPixelGridGlueDiagramPlacesQuickly() {
    // 96 × 144 cells of 1/4" on the largest board, painted at random, so the glue-up diagram has
    // about 13,000 shapes and 900 labels: the most a bounded design draws in one diagram.
    val random = Random(SEED)
    val palette = listOf("black-walnut", "hard-maple", "american-cherry", "white-oak")
    val pattern =
      PatternSpec.PixelGrid(96, 144, palette, List(96 * 144) { random.nextInt(palette.size) })
    val design =
      Examples.design(
        GrainMode.END_GRAIN,
        Dimensions(Examples.inch(36), Examples.inch(24), Examples.inch(1)),
        pattern,
      )
    val compiled =
      assertIs<CompileResult.Ok>(
        DesignCompiler.compile(design, Woods(emptyList()), ShopProfile(), Examples.fmt),
      )
    val glue =
      assertNotNull(
        compiled.compiled.stages.first { it.kind == StageKind.GLUE_PANELS }.diagram,
      )
    val measure = StageDiagramSvgBuilder.labelMeasure(STAGE_PIXELS_PER_INCH)
    assertTrue(glue.elements.size > MIN_ELEMENTS, "${glue.elements.size} elements")
    repeat(WARM_UPS) { place(glue, measure) } // so the JIT is not what is timed
    // The best of several runs, because one run on a busy CI machine can stall for a garbage
    // collection or a descheduling. Checking every shape costs over ten times the bucketed
    // search, so the limit keeps a few times the bucketed time for slower machines and still
    // fails a search that reads every shape.
    val took = List(RUNS) { measureTime { place(glue, measure) } }.min()
    assertTrue(took.inWholeMilliseconds < LIMIT_MILLIS, "best of $RUNS took $took")
  }

  private companion object {
    const val SEED = 15
    const val WARM_UPS = 3
    const val RUNS = 5
    const val MIN_ELEMENTS = 10_000
    const val LIMIT_MILLIS = 100
  }
}
