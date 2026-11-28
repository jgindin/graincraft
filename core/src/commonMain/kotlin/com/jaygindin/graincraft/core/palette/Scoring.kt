package com.jaygindin.graincraft.core.palette

import com.jaygindin.graincraft.core.patterns.RoleKind
import kotlin.math.abs

/** A pair of touching roles counts toward clarity from this share of the boundary. */
internal const val SIGNIFICANT_WEIGHT = 0.05

/** A touching pair closer than this in `L*` makes the pattern read as mush. */
internal const val MIN_CLARITY = 20.0

/** The `ΔL*` at which clarity is as good as it needs to be. */
internal const val FULL_CLARITY = 40.0

/**
 * `C*` from which a wood counts as saturated whatever its hue. At 25 nearly every wood in the
 * catalog was saturated, so the line sits above the tan and brown woods (maple 34, cherry 39).
 */
internal const val SATURATED_CHROMA = 45.0

/**
 * Hues from [SATURATED_HUE_MIN] to [SATURATED_HUE_MAX] are the browns and tans of ordinary woods.
 */
internal const val SATURATED_HUE_MIN = 30.0

/** The top of the ordinary hue range: a wood with a hue outside it (purpleheart) is saturated. */
internal const val SATURATED_HUE_MAX = 95.0

/** Saturated woods whose hues span more than this many degrees do not go together. */
internal const val ANALOGOUS_SPAN = 30.0

/** Neutrals with a hue below this are warm, the rest cool. */
internal const val WARM_BELOW_HUE = 50.0

/** Neutrals with less chroma than this are greys, which are neither warm nor cool. */
internal const val GREY_CHROMA = 5.0

/** A wood that bleeds may not touch one lighter than itself by more than this in `L*`. */
internal const val BLEED_LIGHTER_BY = 25.0

/** The widest Janka spread, in lbf, before a board warps and wears unevenly. */
internal const val MAX_JANKA_SPREAD = 1100

/** Each step down in a cube ordering is at least this many `L*` darker. */
internal const val CUBE_STEP = 10.0

private const val FULL_TURN = 360.0
private const val FAR_HUES_COST = 0.6
private const val MIXED_TEMPERATURE_COST = 0.1
private const val CLARITY_WEIGHT = 0.6
private const val HARMONY_WEIGHT = 0.4
private const val STRONG_CLARITY = 40.0
private const val GOOD_CLARITY = 30.0

/** `0.6 * min(1, clarity / 40) + 0.4 * harmony`. */
internal fun scoreOf(clarity: Double, harmony: Double): Double =
  CLARITY_WEIGHT * minOf(1.0, clarity / FULL_CLARITY) + HARMONY_WEIGHT * harmony

/**
 * Harmony of woods [labs] in roles [kinds]: 1, less 0.6 when two or more saturated woods outside
 * accent roles have hues more than 30 degrees apart, and less 0.1 when warm and cool neutrals mix.
 */
internal fun harmonyOf(kinds: List<RoleKind>, labs: List<Lab>): Double {
  var harmony = 1.0
  val saturatedHues =
    labs.indices
      .filter { kinds[it] != RoleKind.ACCENT && labs[it].isSaturated() }
      .map { labs[it].hueDegrees }
  if (saturatedHues.size >= 2 && hueSpan(saturatedHues) > ANALOGOUS_SPAN) harmony -= FAR_HUES_COST
  val neutralHues =
    labs.filter { !it.isSaturated() && it.chroma >= GREY_CHROMA }.map { it.hueDegrees }
  if (neutralHues.any { it < WARM_BELOW_HUE } && neutralHues.any { it >= WARM_BELOW_HUE }) {
    harmony -= MIXED_TEMPERATURE_COST
  }
  return harmony
}

/** Whether a colour is a saturated one rather than a neutral wood tone; greys are never. */
internal fun Lab.isSaturated(): Boolean =
  chroma >= SATURATED_CHROMA ||
    (chroma >= GREY_CHROMA && (hueDegrees < SATURATED_HUE_MIN || hueDegrees > SATURATED_HUE_MAX))

/** The smallest arc, in degrees, that holds all of [hues]. */
internal fun hueSpan(hues: List<Double>): Double {
  val sorted = hues.sorted()
  var widestGap = sorted.first() + FULL_TURN - sorted.last()
  for (i in 1 until sorted.size) widestGap = maxOf(widestGap, sorted[i] - sorted[i - 1])
  return FULL_TURN - widestGap
}

/** The `ΔL*` between two woods. */
internal fun lightnessGap(a: Lab, b: Lab): Double = abs(a.l - b.l)

/** One line on why a suggestion scored as it did. */
internal fun reasonOf(
  clarity: Double,
  lowContrast: Boolean,
  kinds: List<RoleKind>,
  labs: List<Lab>,
  names: List<String>,
): String {
  val contrast =
    when {
      clarity.isInfinite() -> "No touching woods to contrast"
      lowContrast -> "Low contrast: the best available for these woods"
      clarity >= STRONG_CLARITY -> "Strong light–dark contrast"
      clarity >= GOOD_CLARITY -> "Clear light–dark contrast"
      else -> "Moderate light–dark contrast"
    }
  return "$contrast; ${colourPhrase(kinds, labs, names)}"
}

private fun colourPhrase(kinds: List<RoleKind>, labs: List<Lab>, names: List<String>): String {
  val saturated = labs.indices.filter { labs[it].isSaturated() }
  val accents = saturated.filter { kinds[it] == RoleKind.ACCENT }
  val mains = saturated.filter { kinds[it] != RoleKind.ACCENT }
  val clashing = harmonyOf(kinds, labs) < 1.0
  val base =
    when {
      mains.size >= 2 ->
        if (clashing) "saturated woods of clashing hues" else "saturated woods of close hues"
      mains.size == 1 -> "${names[mains.single()]} as the main colour"
      clashing -> "warm and cool neutral woods"
      else -> "neutral woods"
    }
  if (accents.isEmpty()) return base
  val accentNames = accents.map { names[it] }
  val article = if (accentNames.size == 1 && accentNames.single().first() in "AEIOU") "an" else "a"
  return if (accentNames.size == 1) "$base with $article ${accentNames.single()} accent"
  else "$base with ${accentNames.joinToString(" and ")} accents"
}

private val AGING_WORDS = listOf("darken", "fade", "turns brown")

/** Catalog notes on woods that change colour with time, or null when none do. */
internal fun agingNoteOf(woods: List<Pair<String, List<String>>>): String? {
  val notes =
    woods
      .flatMap { (name, notes) ->
        notes
          .filter { n -> AGING_WORDS.any { n.contains(it, ignoreCase = true) } }
          .map { "$name: $it" }
      }
      .distinct()
  return notes.takeIf { it.isNotEmpty() }?.joinToString(" ")
}
