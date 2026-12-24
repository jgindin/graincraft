package com.jaygindin.graincraft.core.compile

import com.jaygindin.graincraft.core.audit.Issue
import com.jaygindin.graincraft.core.audit.audit
import com.jaygindin.graincraft.core.audit.auditEdges
import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.fabrication.CutPart
import com.jaygindin.graincraft.core.fabrication.Lumber
import com.jaygindin.graincraft.core.fabrication.cutListOf
import com.jaygindin.graincraft.core.fabrication.lumber
import com.jaygindin.graincraft.core.geometry.Rect2
import com.jaygindin.graincraft.core.guide.Stage
import com.jaygindin.graincraft.core.guide.planStages
import com.jaygindin.graincraft.core.layout.BoardLayout
import com.jaygindin.graincraft.core.layout.layoutOf
import com.jaygindin.graincraft.core.patterns.BuildOutcome
import com.jaygindin.graincraft.core.patterns.BuildResult
import com.jaygindin.graincraft.core.patterns.builderFor
import com.jaygindin.graincraft.core.patterns.nm
import com.jaygindin.graincraft.core.recipe.RecipeEngine
import com.jaygindin.graincraft.core.recipe.RecipeRun
import com.jaygindin.graincraft.core.recipe.View
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.UnitFormatter
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.math.roundToLong

/**
 * Everything the app shows for a design: the pattern built to size, the run of its recipe, and the
 * board, cut list, guide and warnings read from that run.
 */
data class CompiledDesign(
  val design: BoardDesign,
  val build: BuildResult,
  val run: RecipeRun,
  val layout: BoardLayout,
  val cutList: List<CutPart>,
  val lumber: Lumber,
  val stages: List<Stage>,
  val issues: List<Issue>,
)

sealed interface CompileResult {
  data class Ok(val compiled: CompiledDesign) : CompileResult

  data class Failed(val errors: List<CompileError>) : CompileResult
}

object DesignCompiler {
  /**
   * Compiles a design in one pure pass. Species ids are checked first, so every unknown one is
   * reported together; then the pattern's builder fits it and writes its recipe, which runs once,
   * and everything else is read from that run. The design's embedded custom woods count even when
   * `woods` lacks them, so an imported design compiles on any machine.
   */
  fun compile(
    design: BoardDesign,
    woods: Woods,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): CompileResult {
    val allWoods = woods.withExtra(design.embeddedCustomWoods)
    val unknown = speciesIds(design.pattern).filter { allWoods.byId(it) == null }
    if (unknown.isNotEmpty()) return CompileResult.Failed(unknown.map(CompileError::UnknownSpecies))
    val builder = builderFor(design.pattern)
    return when (val r = builder.build(design.grainMode, design.finished, profile, formatter)) {
      is BuildOutcome.Failed -> CompileResult.Failed(listOf(r.error))
      is BuildOutcome.Ok -> run(design, r.result, allWoods, profile, formatter)
    }
  }

  private fun run(
    design: BoardDesign,
    build: BuildResult,
    woods: Woods,
    profile: ShopProfile,
    formatter: UnitFormatter,
  ): CompileResult {
    val run =
      when (val r = RecipeEngine.run(build.recipe, finishedRect(build))) {
        is RecipeEngine.Result.Failed ->
          return CompileResult.Failed(listOf(CompileError.RecipeFailed(r.error)))
        is RecipeEngine.Result.Ok -> r.run
      }
    val parts = cutListOf(build.recipe, profile)
    val lumber = lumber(parts, profile)
    // A checkerboard's length can snap away from the target, so the layout and the warnings use
    // the size actually reached.
    val actual = build.actual
    return CompileResult.Ok(
      CompiledDesign(
        design = design,
        build = build,
        run = run,
        layout = layoutOf(run, actual),
        cutList = parts,
        lumber = lumber,
        stages = planStages(design, run, parts, lumber, woods, profile, formatter),
        issues =
          (audit(design.grainMode, actual, run, woods, formatter) +
              auditEdges(design.edges, actual, formatter))
            .sortedByDescending { it.severity },
      ),
    )
  }

  /** The finished board in the board assembly's coordinates, as [RecipeEngine.run] checks it. */
  private fun finishedRect(build: BuildResult): Rect2 {
    val a = build.actual
    return when (build.recipe.view) {
      View.END_GRAIN_FACE -> Rect2(0.0, 0.0, a.length.nm, a.width.nm)
      View.EDGE_GRAIN_TOP,
      View.FACE_GRAIN_TOP -> Rect2(0.0, 0.0, a.width.nm, a.thickness.nm)
    }
  }

  private fun speciesIds(pattern: PatternSpec): List<String> =
    when (pattern) {
      is PatternSpec.Stripes -> pattern.strips.map { it.speciesId }
      is PatternSpec.Checkerboard -> listOf(pattern.speciesA, pattern.speciesB)
      is PatternSpec.Brick -> listOf(pattern.brickSpecies, pattern.mortarSpecies)
      is PatternSpec.Basketweave -> pattern.cellStrips
      is PatternSpec.PixelGrid -> pattern.palette
      is PatternSpec.Chaotic -> pattern.species
      is PatternSpec.Chevron -> pattern.strips.map { it.speciesId }
      is PatternSpec.TumblingCubes -> listOf(pattern.top, pattern.left, pattern.right)
    }.distinct()
}

/** One plain sentence for the user, with every measurement in their units. */
fun CompileError.message(formatter: UnitFormatter): String =
  when (this) {
    is CompileError.OutOfRange ->
      "The ${fieldName(field)} must be between ${formatter.format(min)} and ${formatter.format(max)}."
    is CompileError.PatternNotAllowedInGrain ->
      "${grainName(mode)}-grain boards can only be striped; checkerboard and brick patterns need " +
        "end grain."
    CompileError.NoStrips -> "Add at least one strip."
    is CompileError.NonPositiveWidth -> "Strip ${stripIndex + 1} needs a width greater than zero."
    is CompileError.StripOutOfRange ->
      "Strip ${stripIndex + 1} must be between ${formatter.format(min)} and " +
        "${formatter.format(max)} wide on the finished board."
    is CompileError.CellError,
    is CompileError.ChaoticError,
    is CompileError.ChevronError -> patternMessage(formatter)
    is CompileError.NonPositiveDimension -> "The ${fieldName(field)} must be greater than zero."
    is CompileError.UnknownSpecies -> "The wood \"$id\" is not in your wood list."
    is CompileError.NoValidSplit ->
      "Panel $panel can't be split into sub-panels ${formatter.format(limit)} wide or less, " +
        "because a single strip is wider than that; use narrower strips or a wider tool."
    is CompileError.FaceGrainTooThick ->
      "A face-grain board this thick needs stock ${formatter.format(thickness)} thick, " +
        "thicker than your thickest, ${formatter.format(thickest)}."
    is CompileError.BladeTiltTooSteep ->
      "Step \"$step\" needs the blade tilted ${degrees(needed)}, but your saw tilts only " +
        "${degrees(max)}; change the design or raise the blade tilt in Shop."
    is CompileError.CutTooDeep ->
      "Step \"$step\" is ${formatter.format(depth)} deep, but your saw cuts only " +
        "${formatter.format(max)}; change the design or raise the cut depth in Shop."
    is CompileError.RecipeFailed ->
      "GrainCraft could not work out how to build this design. This is a bug; please report it."
  }

/** The grain's name as it starts a sentence: "Edge", "End" or "Face". */
private fun grainName(mode: GrainMode): String =
  when (mode) {
    GrainMode.EDGE_GRAIN -> "Edge"
    GrainMode.END_GRAIN -> "End"
    GrainMode.FACE_GRAIN -> "Face"
  }

/** An angle to a tenth of a degree, a whole one without the decimal: `30°`, `22.5°`. */
private fun degrees(angle: Double): String {
  val tenths = (angle * TENTHS).roundToLong()
  val whole = tenths / TENTHS
  return if (tenths % TENTHS == 0L) "$whole°" else "$whole.${tenths % TENTHS}°"
}

private const val TENTHS = 10

/** The errors of one pattern's own parameters. */
private fun CompileError.patternMessage(formatter: UnitFormatter): String =
  when (this) {
    is CompileError.CellError -> cellMessage(formatter)
    is CompileError.ChaoticError -> chaoticMessage(formatter)
    is CompileError.ChevronError -> chevronMessage()
    else -> message(formatter)
  }

private fun CompileError.CellError.cellMessage(formatter: UnitFormatter): String =
  when (this) {
    is CompileError.CellStripCount -> "A basketweave cell needs $min to $max strips."
    is CompileError.GridCountOutOfRange ->
      "The pixel grid needs $min to $max " +
        (if (field == "palette") "woods in its palette." else "$field.")
    is CompileError.CellTooSmall ->
      "Each cell must be at least ${formatter.format(min)} across: use fewer columns or a wider " +
        "board."
    is CompileError.GridCellCount ->
      "The pixel grid has $actual cells but needs $expected, one for each column of each row."
    is CompileError.PaintOutOfPalette ->
      "Cell ${cellIndex + 1} is painted with a wood that is not in the palette."
  }

private fun CompileError.ChaoticError.chaoticMessage(formatter: UnitFormatter): String =
  when (this) {
    is CompileError.SpeciesCount -> "A chaotic board needs $min to $max species."
    is CompileError.WidthRangeEmpty ->
      "The minimum strip width (${formatter.format(min)}) must be no more than the maximum " +
        "(${formatter.format(max)}), with at least one whole 1/16\" from one to the other."
  }

private fun CompileError.ChevronError.chevronMessage(): String =
  when (this) {
    is CompileError.StripeCount -> "A chevron's stripe period needs $min to $max strips."
    is CompileError.AngleOutOfRange ->
      "The stripe angle must be a whole number of degrees from $min° to $max°."
  }

private fun fieldName(field: String): String =
  when (field) {
    "targetCell" -> "cell size"
    "targetBrickWidth" -> "brick width"
    "targetBrickHeight" -> "brick height"
    "mortarWidth" -> "mortar width"
    "rowHeight" -> "row height"
    "gridLength" -> "length the grid's rows make"
    "minWidth" -> "minimum strip width"
    "maxWidth" -> "maximum strip width"
    "maxShift" -> "maximum row shift"
    "targetColumn" -> "column width"
    "targetEdge" -> "cube edge"
    else -> field
  }
