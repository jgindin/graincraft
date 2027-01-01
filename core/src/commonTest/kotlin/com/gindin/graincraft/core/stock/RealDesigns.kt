package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.FlatteningMethod
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternKind
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.PixelPicture
import com.gindin.graincraft.core.design.Strip
import com.gindin.graincraft.core.design.StripePresets
import com.gindin.graincraft.core.design.convertPattern
import com.gindin.graincraft.core.design.fitMotif
import com.gindin.graincraft.core.design.initialsMotif
import com.gindin.graincraft.core.design.modes
import com.gindin.graincraft.core.design.startingPattern
import com.gindin.graincraft.core.design.suggestedSizes
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.sum
import com.gindin.graincraft.core.wood.Woods

/** A board an owner could make with the app, and the shop it is made in. */
class RealDesign(val name: String, val design: BoardDesign, val shop: ShopProfile = ShopProfile()) {
  fun compile(): CompileResult =
    DesignCompiler.compile(design, Woods(emptyList()), shop, Examples.fmt)
}

private const val WALNUT = "black-walnut"
private const val MAPLE = "hard-maple"
private const val CHERRY = "american-cherry"
private const val PURPLEHEART = "purpleheart"
private const val PADAUK = "african-padauk"

private val EDGE = GrainMode.EDGE_GRAIN
private val END = GrainMode.END_GRAIN
private val FACE = GrainMode.FACE_GRAIN

/**
 * The boards the layout search is tested with. They are made as the New design dialog and the
 * editor make them: from the suggested sizes and the patterns a new design starts with, or from
 * those with the changes an owner makes.
 */
object RealDesigns {
  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun size(l: Length, w: Length, t: Length) = Dimensions(l, w, t)

  private fun mm(l: Int, w: Int, t: Int) =
    Dimensions(
      Length.millimetres(l.toDouble()),
      Length.millimetres(w.toDouble()),
      Length.millimetres(t.toDouble()),
    )

  private val MEDIUM = size(inch(18), inch(12), inch(1, 1, 2))

  private fun nameOf(mode: GrainMode, kind: PatternKind) =
    "${mode.name.substringBefore('_')} $kind".lowercase().replace('_', ' ')

  /** Every pattern in every grain it allows, at every size the app suggests for that grain. */
  val suggested: List<RealDesign> =
    GrainMode.entries.flatMap { mode ->
      PatternKind.entries
        .filter { mode in it.modes }
        .flatMap { kind ->
          suggestedSizes(mode).map { size ->
            val inches = listOf(size.length, size.width).map { it.nanometres / Length.NM_PER_INCH }
            RealDesign(
              "${nameOf(mode, kind)} ${inches.joinToString("x")}",
              Examples.design(mode, size, startingPattern(kind)),
            )
          }
        }
    }

  /** A new design of a custom size, its pattern left as it starts. */
  private fun sized(what: String, mode: GrainMode, kind: PatternKind, size: Dimensions) =
    RealDesign(
      "${nameOf(mode, kind)}, $what",
      Examples.design(mode, size, startingPattern(kind)),
    )

  val customSizes: List<RealDesign> =
    listOf(
      sized("small", END, PatternKind.CHECKERBOARD, size(inch(8), inch(6), inch(1))),
      sized("small", EDGE, PatternKind.STRIPES, size(inch(9), inch(6), inch(0, 3, 4))),
      sized("small", FACE, PatternKind.BOOKMATCH, size(inch(10), inch(6), inch(0, 1, 2))),
      sized("large", EDGE, PatternKind.STRIPES, size(inch(36), inch(24), inch(1, 1, 2))),
      sized("large", END, PatternKind.BRICK, size(inch(30), inch(20), inch(2))),
      sized("large", END, PatternKind.CHEVRON, size(inch(28), inch(20), inch(2))),
      sized("narrow", EDGE, PatternKind.STRIPES, size(inch(36), inch(5), inch(1))),
      sized("narrow", END, PatternKind.TUMBLING_CUBES, size(inch(24), inch(6), inch(1, 1, 4))),
      sized("metric", END, PatternKind.CHECKERBOARD, mm(400, 300, 40)),
      sized("metric", EDGE, PatternKind.STRIPES, mm(450, 280, 30)),
      sized("metric", END, PatternKind.CHAOTIC, mm(350, 250, 35)),
      sized("metric", FACE, PatternKind.STRIPES, mm(420, 260, 19)),
    )

  /** Stripes on a board as wide as they are. */
  private fun stripes(name: String, mode: GrainMode, strips: List<Strip>, length: Int = 18) =
    Examples.design(
        mode,
        size(inch(length), strips.map { it.width }.sum(), inch(1, 1, 4)),
        PatternSpec.Stripes(strips),
      )
      .let { RealDesign(name, it) }

  private fun endGrain(name: String, pattern: PatternSpec, size: Dimensions = MEDIUM) =
    RealDesign("end $name", Examples.design(END, size, pattern))

  private fun checkerboard(cell: Length) = PatternSpec.Checkerboard(WALNUT, MAPLE, cell)

  /** Strips of these widths in sixteenths, the woods taking turns. */
  private fun widths(woods: List<String>, vararg sixteenths: Int) = sixteenths.mapIndexed { i, w ->
    Strip(woods[i % woods.size], inch(0, w, 16))
  }

  private val FOUR_WOODS = listOf(WALNUT, MAPLE, CHERRY, PURPLEHEART)

  /** What the editor's strip list and its presets, the pattern's fields and its pictures make. */
  val changed: List<RealDesign> =
    listOf(
      stripes(
        "edge fibonacci stripes",
        EDGE,
        StripePresets.fibonacci(WALNUT, MAPLE, inch(0, 5, 8)),
      ),
      stripes(
        "edge pinstripes",
        EDGE,
        StripePresets.pinstripe(List(5) { Strip(WALNUT, inch(2)) }, MAPLE, inch(0, 1, 4)),
      ),
      stripes(
        "edge mirrored stripes of four woods",
        EDGE,
        StripePresets.mirror(widths(FOUR_WOODS, 32, 16, 24, 8)),
      ),
      stripes(
        "edge cherry in a walnut border",
        EDGE,
        widths(listOf(WALNUT), 24) +
          Strip(MAPLE, inch(0, 1, 8)) +
          List(4) { Strip(CHERRY, inch(1, 3, 4)) } +
          Strip(MAPLE, inch(0, 1, 8)) +
          widths(listOf(WALNUT), 24),
      ),
      stripes("edge 15 thin stripes", EDGE, widths(listOf(CHERRY, MAPLE), *IntArray(15) { 12 })),
      stripes(
        "edge 12 widths of two woods",
        EDGE,
        widths(listOf(WALNUT, MAPLE), 9, 14, 21, 11, 30, 17, 13, 26, 19, 10, 24, 15),
      ),
      stripes(
        "edge 12 widths of walnut",
        EDGE,
        widths(listOf(WALNUT), 8, 10, 11, 13, 14, 16, 17, 19, 21, 22, 25, 28),
        length = 20,
      ),
      stripes(
        "edge 16 widths of walnut",
        EDGE,
        widths(listOf(WALNUT), 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 17, 18, 19, 21, 22, 23),
        length = 22,
      ),
      stripes(
        "end stripes of 10 widths",
        END,
        widths(FOUR_WOODS, 9, 20, 12, 7, 26, 15, 31, 10, 17, 23),
      ),
      endGrain("checkerboard of 1\" cells", checkerboard(inch(1))),
      endGrain(
        "checkerboard 2-1/2\" thick",
        checkerboard(inch(2)),
        MEDIUM.copy(thickness = inch(2, 1, 2)),
      ),
      endGrain(
        "brick of walnut and padauk",
        PatternSpec.Brick(WALNUT, PADAUK, inch(4), inch(2), inch(0, 1, 8)),
      ),
      endGrain(
        "basketweave of five strips",
        PatternSpec.Basketweave(listOf(WALNUT, MAPLE, CHERRY, MAPLE, WALNUT), inch(2)),
      ),
      endGrain(
        "pixel heart",
        fitMotif(PixelPicture.entries.first().motif, MEDIUM, listOf(MAPLE, PADAUK)),
      ),
      endGrain(
        "pixel initials",
        fitMotif(checkNotNull(initialsMotif("JG")), MEDIUM, listOf(CHERRY, WALNUT)),
      ),
      endGrain(
        "chaotic of four woods",
        (startingPattern(PatternKind.CHAOTIC) as PatternSpec.Chaotic).copy(
          species = FOUR_WOODS,
          seed = 7,
        ),
      ),
      endGrain(
        "chaotic of two woods, reshuffled",
        (startingPattern(PatternKind.CHAOTIC) as PatternSpec.Chaotic).copy(
          species = listOf(WALNUT, MAPLE),
          maxWidth = inch(2),
          seed = 2025,
        ),
      ),
      endGrain(
        "chevron of three woods at 30°",
        PatternSpec.Chevron(widths(listOf(WALNUT, MAPLE, CHERRY), 10, 4, 6), inch(2), 30),
      ),
      endGrain(
        "cubes of 1-1/2\" edges",
        PatternSpec.TumblingCubes(MAPLE, PADAUK, WALNUT, inch(1, 1, 2)),
      ),
      endGrain(
        "checkerboard made from stripes",
        convertPattern(
          PatternSpec.Stripes(widths(listOf(CHERRY, WALNUT), 24, 24)),
          PatternKind.CHECKERBOARD,
        ),
      ),
      RealDesign(
        "face bookmatch with a padauk seam",
        Examples.design(
          FACE,
          suggestedSizes(FACE).first(),
          PatternSpec.Bookmatch(CHERRY, Strip(PADAUK, inch(0, 1, 2))),
        ),
      ),
    )

  private fun RealDesign.inShop(what: String, shop: ShopProfile) =
    RealDesign("$name, $what", design, shop)

  private fun suggestedNamed(name: String) = suggested.single { it.name == name }

  /** The same boards in shops with other saws and tools. */
  val otherShops: List<RealDesign> =
    listOf(
      suggestedNamed("end checkerboard 18x12")
        .inShop("thin kerf", ShopProfile(kerf = inch(0, 3, 32))),
      suggestedNamed("end basketweave 16x10")
        .inShop(
          "drum sander",
          ShopProfile(
            drumSanderMaxWidth = inch(16),
            endGrainFlattening = FlatteningMethod.DRUM_SANDER,
          ),
        ),
      suggestedNamed("edge stripes 24x16").inShop("no planer", ShopProfile(planerMaxWidth = null)),
      changed
        .single { it.name == "edge 12 widths of two woods" }
        .inShop(
          "wide kerf and wavy edges",
          ShopProfile(kerf = inch(0, 5, 32), roughEdgeAllowance = inch(0, 1, 2)),
        ),
      customSizes
        .single { it.name == "edge stripes, metric" }
        .inShop(
          "metric",
          ShopProfile(
            kerf = Length.millimetres(3.0),
            endTrim = Length.millimetres(50.0),
            roughEdgeAllowance = Length.millimetres(6.0),
            shortestWorthKeeping = Length.millimetres(200.0),
          ),
        ),
    )

  val all: List<RealDesign> = suggested + customSizes + changed + otherShops

  /** Boards the dialog or the editor can ask for, and why there is no plan to make for them. */
  val notBuildable: Map<String, RealDesign> =
    mapOf(
      "a bookmatch's halves must fit under the 6\" resaw" to
        sized("large", FACE, PatternKind.BOOKMATCH, size(inch(20), inch(16), inch(0, 3, 4))),
      "its blank must come from 8/4 stock" to
        sized("thick", FACE, PatternKind.BOOKMATCH, size(inch(16), inch(10), inch(1))),
      "face grain is no thicker than the thickest stock" to
        sized("thick", FACE, PatternKind.STRIPES, size(inch(16), inch(11), inch(1, 3, 4))),
      "a bookmatch needs a bandsaw" to
        suggestedNamed("face bookmatch 16x10").inShop("none", ShopProfile(resawMaxHeight = null)),
    )
}
