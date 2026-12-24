package com.jaygindin.graincraft.core.patterns

import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.fabrication.validate
import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.recipe.ArrangeRule
import com.jaygindin.graincraft.core.recipe.Placement
import com.jaygindin.graincraft.core.recipe.Step
import com.jaygindin.graincraft.core.recipe.StripRole
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.shop.longGrainFlattening
import com.jaygindin.graincraft.core.shop.splitLimit
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.units.max

private const val TOP_HALF = "top half"
private const val BOTTOM_HALF = "bottom half"

/**
 * One blank resawn through its thickness and opened like a book, with an optional seam strip
 * between the halves.
 *
 * Each half is `h = (W + 2e − s) / 2` wide, rounded up to 1/64": both come from one blank, so they
 * are always equal, and any extra from the rounding comes off with the edge trim, split evenly. The
 * blank is `B = 2(T + a) + k + 2c` thick, so each half planes to `T + a` once the kerf `k` and the
 * cleanup `c` on its sawn face are gone. The blank stands on edge on the bandsaw, so `h` must not
 * be taller than the saw resaws.
 *
 * The blank's heart side is down, as the first board of any face-grain glue-up's is. Its bottom
 * half lies as sawn on the left; its top half is turned over about the edge that meets the seam, a
 * 180° turn in the plane, so both sawn faces come up and the figure mirrors across the seam. The
 * seam strip, between them, is the second board, so its heart side is up.
 */
class BookmatchBuilder(private val pattern: PatternSpec.Bookmatch) : PatternBuilder {
  override fun build(
    mode: GrainMode,
    target: Dimensions,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): BuildOutcome {
    // Validation bounds the size first, so the book's arithmetic cannot overflow.
    val book by lazy {
      val seam = pattern.seam?.width ?: Length.ZERO
      val height = target.thickness + profile.edgeGrainFlattenAllowance
      Book(
        target,
        half = halfWidth(target.width + profile.edgeTrimPerSide * 2 - seam),
        seam = seam,
        height = height,
        blank = height * 2 + profile.bandsawKerf + profile.resawCleanup * 2,
        profile = profile,
      )
    }
    val error = validate(mode, target, pattern) ?: book.shopError()
    if (error != null) return BuildOutcome.Failed(error)
    return book.write().toOutcome(target, emptyList(), roles())
  }

  private fun roles(): List<WoodRole> =
    listOfNotNull(
      WoodRole("Wood", RoleKind.MAIN),
      pattern.seam?.let { WoodRole("Seam", RoleKind.ACCENT) },
    )

  /** The board's numbers, worked out; [write] turns them into the recipe. */
  private inner class Book(
    val target: Dimensions,
    val half: Length,
    val seam: Length,
    val height: Length,
    val blank: Length,
    val profile: ShopProfile,
  ) {
    /** Why the shop can't make the book: no bandsaw, halves too tall for it, or stock too thin. */
    fun shopError(): CompileError? {
      val capacity = profile.resawMaxHeight
      val thickest = profile.surfacedThickness.values.maxOrNull()
      return when {
        capacity == null -> CompileError.NoBandsaw
        half > capacity -> CompileError.ResawTooTall(half, capacity)
        thickest != null && blank > thickest ->
          CompileError.BookmatchBlankTooThick(target.thickness, blank, thickest)
        else -> null
      }
    }

    fun write(): Written {
      val widths = listOfNotNull(half, seam.takeIf { it > Length.ZERO }, half)
      val panel = half * 2 + seam
      val flattening = longGrainFlattening(panel, profile)
      val limit = splitLimit(flattening, endGrainPanel = false, profile)
      // A half is the widest piece, so only a half can keep the book from being split.
      val groups =
        splitPanel(widths, limit)
          ?: return Written.Failed(CompileError.HalfTooWideToFlatten(half, checkNotNull(limit)))
      val names = subPanelNames(PANEL_1, groups.size)
      val panelOf = panelOfEach(groups, names)
      val length = max(target.length + profile.endTrim, profile.minPanelLength)
      val writer = RecipeWriter()
      val wood = StripSpec(pattern.speciesId, StripRole.PLAIN, 0, seedIndex = 0, heartUp = false)
      val board = writer.mill(wood, half, MillTarget(panelOf.first(), blank, length))
      writer.alsoIn(board, panelOf.last())
      val seamStrip =
        pattern.seam?.let {
          val spec = StripSpec(it.speciesId, StripRole.PLAIN, 1, seedIndex = 1, heartUp = true)
          writer.mill(spec, seam, MillTarget(panelOf[1], height, length))
        }
      val from = "s${board.strip.id}"
      val resaw =
        Step.Resaw(from, listOf(TOP_HALF, BOTTOM_HALF), profile.bandsawKerf, profile.resawCleanup)
      writer.add(resaw)
      // The top half's sawn face, at B − (T + a), turns up to T + a, and its seam-side edge, at h,
      // turns to meet the seam at h + s.
      val opened = Affine2(-1.0, 0.0, 0.0, -1.0, (half * 2 + seam).nm, blank.nm)
      val placements =
        listOfNotNull(
          Placement(BOTTOM_HALF, Affine2.IDENTITY),
          seamStrip?.let { Placement("s${it.strip.id}", Affine2.translate(half.nm, 0.0)) },
          Placement(TOP_HALF, opened),
        )
      writer.add(Step.Glue(PANEL_1, placements, ArrangeRule.BOOK_OPENED))
      if (groups.size > 1) {
        writer.add(Step.Split(PANEL_1, groups.map { it.toList() }, names))
      }
      // The rounding's extra comes off with the edge trim, half from each edge.
      val left = (panel - target.width) / 2
      val name = writer.flattenJoinAndTrim(names, target, height, flattening, left)
      return recipeWithinLimits(writer.recipe(name, View.FACE_GRAIN_TOP), profile)
    }
  }
}

/** Half of `across` rounded up to the 64th, so two halves always cover it. */
private fun halfWidth(across: Length): Length {
  val step = 2 * Length.NM_PER_SIXTY_FOURTH
  val sixtyFourths = (across.nanometres + step - 1).floorDiv(step)
  return Length(sixtyFourths * Length.NM_PER_SIXTY_FOURTH)
}
