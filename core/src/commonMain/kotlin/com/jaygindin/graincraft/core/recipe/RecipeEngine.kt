package com.jaygindin.graincraft.core.recipe

import com.jaygindin.graincraft.core.geometry.Affine2
import com.jaygindin.graincraft.core.geometry.HalfPlane
import com.jaygindin.graincraft.core.geometry.Polygon
import com.jaygindin.graincraft.core.geometry.Rect2
import com.jaygindin.graincraft.core.geometry.Vec2
import com.jaygindin.graincraft.core.units.Length
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Runs a recipe's steps over a map of named assemblies, checking each glue-up for overlaps and the
 * finished board for coverage. Shop numbers stay exact in [Length]; the plane runs in Double.
 */
object RecipeEngine {
  /** One micron: the overlap, gap and length mismatch allowed, far below any glue line. */
  const val TOLERANCE_NM = 1_000.0

  /**
   * A bound on the parts held across a run, so a runaway recipe fails before it eats the memory.
   * The largest bounded phase 1 board (1/32" stripes, 1/4" rows) holds about 223,000.
   */
  const val MAX_PARTS = 500_000

  sealed interface Result {
    data class Ok(val run: RecipeRun) : Result

    data class Failed(val error: RecipeError) : Result
  }

  /**
   * [finished] is in the board assembly's own coordinates: [0, L] × [0, W] for an end-grain face,
   * or the cross-section [0, W] × [0, T] for an edge-grain top.
   */
  fun run(recipe: Recipe, finished: Rect2): Result {
    val assemblies = LinkedHashMap<String, Assembly>()
    return try {
      val runner = StepRunner(assemblies)
      recipe.steps.forEachIndexed { i, step -> runner.apply(i, step) }
      val final = recipe.steps.size
      val board = assemblies[recipe.board] ?: fail(RecipeError.UnknownAssembly(final, recipe.board))
      checkCoverage(final, board, finished)
      Result.Ok(RecipeRun(recipe, assemblies.toMap()))
    } catch (e: RecipeFailure) {
      Result.Failed(e.error)
    }
  }

  private fun checkCoverage(step: Int, board: Assembly, finished: Rect2) {
    checkOverlaps(step, board.parts, groups = null)
    val covered = board.parts.sumOf { it.shape.clipTo(finished)?.area() ?: 0.0 }
    val width = finished.x1 - finished.x0
    val height = finished.y1 - finished.y0
    val missing = width * height - covered
    if (missing > TOLERANCE_NM * 2 * (width + height)) fail(RecipeError.Gap(missing))
  }
}

/** Unwinds a run from deep inside a step; [RecipeEngine.run] turns it into a result. */
private class RecipeFailure(val error: RecipeError) : Exception()

private fun fail(error: RecipeError): Nothing = throw RecipeFailure(error)

/** One runner serves a whole run, so its part count spans every assembly in the map. */
private class StepRunner(private val assemblies: MutableMap<String, Assembly>) {
  private var index = 0

  /** The parts held by every assembly in the map. */
  private var totalParts = 0L

  fun apply(index: Int, step: Step) {
    this.index = index
    when (step) {
      is Step.Mill -> mill(step)
      is Step.Glue -> glue(step)
      is Step.Split -> split(step)
      is Step.FlattenLongGrain -> put(find(step.panel).flattenedLongGrain(step))
      is Step.Crosscut -> crosscut(step)
      is Step.RipAssembly -> rip(step)
      is Step.Resaw -> find(step.from).resawn(step, index).forEach(::put)
      is Step.FlattenEndGrain -> flattenEndGrain(step)
      is Step.Trim -> put(find(step.assembly).trimmed(step.keep))
    }
  }

  private fun find(name: String): Assembly =
    assemblies[name] ?: fail(RecipeError.UnknownAssembly(index, name))

  private fun put(assembly: Assembly) {
    val replaced = assemblies[assembly.name]?.parts?.size ?: 0
    totalParts += assembly.parts.size - replaced
    limitParts(0)
    assemblies[assembly.name] = assembly
  }

  private fun invalid(reason: String): Nothing = fail(RecipeError.InvalidStep(index, reason))

  private fun mill(step: Step.Mill) {
    limitParts(step.parts.sumOf { it.strips.size.toLong() })
    for (milled in step.parts) {
      for (strip in milled.strips) {
        put(
          Assembly(
            "s${strip.id}",
            listOf(Part(strip, strip.profile, Affine2.IDENTITY)),
            milled.length,
          ),
        )
      }
    }
  }

  private fun glue(step: Step.Glue) {
    val placed = step.placements.map { find(it.assembly) to it.transform }
    if (placed.isEmpty()) invalid("a glue-up needs at least one assembly")
    limitParts(placed.sumOf { it.first.parts.size.toLong() })
    val length = placed.first().first.length
    for ((assembly, _) in placed) {
      if (abs(assembly.length.nanometres - length.nanometres) > RecipeEngine.TOLERANCE_NM) {
        fail(RecipeError.LengthMismatch(index, length, assembly.length))
      }
    }
    val parts = placed.flatMap { (assembly, t) -> assembly.parts.map { it.moved(t) } }
    val groups = placed.flatMapIndexed { i, (assembly, _) -> List(assembly.parts.size) { i } }
    checkOverlaps(index, parts, groups)
    put(Assembly(step.into, parts, length))
  }

  private fun split(step: Step.Split) {
    val panel = find(step.panel)
    if (step.names.size != step.groups.size) invalid("a split needs one name per group")
    val indices = panel.parts.indices
    step.groups.zip(step.names).forEach { (group, name) ->
      if (!group.all { it in indices }) invalid("split group $group is outside ${step.panel}")
      put(Assembly(name, group.map { panel.parts[it] }, panel.length))
    }
  }

  private fun crosscut(step: Step.Crosscut) {
    val from = find(step.from)
    if (step.names.size != step.count) invalid("a crosscut needs one name per slice")
    val needed = (step.thickness + step.kerf) * step.count
    if (from.length < needed) fail(RecipeError.TooShort(index, needed, from.length))
    limitParts(step.count.toLong() * from.parts.size)
    step.names.forEachIndexed { i, name ->
      put(Assembly(name, from.parts.map { it.copy(sliceIndex = i) }, step.thickness))
    }
  }

  private fun rip(step: Step.RipAssembly) {
    val from = find(step.from)
    if (step.names.size != step.lines.size + 1) invalid("a rip needs one name per piece")
    val normal = ripNormal(index, step.lines)
    val offsets = step.lines.map { dot(normal, it.point) }.sorted()
    limitParts(step.names.size.toLong() * from.parts.size)
    val halfKerf = step.kerf.nanometres / 2.0
    val away = Vec2(-normal.x, -normal.y)
    step.names.forEachIndexed { i, name ->
      val below = offsets.getOrNull(i)?.let { HalfPlane(normal, it - halfKerf) }
      val above = offsets.getOrNull(i - 1)?.let { HalfPlane(away, -(it + halfKerf)) }
      val parts =
        from.parts.mapNotNull { part ->
          var shape: Polygon? = part.shape
          if (below != null) shape = shape?.clip(below)
          if (above != null) shape = shape?.clip(above)
          shape?.let { part.copy(shape = it) }
        }
      put(Assembly(name, parts, from.length))
    }
  }

  private fun flattenEndGrain(step: Step.FlattenEndGrain) {
    val assembly = find(step.assembly)
    val removed = if (step.bothFaces) step.allowance * 2 else step.allowance
    if (assembly.length <= removed) fail(RecipeError.TooShort(index, removed, assembly.length))
    put(assembly.copy(length = assembly.length - removed))
  }

  /**
   * Fails when [adding] more parts would take the run over the limit. Multiplying steps call it
   * before building their parts; [put] calls it as a backstop for every other step.
   */
  private fun limitParts(adding: Long) {
    val count = totalParts + adding
    if (count > RecipeEngine.MAX_PARTS) {
      fail(RecipeError.TooManyParts(min(count, Int.MAX_VALUE.toLong()).toInt()))
    }
  }
}

private fun dot(a: Vec2, b: Vec2) = a.x * b.x + a.y * b.y

private fun Part.moved(t: Affine2) = copy(shape = shape.transformed(t), fromStrip = t * fromStrip)

private fun Polygon.clipTo(r: Rect2): Polygon? =
  clip(HalfPlane(Vec2(1.0, 0.0), r.x1))
    ?.clip(HalfPlane(Vec2(-1.0, 0.0), -r.x0))
    ?.clip(HalfPlane(Vec2(0.0, 1.0), r.y1))
    ?.clip(HalfPlane(Vec2(0.0, -1.0), -r.y0))

/**
 * Fails on the first pair of parts that overlap by more than the tolerance. Parts with the same
 * [groups] entry came from one already-checked assembly and are skipped; null checks every pair.
 * The parts are swept in order of their left edge, so only pairs whose boxes meet are clipped.
 */
private fun checkOverlaps(step: Int, parts: List<Part>, groups: List<Int>?) {
  val bounds = parts.map { it.shape.bounds() }
  val order = parts.indices.sortedBy { bounds[it].x0 }
  for ((k, i) in order.withIndex()) {
    var next = k + 1
    while (next < order.size && bounds[order[next]].x0 < bounds[i].x1) {
      val j = order[next]
      if (groups == null || groups[i] != groups[j]) {
        overlapArea(parts[i].shape, bounds[i], parts[j].shape, bounds[j])?.let {
          fail(RecipeError.Overlap(step, it))
        }
      }
      next++
    }
  }
}

/**
 * The overlap of [a] and [b] when it is thicker than the tolerance, else null. Its thickness is
 * taken as its area over the longer side of the two boxes' common box, so a thin sliver along a
 * long glue line is measured by its width, not its length.
 */
private fun overlapArea(a: Polygon, boundsA: Rect2, b: Polygon, boundsB: Rect2): Double? {
  val w = min(boundsA.x1, boundsB.x1) - max(boundsA.x0, boundsB.x0)
  val h = min(boundsA.y1, boundsB.y1) - max(boundsA.y0, boundsB.y0)
  if (w <= 0.0 || h <= 0.0) return null
  val area = a.intersectionArea(b)
  return if (area > RecipeEngine.TOLERANCE_NM * max(w, h)) area else null
}

/**
 * The top and bottom halves of a resaw through the middle of the assembly's thickness, the kerf and
 * each sawn face's cleanup taken out between them. Each part keeps its transform and notes where in
 * its strip the middle of the kerf ran.
 */
private fun Assembly.resawn(step: Step.Resaw, index: Int): List<Assembly> {
  fun invalid(reason: String): Nothing = fail(RecipeError.InvalidStep(index, reason))
  if (step.names.size != 2) invalid("a resaw makes two halves, so it needs two names")
  val bounds = parts.map { it.shape.bounds() }
  val y0 = bounds.minOf { it.y0 }
  val y1 = bounds.maxOf { it.y1 }
  val middle = (y0 + y1) / 2
  val off = step.kerf.nanometres / 2.0 + step.cleanup.nanometres
  if (middle - off <= y0) invalid("the kerf and cleanup take the whole of ${step.from}")
  val top = HalfPlane(Vec2(0.0, -1.0), -(middle + off))
  val bottom = HalfPlane(Vec2(0.0, 1.0), middle - off)
  return step.names.zip(listOf(top, bottom)) { name, half ->
    val kept = parts.mapNotNull { part ->
      val centre = part.shape.bounds().let { (it.x0 + it.x1) / 2 }
      val sawnAt = part.fromStrip.inverse().apply(Vec2(centre, middle)).y
      part.shape.clip(half)?.let { part.copy(shape = it, sawnAt = sawnAt) }
    }
    Assembly(name, kept, length)
  }
}

/** Clips to [allowance/2, allowance/2 + to] in y and shifts down, so the flat panel sits on 0. */
private fun Assembly.flattenedLongGrain(step: Step.FlattenLongGrain): Assembly {
  val bottom = step.allowance.nanometres / 2.0
  val top = bottom + step.to.nanometres
  val down = Affine2.translate(0.0, -bottom)
  val kept = parts.mapNotNull { part ->
    part.shape
      .clip(HalfPlane(Vec2(0.0, -1.0), -bottom))
      ?.clip(HalfPlane(Vec2(0.0, 1.0), top))
      ?.let { part.copy(shape = it).moved(down) }
  }
  return copy(parts = kept)
}

private fun Assembly.trimmed(keep: Rect2): Assembly {
  val toCorner = Affine2.translate(-keep.x0, -keep.y0)
  val kept = parts.mapNotNull { part ->
    part.shape.clipTo(keep)?.let { part.copy(shape = it).moved(toCorner) }
  }
  return copy(parts = kept)
}

/** Directions whose angle differs by less than this sine (about 0.2 arc-seconds) are parallel. */
private const val PARALLEL_SINE = 1e-6

/**
 * The unit normal shared by parallel [lines], turned a quarter counter-clockwise from the first.
 */
private fun ripNormal(step: Int, lines: List<RipLine>): Vec2 {
  fun invalid(reason: String): Nothing = fail(RecipeError.InvalidStep(step, reason))
  if (lines.isEmpty()) invalid("a rip needs at least one line")
  val first = lines.first().direction
  val size = hypot(first.x, first.y)
  if (size == 0.0) invalid("a rip line needs a direction")
  for (line in lines) {
    val d = line.direction
    val sine = (first.x * d.y - first.y * d.x) / (size * hypot(d.x, d.y))
    // Written as "not within" so a zero direction, whose sine is NaN, is rejected too.
    if (!(abs(sine) <= PARALLEL_SINE)) invalid("rip lines must be parallel")
  }
  return Vec2(-first.y / size, first.x / size)
}
