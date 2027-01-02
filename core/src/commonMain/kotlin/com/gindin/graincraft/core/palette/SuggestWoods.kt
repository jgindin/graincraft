package com.gindin.graincraft.core.palette

import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.rating
import com.gindin.graincraft.core.patterns.WoodRole
import com.gindin.graincraft.core.wood.Rating
import com.gindin.graincraft.core.wood.WoodSpecies
import com.gindin.graincraft.core.wood.Woods
import kotlin.math.round

/**
 * What to suggest woods for: the pattern's [roles], how much boundary each pair of them shares
 * ([weights], from [touchWeights]), the woods already chosen for some roles ([pins]), and which
 * [page] of results to show. [only], when given, limits the other roles to those wood ids; a pinned
 * wood stays whether or not it is one of them.
 */
data class SuggestRequest(
  val roles: List<WoodRole>,
  val weights: Map<Pair<Int, Int>, Double>,
  val mode: GrainMode,
  val woods: Woods,
  val pins: Map<Int, String>,
  val includeCaution: Boolean,
  val page: Int,
  val only: Set<String>? = null,
)

/**
 * One wood per role, in role order, with how well it scores and why. [clarity] is the smallest
 * `ΔL*` between woods of touching roles that share enough boundary to count, uncapped, and is
 * [Double.POSITIVE_INFINITY] when no pair of roles counts.
 */
data class Suggestion(
  val woods: List<String>,
  val clarity: Double,
  val harmony: Double,
  val score: Double,
  val lowContrast: Boolean,
  val reason: String,
  val agingNote: String?,
)

/** Suggestions on one page. */
const val SUGGESTIONS_PER_PAGE = 4

/**
 * Wood combinations for the roles of a pattern, best first, [SUGGESTIONS_PER_PAGE] per page.
 *
 * Combinations that break a hard rule are never offered. When none reaches the contrast floor, the
 * ones with the most contrast are offered flagged as low contrast. Pins that break the rules among
 * themselves are kept, but every pair with a free role must still obey them: when no wood can do
 * that for a free role, the list is empty. The search is deterministic: equal scores are ordered by
 * uncapped clarity, harmony and then the joined wood ids.
 */
fun suggestWoods(request: SuggestRequest): List<Suggestion> {
  if (request.roles.isEmpty()) return emptyList()
  val search = Search(request)
  val wanted = SUGGESTIONS_PER_PAGE * (request.page + 1)
  return Tier.entries
    .firstNotNullOfOrNull { tier ->
      search.run(tier).takeIf { it.isNotEmpty() }?.let { tier to it }
    }
    ?.let { (tier, found) ->
      search.pickDiverse(found, wanted).drop(SUGGESTIONS_PER_PAGE * request.page).map {
        search.suggestion(it, tier)
      }
    }
    .orEmpty()
}

/**
 * How strictly the search holds to the rules: later tiers are only tried when earlier find none.
 */
internal enum class Tier(val minClarity: Double, val relaxPinnedPairs: Boolean) {
  CLEAR(MIN_CLARITY, false),
  LOW_CONTRAST(Double.NEGATIVE_INFINITY, false),
  /**
   * Pins that break the rules among themselves are kept; every pair with a free role is checked.
   */
  PINS_ONLY(Double.NEGATIVE_INFINITY, true),
}

internal class Wood(val species: WoodSpecies) {
  val id = species.id
  val lab: Lab = species.oiled.base.toLab()
}

internal class Scored(
  val woods: IntArray,
  val ids: String,
  val clarity: Double,
  val harmony: Double,
  val score: Double,
)

private const val ROUNDING = 1e9

private fun key(x: Double): Double = round(x * ROUNDING)

private class Search(val request: SuggestRequest) {
  val n = request.roles.size
  val kinds = request.roles.map { it.kind }
  val pool: List<Wood> = request.woods.all.map(::Wood)
  private val poolIndex = pool.withIndex().associate { it.value.id to it.index }
  private val pinned: Map<Int, Int> =
    request.pins.entries
      .filter { it.key in 0 until n }
      .mapNotNull { (role, id) -> poolIndex[id]?.let { role to it } }
      .toMap()
  private val eligible: List<Int> =
    pool.indices
      .filter { rating(pool[it].species) != Rating.NOT_SUITABLE }
      .filter { rating(pool[it].species) == Rating.RECOMMENDED || request.includeCaution }
      .filter { request.only == null || pool[it].id in request.only }
  private val options: List<List<Int>> = List(n) { r -> pinned[r]?.let(::listOf) ?: eligible }
  private val rules = PairRules(pool, kinds, pinned.keys, request.weights)
  private val significant = rules.significant
  private val swaps = Interchangeable(kinds, pinned.keys, request.weights, pool.map { it.id })

  private fun rating(s: WoodSpecies): Rating = request.mode.rating(s.suitability).rating

  /** How many roles two suggestions must differ in: half the roles, rounded up, that are free. */
  private fun requiredDifferences(): Int {
    val free = (0 until n).count { it !in pinned }
    return minOf((n + 1) / 2, free)
  }

  /** Every combination (at most three roles) or the greedy ones (more) that [tier] allows. */
  fun run(tier: Tier): List<Scored> {
    val found = if (n <= EXHAUSTIVE_ROLES) exhaustive(tier) else greedy(tier)
    val order =
      if (tier == Tier.CLEAR) {
        compareBy<Scored>(
          { -key(it.score) },
          { -key(it.clarity) },
          { -key(it.harmony) },
          { it.ids },
        )
      } else {
        compareBy<Scored>(
          { -key(it.clarity) },
          { -key(it.score) },
          { -key(it.harmony) },
          { it.ids },
        )
      }
    return found.sortedWith(order).distinctBy { swaps.canonical(it.woods) }
  }

  private fun exhaustive(tier: Tier): List<Scored> {
    val out = ArrayList<Scored>()
    val assign = IntArray(n)
    fun place(role: Int) {
      if (role == n) {
        out.add(scored(assign.copyOf()))
        return
      }
      for (w in options[role]) {
        if ((0 until role).all { rules.pairOk(it, assign[it], role, w, tier) }) {
          assign[role] = w
          place(role + 1)
        }
      }
    }
    place(0)
    return out
  }

  private fun greedy(tier: Tier): List<Scored> {
    val order = (0 until n).sortedWith(compareBy({ -key(roleWeight(it)) }, { it }))
    val out = LinkedHashMap<String, Scored>()
    for (seed in options[order.first()]) {
      val assign = IntArray(n) { NONE }
      assign[order.first()] = seed
      var complete = true
      for (role in order.drop(1)) {
        val best =
          options[role]
            .filter { w ->
              order
                .filter { assign[it] != NONE }
                .all { rules.pairOk(it, assign[it], role, w, tier) }
            }
            .minWithOrNull(compareBy({ -key(partialScore(assign, role, it)) }, { pool[it].id }))
        if (best == null) {
          complete = false
          break
        }
        assign[role] = best
      }
      if (complete) scored(assign).let { if (it.ids !in out) out[it.ids] = it }
    }
    return out.values.toList()
  }

  private fun roleWeight(role: Int): Double =
    request.weights.entries
      .filter { role == it.key.first || role == it.key.second }
      .sumOf { it.value }

  private fun partialScore(assign: IntArray, role: Int, wood: Int): Double {
    val roles = (0 until n).filter { assign[it] != NONE || it == role }
    val labs = roles.map { pool[if (it == role) wood else assign[it]].lab }
    val clarity = clarityOf(roles, labs)
    return scoreOf(clarity, harmonyOf(roles.map { kinds[it] }, labs))
  }

  /** The smallest `ΔL*` over the significant pairs among [roles], infinite when there are none. */
  private fun clarityOf(roles: List<Int>, labs: List<Lab>): Double {
    var clarity = Double.POSITIVE_INFINITY
    for (i in roles.indices) for (j in 0 until i) {
      if (significant[roles[i]][roles[j]]) clarity = minOf(clarity, lightnessGap(labs[i], labs[j]))
    }
    return clarity
  }

  private fun scored(assign: IntArray): Scored {
    val roles = (0 until n).toList()
    val labs = roles.map { pool[assign[it]].lab }
    val clarity = clarityOf(roles, labs)
    val harmony = harmonyOf(kinds, labs)
    return Scored(
      woods = assign,
      ids = assign.joinToString(",") { pool[it].id },
      clarity = clarity,
      harmony = harmony,
      score = scoreOf(clarity, harmony),
    )
  }

  /**
   * The first [wanted] of [sorted] that each differ from all picked before them in enough roles.
   */
  fun pickDiverse(sorted: List<Scored>, wanted: Int): List<Scored> {
    val need = requiredDifferences()
    val picked = ArrayList<Scored>()
    for (c in sorted) {
      if (picked.size >= wanted) break
      if (picked.all { p -> (0 until n).count { p.woods[it] != c.woods[it] } >= need })
        picked.add(c)
    }
    return picked
  }

  fun suggestion(s: Scored, tier: Tier): Suggestion {
    val labs = s.woods.map { pool[it].lab }
    val low = tier != Tier.CLEAR || s.clarity < MIN_CLARITY
    val picked = s.woods.map { pool[it].species }
    return Suggestion(
      woods = picked.map { it.id },
      clarity = s.clarity,
      harmony = s.harmony,
      score = s.score,
      lowContrast = low,
      reason = reasonOf(s.clarity, low, kinds, labs, picked.map { it.name }),
      agingNote = agingNoteOf(picked.map { it.name to it.notes }),
    )
  }

  private companion object {
    const val EXHAUSTIVE_ROLES = 3
    const val NONE = -1
  }
}
