package com.jaygindin.graincraft.core.design

import com.jaygindin.graincraft.core.compile.CompileResult
import com.jaygindin.graincraft.core.compile.DesignCompiler
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.LengthUnit
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class PatternConversionsTest {
  private val walnut = "black-walnut"
  private val maple = "hard-maple"
  private val cherry = "american-cherry"
  private val half = Length.inches(1, 1, 2)
  private val formatter = UnitFormatter(LengthUnit.INCH, FractionPrecision.SIXTEENTH)

  /** A bookmatch is face grain, 11" wide and 3/4" thick so its halves resaw from 8/4 stock. */
  private fun board(kind: PatternKind, pattern: PatternSpec) =
    BoardDesign(
      id = "d",
      name = "Test",
      revision = 1,
      updatedAtMillis = 0,
      grainMode =
        when (kind) {
          PatternKind.STRIPES -> GrainMode.EDGE_GRAIN
          PatternKind.BOOKMATCH -> GrainMode.FACE_GRAIN
          else -> GrainMode.END_GRAIN
        },
      finished =
        if (kind == PatternKind.BOOKMATCH) {
          Dimensions(Length.inches(16), Length.inches(11), Length.inches(0, 3, 4))
        } else Dimensions(Length.inches(16), Length.inches(12), half),
      pattern = pattern,
      edges = EdgeTreatments(),
    )

  private fun sources() =
    listOf(
      PatternSpec.Stripes(
        listOf(Strip(walnut, half), Strip(maple, half), Strip(cherry, half)),
        rowHeight = Length.inches(1, 3, 4),
      ),
      PatternSpec.Checkerboard(walnut, maple, Length.inches(2)),
      PatternSpec.Brick(
        cherry,
        maple,
        Length.inches(3),
        Length.inches(1, 1, 4),
        Length.inches(0, 1, 4),
      ),
      PatternSpec.Basketweave(listOf(walnut, maple, cherry, maple), Length.inches(1, 3, 4)),
      PatternSpec.PixelGrid(4, 3, listOf(cherry, walnut, cherry), List(12) { it % 3 }),
      PatternSpec.Chaotic(
        listOf(maple, cherry, maple, walnut),
        Length.inches(0, 3, 8),
        Length.inches(1),
        Length.inches(0, 3, 4),
        Length.inches(1, 1, 4),
        seed = -7,
      ),
      PatternSpec.Chevron(
        listOf(Strip(cherry, Length.inches(0, 3, 4)), Strip(walnut, Length.inches(0, 1, 4))),
        Length.inches(2),
        angleDegrees = 37,
      ),
      PatternSpec.TumblingCubes(cherry, maple, walnut, Length.inches(1, 1, 4)),
      PatternSpec.Bookmatch(cherry, Strip(walnut, Length.inches(0, 3, 8))),
      PatternSpec.Bookmatch(maple),
    )

  @Test
  fun everyKindConvertsToEveryKind() {
    for (from in sources()) {
      for (to in PatternKind.entries) {
        val result = convertPattern(from, to)
        assertEquals(to, result.kind, "$from to $to")
        assertTrue(result.woodIds().all { it in from.woodIds() }, "$from to $to: $result")
        val compiled =
          DesignCompiler.compile(board(to, result), Woods(emptyList()), ShopProfile(), formatter)
        assertIs<CompileResult.Ok>(compiled, "$from to $to: $compiled")
      }
    }
  }

  @Test
  fun checkerToStripesKeepsBothWoods() {
    val stripes =
      assertIs<PatternSpec.Stripes>(
        convertPattern(
          PatternSpec.Checkerboard(walnut, maple, Length.inches(2)),
          PatternKind.STRIPES,
        ),
      )
    assertEquals(setOf(walnut, maple), stripes.strips.map { it.speciesId }.toSet())
    assertEquals(Length.inches(2), stripes.rowHeight)
  }

  @Test
  fun sizesThatMeanTheSameThingCarryOver() {
    val stripes = PatternSpec.Stripes(listOf(Strip(walnut, half)), Length.inches(1, 3, 4))
    val checker =
      assertIs<PatternSpec.Checkerboard>(convertPattern(stripes, PatternKind.CHECKERBOARD))
    assertEquals(Length.inches(1, 3, 4), checker.targetCell)
    val brick = assertIs<PatternSpec.Brick>(convertPattern(checker, PatternKind.BRICK))
    assertEquals(Length.inches(1, 3, 4), brick.targetBrickHeight)
    val back = assertIs<PatternSpec.Checkerboard>(convertPattern(brick, PatternKind.CHECKERBOARD))
    assertEquals(Length.inches(1, 3, 4), back.targetCell)
  }

  @Test
  fun rolesRepeatWhenTheSourceHasFewerWoods() {
    val brick =
      assertIs<PatternSpec.Brick>(
        convertPattern(PatternSpec.Stripes(listOf(Strip(walnut, half))), PatternKind.BRICK),
      )
    assertEquals(walnut, brick.brickSpecies)
    assertEquals(walnut, brick.mortarSpecies)
  }

  @Test
  fun convertingToTheSameKindChangesNothing() {
    for (from in sources()) assertEquals(from, convertPattern(from, from.kind))
  }

  @Test
  fun woodIdsListEachWoodOnceInRoleOrder() {
    val stripes =
      PatternSpec.Stripes(listOf(Strip(maple, half), Strip(walnut, half), Strip(maple, half)))
    assertEquals(listOf(maple, walnut), stripes.woodIds())
    assertEquals(listOf(cherry, maple), sources()[2].woodIds())
    assertEquals(listOf(walnut, maple, cherry), sources()[3].woodIds())
    assertEquals(listOf(cherry, walnut), sources()[4].woodIds())
    assertEquals(listOf(maple, cherry, walnut), sources()[5].woodIds())
    assertEquals(listOf(cherry, walnut), sources()[6].woodIds())
    assertEquals(listOf(cherry, maple, walnut), sources()[7].woodIds())
    assertEquals(
      listOf(maple, walnut),
      PatternSpec.TumblingCubes(maple, walnut, maple, half).woodIds(),
    )
  }

  @Test
  fun defaultChaoticIsAFixedSeedOfUpToFourDistinctWoods() {
    assertEquals(
      PatternSpec.Chaotic(
        listOf(walnut, maple, cherry),
        minWidth = Length.inches(0, 1, 2),
        maxWidth = half,
        maxShift = Length.inches(1),
        rowHeight = half,
        seed = 168,
      ),
      defaultPattern(PatternKind.CHAOTIC, listOf(walnut, maple, walnut, cherry)),
    )
    val two = assertIs<PatternSpec.Chaotic>(defaultPattern(PatternKind.CHAOTIC, listOf(walnut)))
    assertEquals(listOf(walnut, walnut), two.species)
    val many = listOf(walnut, maple, cherry, "padauk", "ash")
    val four = assertIs<PatternSpec.Chaotic>(defaultPattern(PatternKind.CHAOTIC, many))
    assertEquals(many.take(4), four.species)
  }

  @Test
  fun chaoticKeepsTheRowHeightBothWays() {
    val stripes = sources()[0] as PatternSpec.Stripes
    val chaotic = assertIs<PatternSpec.Chaotic>(convertPattern(stripes, PatternKind.CHAOTIC))
    assertEquals(Length.inches(1, 3, 4), chaotic.rowHeight)
    assertEquals(listOf(walnut, maple, cherry), chaotic.species)
    val back =
      assertIs<PatternSpec.Checkerboard>(convertPattern(sources()[5], PatternKind.CHECKERBOARD))
    assertEquals(PatternSpec.Checkerboard(maple, cherry, Length.inches(1, 1, 4)), back)
  }

  @Test
  fun defaultChevronIsHalfInchStripesOfTheFirstTwoWoodsAtFortyFive() {
    val stripe = Length.inches(0, 1, 2)
    assertEquals(
      PatternSpec.Chevron(listOf(Strip(walnut, stripe), Strip(maple, stripe)), half, 45),
      defaultPattern(PatternKind.CHEVRON, listOf(walnut, maple, cherry)),
    )
  }

  @Test
  fun stripesCarryTheirStripsToAChevronWhenItCanBuildThem() {
    val narrow =
      PatternSpec.Stripes(
        listOf(
          Strip(walnut, Length.inches(0, 1, 2)),
          Strip(maple, Length.inches(0, 1, 4)),
          Strip(cherry, Length.inches(0, 1, 2)),
        ),
      )
    val carried = assertIs<PatternSpec.Chevron>(convertPattern(narrow, PatternKind.CHEVRON))
    assertEquals(narrow.strips, carried.strips)
    assertEquals(half, carried.targetColumn)
    assertEquals(45, carried.angleDegrees)
    // Three 1-1/2" strips make a 4-1/2" period, too deep a row for the saw, so the chevron takes
    // only their woods.
    val wide = assertIs<PatternSpec.Chevron>(convertPattern(sources()[0], PatternKind.CHEVRON))
    assertEquals(listOf(walnut, maple), wide.strips.map { it.speciesId })
    assertEquals(
      listOf(Length.inches(0, 1, 2), Length.inches(0, 1, 2)),
      wide.strips.map { it.width },
    )
    // A single strip is not a period.
    val single = PatternSpec.Stripes(listOf(Strip(walnut, Length.inches(0, 1, 2))))
    val one = assertIs<PatternSpec.Chevron>(convertPattern(single, PatternKind.CHEVRON))
    assertEquals(listOf(walnut, walnut), one.strips.map { it.speciesId })
    // The other patterns take no size from a chevron.
    assertEquals(
      PatternSpec.Checkerboard(cherry, walnut, half),
      convertPattern(sources()[6], PatternKind.CHECKERBOARD),
    )
  }

  @Test
  fun pixelGridConvertsFromItsPaletteAndToTheDefaultGrid() {
    val grid = sources()[4] as PatternSpec.PixelGrid
    assertEquals(
      PatternSpec.Checkerboard(cherry, walnut, half),
      convertPattern(grid, PatternKind.CHECKERBOARD),
    )
    val painted =
      assertIs<PatternSpec.PixelGrid>(convertPattern(sources()[1], PatternKind.PIXEL_GRID))
    assertEquals(defaultPattern(PatternKind.PIXEL_GRID, listOf(walnut, maple)), painted)
  }

  @Test
  fun defaultPixelGridIsAWalnutDiamondOnMapleForA16By12Board() {
    val grid =
      assertIs<PatternSpec.PixelGrid>(
        defaultPattern(PatternKind.PIXEL_GRID, listOf(maple, walnut, cherry)),
      )
    assertEquals(12, grid.columns)
    assertEquals(16, grid.rows)
    assertEquals(listOf(maple, walnut), grid.palette)
    val rows = grid.cells.chunked(12)
    assertEquals(List(12) { 0 }, rows[0])
    assertEquals(List(12) { 0 }, rows[1])
    assertEquals(List(12) { if (it == 5 || it == 6) 1 else 0 }, rows[2])
    assertEquals(List(12) { 1 }, rows[7])
    assertEquals(rows, rows.reversed())
    assertTrue(rows.all { it == it.reversed() })
  }

  @Test
  fun basketweaveCellCarriesOverWithinItsBounds() {
    val checker = PatternSpec.Checkerboard(walnut, maple, Length.inches(2))
    assertEquals(
      PatternSpec.Basketweave(listOf(walnut, maple, walnut), Length.inches(2)),
      convertPattern(checker, PatternKind.BASKETWEAVE),
    )
    val small = checker.copy(targetCell = Length.inches(0, 1, 2))
    val big = checker.copy(targetCell = Length.inches(4))
    assertEquals(
      Length.inches(0, 3, 4),
      assertIs<PatternSpec.Basketweave>(convertPattern(small, PatternKind.BASKETWEAVE)).targetCell,
    )
    assertEquals(
      Length.inches(3),
      assertIs<PatternSpec.Basketweave>(convertPattern(big, PatternKind.BASKETWEAVE)).targetCell,
    )
    val weave = PatternSpec.Basketweave(listOf(cherry, maple), Length.inches(1, 1, 4))
    assertEquals(
      PatternSpec.Checkerboard(cherry, maple, Length.inches(1, 1, 4)),
      convertPattern(weave, PatternKind.CHECKERBOARD),
    )
  }

  @Test
  fun defaultsUseTheGivenWoodsInRoleOrder() {
    val stripes =
      assertIs<PatternSpec.Stripes>(defaultPattern(PatternKind.STRIPES, listOf(walnut, maple)))
    assertEquals(
      List(7) { if (it % 2 == 0) walnut else maple },
      stripes.strips.map { it.speciesId },
    )
    assertTrue(stripes.strips.all { it.width == half })
    assertEquals(
      PatternSpec.Checkerboard(walnut, maple, half),
      defaultPattern(PatternKind.CHECKERBOARD, listOf(walnut, maple)),
    )
    assertEquals(
      PatternSpec.Brick(cherry, maple, Length.inches(3), half, Length.inches(0, 1, 4)),
      defaultPattern(PatternKind.BRICK, listOf(cherry, maple)),
    )
    assertEquals(
      PatternSpec.Basketweave(listOf(walnut, maple, walnut), half),
      defaultPattern(PatternKind.BASKETWEAVE, listOf(walnut, maple)),
    )
  }

  @Test
  fun defaultCubesTakeTheWoodsLightToDark() {
    val inch = Length.inches(1)
    assertEquals(
      PatternSpec.TumblingCubes(maple, cherry, walnut, inch),
      defaultPattern(PatternKind.TUMBLING_CUBES, listOf(walnut, maple, cherry)),
    )
    // Two woods: the lighter on top, the darker on both sides.
    assertEquals(
      PatternSpec.TumblingCubes(maple, walnut, walnut, inch),
      defaultPattern(PatternKind.TUMBLING_CUBES, listOf(walnut, maple)),
    )
    assertEquals(
      PatternSpec.TumblingCubes(walnut, walnut, walnut, inch),
      defaultPattern(PatternKind.TUMBLING_CUBES, listOf(walnut)),
    )
    // A wood not in the catalog counts as a middle tone.
    assertEquals(
      PatternSpec.TumblingCubes(maple, "custom-1", walnut, inch),
      defaultPattern(PatternKind.TUMBLING_CUBES, listOf(walnut, "custom-1", maple)),
    )
  }

  @Test
  fun aCubesBandIsARowOneAndAHalfEdgesTall() {
    // Stripes' 1-3/4" rows make cubes with a 1.167" edge, and a 1-1/4" edge makes 1-7/8" rows.
    val cubes =
      assertIs<PatternSpec.TumblingCubes>(convertPattern(sources()[0], PatternKind.TUMBLING_CUBES))
    assertEquals(Length.inches(1, 3, 4) * 2 / 3, cubes.targetEdge)
    assertEquals(listOf(maple, cherry, walnut), listOf(cubes.top, cubes.left, cubes.right))
    val stripes = assertIs<PatternSpec.Stripes>(convertPattern(sources()[7], PatternKind.STRIPES))
    assertEquals(Length.inches(1, 7, 8), stripes.rowHeight)
    // The edge is kept within its bounds.
    val big = PatternSpec.Checkerboard(walnut, maple, Length.inches(4))
    assertEquals(
      Length.inches(2),
      assertIs<PatternSpec.TumblingCubes>(convertPattern(big, PatternKind.TUMBLING_CUBES))
        .targetEdge,
    )
    val small = PatternSpec.Checkerboard(walnut, maple, Length.inches(0, 1, 2))
    assertEquals(
      Length.inches(0, 1, 2),
      assertIs<PatternSpec.TumblingCubes>(convertPattern(small, PatternKind.TUMBLING_CUBES))
        .targetEdge,
    )
  }

  @Test
  fun stripesToBookmatchKeepTheFirstWoodAndANarrowAccentAsTheSeam() {
    val accent =
      PatternSpec.Stripes(
        listOf(
          Strip(walnut, Length.inches(3)),
          Strip(maple, Length.inches(0, 1, 4)),
          Strip(walnut, Length.inches(3)),
        ),
      )
    assertEquals(
      PatternSpec.Bookmatch(walnut, Strip(maple, Length.inches(0, 1, 4))),
      convertPattern(accent, PatternKind.BOOKMATCH),
    )
    // No narrow accent: one wood and no seam.
    val wide =
      PatternSpec.Stripes(listOf(Strip(cherry, Length.inches(2)), Strip(maple, Length.inches(2))))
    assertEquals(PatternSpec.Bookmatch(cherry), convertPattern(wide, PatternKind.BOOKMATCH))
    // An accent narrower than a seam can be is widened to the narrowest seam.
    val hairline =
      PatternSpec.Stripes(
        listOf(Strip(walnut, Length.inches(3)), Strip(maple, Length.inches(0, 1, 16))),
      )
    assertEquals(
      PatternSpec.Bookmatch(walnut, Strip(maple, Length.inches(0, 1, 8))),
      convertPattern(hairline, PatternKind.BOOKMATCH),
    )
    // Back to stripes, the wood and the seam's wood alternate.
    val back =
      convertPattern(PatternSpec.Bookmatch(walnut, Strip(maple, half)), PatternKind.STRIPES)
    assertEquals(listOf(walnut, maple), back.woodIds())
  }

  @Test
  fun bookmatchWoodsAreTheWoodThenTheSeam() {
    val book = PatternSpec.Bookmatch(walnut, Strip(walnut, Length.inches(0, 1, 4)))
    assertEquals(listOf(walnut), book.woodIds())
    assertEquals(listOf(walnut, walnut), book.roleWoods())
    assertEquals(
      PatternSpec.Bookmatch(cherry, Strip(maple, Length.inches(0, 1, 4))),
      book.withWoods(listOf(cherry, maple)),
    )
    assertEquals(
      PatternSpec.Bookmatch(cherry),
      PatternSpec.Bookmatch(walnut).withWoods(listOf(cherry, maple)),
    )
    assertEquals(listOf(walnut), PatternSpec.Bookmatch(walnut).roleWoods())
  }
}
