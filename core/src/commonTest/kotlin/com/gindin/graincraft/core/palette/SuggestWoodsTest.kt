package com.gindin.graincraft.core.palette

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.patterns.RoleKind
import com.gindin.graincraft.core.patterns.WoodRole
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.wood.Rating
import com.gindin.graincraft.core.wood.WoodSpecies
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SuggestWoodsTest {
  private val woods = Woods(emptyList())

  private fun species(id: String): WoodSpecies = woods.byId(id)!!

  private fun lab(id: String): Lab = species(id).oiled.base.toLab()

  private fun role(kind: RoleKind, i: Int = 0) = WoodRole("Wood ${i + 1}", kind)

  private val stripeRoles =
    listOf(role(RoleKind.MAIN, 0), role(RoleKind.MAIN, 1), role(RoleKind.ACCENT, 2))

  private val allPairs = mapOf((0 to 1) to 1.0 / 3, (0 to 2) to 1.0 / 3, (1 to 2) to 1.0 / 3)

  private fun request(
    roles: List<WoodRole> = stripeRoles,
    weights: Map<Pair<Int, Int>, Double> = allPairs,
    mode: GrainMode = GrainMode.EDGE_GRAIN,
    pins: Map<Int, String> = emptyMap(),
    includeCaution: Boolean = false,
    page: Int = 0,
    woods: Woods = this.woods,
    only: Set<String>? = null,
  ) = SuggestRequest(roles, weights, mode, woods, pins, includeCaution, page, only)

  private fun pages(base: SuggestRequest, count: Int): List<Suggestion> =
    (0 until count).flatMap { suggestWoods(base.copy(page = it)) }

  private fun rating(id: String, mode: GrainMode): Rating =
    species(id).suitability.let {
      if (mode == GrainMode.END_GRAIN) it.endGrain.rating else it.edgeGrain.rating
    }

  @Test
  fun neverNotSuitable() {
    for (mode in GrainMode.entries) {
      for (s in pages(request(mode = mode, includeCaution = true), 4)) {
        for (id in s.woods) assertTrue(rating(id, mode) != Rating.NOT_SUITABLE, "$id in $mode")
      }
    }
  }

  @Test
  fun cautionOnlyWhenAllowed() {
    val off = pages(request(mode = GrainMode.END_GRAIN, includeCaution = false), 6)
    for (s in off) for (id in s.woods) assertEquals(
      Rating.RECOMMENDED,
      rating(id, GrainMode.END_GRAIN),
    )
    val on = pages(request(mode = GrainMode.END_GRAIN, includeCaution = true), 12)
    assertTrue(on.any { s -> s.woods.any { rating(it, GrainMode.END_GRAIN) == Rating.CAUTION } })
  }

  @Test
  fun jankaSpreadRespected() {
    for (pins in listOf(emptyMap(), mapOf(0 to "bloodwood"), mapOf(1 to "eastern-white-pine"))) {
      val all = pages(request(pins = pins, includeCaution = true), 4)
      assertTrue(all.isNotEmpty())
      for (s in all.filter { !it.lowContrast }) {
        val j = s.woods.map { species(it).jankaLbf }
        assertTrue(j.max() - j.min() <= 1100, "${s.woods} spread ${j.max() - j.min()}")
      }
    }
  }

  @Test
  fun bleedNotBesideLight() {
    val two = listOf(role(RoleKind.MAIN, 0), role(RoleKind.MAIN, 1))
    val padauk = lab("african-padauk")
    val all =
      pages(
        request(roles = two, weights = mapOf((0 to 1) to 1.0), pins = mapOf(0 to "african-padauk")),
        4,
      )
    assertTrue(all.isNotEmpty())
    for (s in all) {
      assertEquals("african-padauk", s.woods[0])
      assertTrue(lab(s.woods[1]).l - padauk.l <= 25.0, "${s.woods[1]} is too light beside padauk")
    }
  }

  @Test
  fun pinsRespected() {
    val pins = mapOf(0 to "black-walnut", 2 to "hard-maple")
    val all = pages(request(pins = pins), 3)
    assertTrue(all.isNotEmpty())
    for (s in all) {
      assertEquals("black-walnut", s.woods[0])
      assertEquals("hard-maple", s.woods[2])
    }
  }

  @Test
  fun onlyTheWoodsGivenAreSuggested() {
    val only = setOf("black-walnut", "hard-maple", "yellow-birch", "american-cherry")
    val all = pages(request(only = only), 3)
    assertTrue(all.isNotEmpty())
    for (s in all) assertTrue(only.containsAll(s.woods), "${s.woods}")
  }

  @Test
  fun aPinnedWoodStaysThoughItIsNotAmongTheOnlyWoods() {
    val only = setOf("hard-maple", "yellow-birch", "american-cherry")
    val all = pages(request(pins = mapOf(0 to "black-walnut"), only = only), 3)
    assertTrue(all.isNotEmpty())
    for (s in all) {
      assertEquals("black-walnut", s.woods[0])
      assertTrue(only.containsAll(s.woods.drop(1)), "${s.woods}")
    }
  }

  @Test
  fun tooFewOnlyWoodsGivesNothing() {
    assertEquals(emptyList(), suggestWoods(request(only = setOf("black-walnut", "hard-maple"))))
    assertEquals(emptyList(), suggestWoods(request(only = emptySet())))
  }

  @Test
  fun onlyWoodsStillObeyTheRatings() {
    // Red oak is Not suitable for end grain and white ash is Caution there.
    val mode = GrainMode.END_GRAIN
    val two = listOf(role(RoleKind.MAIN, 0), role(RoleKind.MAIN, 1))
    val only = setOf("black-walnut", "red-oak", "white-ash", "hard-maple")
    fun woodsFor(caution: Boolean) =
      pages(
          request(
            roles = two,
            weights = mapOf((0 to 1) to 1.0),
            mode = mode,
            includeCaution = caution,
            only = only,
          ),
          4,
        )
        .flatMap { it.woods }
        .toSet()
    assertEquals(setOf("black-walnut", "hard-maple"), woodsFor(caution = false))
    assertEquals(Rating.NOT_SUITABLE, rating("red-oak", mode))
    assertEquals(Rating.CAUTION, rating("white-ash", mode))
    assertEquals(setOf("black-walnut", "hard-maple", "white-ash"), woodsFor(caution = true))
  }

  @Test
  fun cubesOrderedLightToDark() {
    val cubes =
      listOf(role(RoleKind.LIGHTEST, 0), role(RoleKind.MIDDLE, 1), role(RoleKind.DARKEST, 2))
    val all = pages(request(roles = cubes, mode = GrainMode.END_GRAIN), 3)
    assertTrue(all.isNotEmpty())
    for (s in all) {
      val l = s.woods.map { lab(it).l }
      assertTrue(l[0] - l[1] >= 10.0 && l[1] - l[2] >= 10.0, "${s.woods} L* $l")
    }
  }

  @Test
  fun cubeStepsNeedTenEvenWhenTheTouchIsMinor() {
    val cubes =
      listOf(role(RoleKind.LIGHTEST, 0), role(RoleKind.MIDDLE, 1), role(RoleKind.DARKEST, 2))
    val minor = mapOf((0 to 1) to 0.01, (1 to 2) to 0.01, (0 to 2) to 0.01)
    val all = pages(request(roles = cubes, weights = minor, mode = GrainMode.END_GRAIN), 3)
    assertTrue(all.isNotEmpty())
    for (s in all) {
      val l = s.woods.map { lab(it).l }
      assertTrue(l[0] - l[1] >= 10.0 && l[1] - l[2] >= 10.0, "${s.woods} L* $l")
    }
    // Woods 5 apart in L* would pass without the rule, so the closest allowed pair is 10 apart.
    assertTrue(all.any { s -> lab(s.woods[0]).l - lab(s.woods[1]).l < 20.0 })
  }

  @Test
  fun clarityIsTheUncappedMinimumGap() {
    val two = listOf(role(RoleKind.CONTRAST, 0), role(RoleKind.CONTRAST, 1))
    val r =
      request(
        roles = two,
        weights = mapOf((0 to 1) to 1.0),
        pins = mapOf(0 to "black-walnut", 1 to "hard-maple"),
      )
    val s = suggestWoods(r).single()
    assertEquals(lab("hard-maple").l - lab("black-walnut").l, s.clarity, 1e-9)
    assertTrue(s.clarity > 50.0)
    assertEquals(1.0, s.score, 1e-9)
    val none = suggestWoods(request(roles = two, weights = emptyMap())).first()
    assertEquals(Double.POSITIVE_INFINITY, none.clarity)
  }

  @Test
  fun pinsOnlyTierStillAppliesEveryRuleToFreeRoles() {
    // Bloodwood (2900 lbf) and hard maple (1450) break the Janka rule between themselves, so the
    // pins cannot be met; the free role must still go with both of them.
    val r = request(pins = mapOf(0 to "bloodwood", 1 to "hard-maple"), includeCaution = false)
    val all = pages(r, 3)
    assertTrue(all.isNotEmpty())
    for (s in all) {
      assertTrue(s.lowContrast)
      val free = species(s.woods[2])
      assertEquals(Rating.RECOMMENDED, rating(free.id, GrainMode.EDGE_GRAIN))
      for (other in s.woods.take(2)) {
        val o = species(other)
        assertTrue(free.id != o.id, "${s.woods} repeats a wood")
        assertTrue(kotlin.math.abs(free.jankaLbf - o.jankaLbf) <= 1100, "${s.woods} Janka")
        assertTrue(!(free.bleedsColor && lab(o.id).l - lab(free.id).l > 25.0), "${s.woods} bleeds")
        assertTrue(!(o.bleedsColor && lab(free.id).l - lab(o.id).l > 25.0), "${s.woods} bleeds")
      }
    }
  }

  @Test
  fun noFreeWoodFitsImpossiblePinsGivesNothing() {
    // Janka 2900 and 380: no wood is within 1100 lbf of both, so the free role has no choice.
    val r = request(pins = mapOf(0 to "bloodwood", 1 to "eastern-white-pine"))
    assertEquals(emptyList(), suggestWoods(r))
  }

  @Test
  fun noTouchingPairsSaysSoInTheReason() {
    val two = listOf(role(RoleKind.MAIN, 0), role(RoleKind.MAIN, 1))
    val s = suggestWoods(request(roles = two, weights = emptyMap())).first()
    assertTrue(s.reason.startsWith("No touching woods"), s.reason)
  }

  @Test
  fun pagesNeverContainMirroredPairs() {
    val two = listOf(role(RoleKind.CONTRAST, 0), role(RoleKind.CONTRAST, 1))
    val r = request(roles = two, weights = mapOf((0 to 1) to 1.0), mode = GrainMode.END_GRAIN)
    val seen = HashSet<Set<String>>()
    for (s in pages(r, 6)) assertTrue(seen.add(s.woods.toSet()), "mirrored ${s.woods}")
    // Stripes: the two main roles are interchangeable, the accent is not.
    val stripes = pages(request(), 4).map { listOf(setOf(it.woods[0], it.woods[1]), it.woods[2]) }
    assertEquals(stripes.size, stripes.toSet().size)
  }

  @Test
  fun farApartSaturatedRankedBelowNeutralPlusAccent() {
    val purple = lab("purpleheart")
    val yellow = lab("yellowheart")
    assertTrue(purple.chroma >= 25 && yellow.chroma >= 25)
    val best = suggestWoods(request()).first()
    val far = suggestWoods(request(pins = mapOf(0 to "purpleheart", 1 to "yellowheart"))).first()
    val good =
      suggestWoods(
          request(pins = mapOf(0 to "black-walnut", 1 to "hard-maple", 2 to "african-padauk")),
        )
        .first()
    assertTrue(far.harmony < good.harmony, "far ${far.harmony} good ${good.harmony}")
    assertTrue(far.score < good.score, "far ${far.score} good ${good.score}")
    assertTrue(best.harmony == 1.0 || best.woods.count { lab(it).chroma >= 25 } <= 1)
    assertTrue(!(best.woods.contains("purpleheart") && best.woods.contains("yellowheart")))
  }

  @Test
  fun accentMaySaturateWithoutCost() {
    val s =
      suggestWoods(
          request(pins = mapOf(0 to "black-walnut", 1 to "hard-maple", 2 to "african-padauk")),
        )
        .first()
    assertEquals(1.0, s.harmony, 1e-9)
    assertTrue(s.reason.endsWith("neutral woods with an African Padauk accent"), s.reason)
  }

  @Test
  fun fourDistinctSuggestions() {
    val all = suggestWoods(request())
    assertEquals(4, all.size)
    val need = (stripeRoles.size + 1) / 2
    for (i in all.indices) for (j in 0 until i) {
      val differing = all[i].woods.indices.count { all[i].woods[it] != all[j].woods[it] }
      assertTrue(differing >= need, "${all[i].woods} vs ${all[j].woods}")
    }
  }

  @Test
  fun pagesDoNotRepeat() {
    val all = pages(request(), 4)
    assertTrue(all.size > SUGGESTIONS_PER_PAGE, "got ${all.map { it.woods }}")
    assertEquals(all.size, all.map { it.woods }.toSet().size)
    val scores = all.map { it.score }
    assertEquals(scores.sortedDescending(), scores)
  }

  @Test
  fun resultsAreDeterministic() {
    assertEquals(suggestWoods(request()), suggestWoods(request()))
    val four =
      listOf(
        role(RoleKind.MAIN, 0),
        role(RoleKind.MAIN, 1),
        role(RoleKind.MAIN, 2),
        role(RoleKind.MAIN, 3),
      )
    val weights = mapOf((0 to 1) to 0.3, (1 to 2) to 0.3, (2 to 3) to 0.3, (0 to 3) to 0.1)
    val r = request(roles = four, weights = weights)
    val first = suggestWoods(r)
    assertEquals(first, suggestWoods(r))
    assertTrue(first.isNotEmpty())
    for (s in first) assertEquals(4, s.woods.size)
  }

  @Test
  fun lowContrastIsFlaggedWhenNothingPasses() {
    val two = listOf(role(RoleKind.MAIN, 0), role(RoleKind.MAIN, 1))
    val s =
      suggestWoods(
          request(
            roles = two,
            weights = mapOf((0 to 1) to 1.0),
            pins = mapOf(0 to "hard-maple", 1 to "yellow-birch"),
          ),
        )
        .first()
    assertTrue(s.lowContrast)
    assertTrue(s.clarity < 20.0)
    assertTrue(s.reason.startsWith("Low contrast"), s.reason)
  }

  @Test
  fun impossiblePinsReturnBestEffort() {
    val two = listOf(role(RoleKind.MAIN, 0), role(RoleKind.MAIN, 1))
    val r =
      request(
        roles = two,
        weights = mapOf((0 to 1) to 1.0),
        pins = mapOf(0 to "hard-maple", 1 to "hard-maple"),
      )
    val all = suggestWoods(r)
    assertEquals(1, all.size)
    assertEquals(listOf("hard-maple", "hard-maple"), all.single().woods)
    assertTrue(all.single().lowContrast)
    assertEquals(emptyList(), suggestWoods(r.copy(page = 1)))
  }

  @Test
  fun identicalColoursNeverTouch() {
    val twin = species("hard-maple").copy(id = "twin-maple", name = "Twin Maple", custom = true)
    val withTwin = Woods(listOf(twin))
    val two = listOf(role(RoleKind.MAIN, 0), role(RoleKind.MAIN, 1))
    // The touch is below the significance cut-off, so only the identical-colour rule can stop it.
    val r =
      request(
        roles = two,
        weights = mapOf((0 to 1) to 0.01),
        pins = mapOf(0 to "hard-maple"),
        woods = withTwin,
      )
    val all = pages(r, 4)
    assertTrue(all.isNotEmpty())
    for (s in all) assertTrue(
      s.woods[1] != "twin-maple" && s.woods[1] != "hard-maple",
      "${s.woods}",
    )
  }

  @Test
  fun woodsMayRepeatWhenRolesDoNotTouch() {
    val two = listOf(role(RoleKind.MAIN, 0), role(RoleKind.MAIN, 1))
    val r = request(roles = two, weights = emptyMap(), pins = mapOf(0 to "hard-maple"))
    assertTrue(pages(r, 6).any { it.woods[1] == "hard-maple" })
  }

  @Test
  fun agingNoteComesFromCatalogNotes() {
    val s = suggestWoods(request(pins = mapOf(0 to "american-cherry"))).first()
    val note = assertNotNull(s.agingNote)
    assertTrue(note.contains("Darkens"), note)
    val plain =
      suggestWoods(request(pins = mapOf(0 to "black-walnut", 1 to "hard-maple", 2 to "hickory")))
        .first()
    assertNull(plain.agingNote)
  }

  private fun exampleACompiled(
    design: BoardDesign,
  ): Pair<List<WoodRole>, Map<Pair<Int, Int>, Double>> {
    val r = DesignCompiler.compile(design, woods, ShopProfile(), Examples.fmt)
    assertTrue(r is CompileResult.Ok)
    return r.compiled.build.roles to touchWeights(r.compiled.layout)
  }

  /**
   * Hand check, end grain, Recommended woods only (the others are Caution or Not suitable). The one
   * touching pair needs the widest L* gap, and scores tie at 1.0 once the gap passes 40, so the
   * uncapped gap orders them. First: walnut's oiled #4E3322 is L* 24.01 and hard maple's #D9B87F is
   * L* 76.42, a gap of 52.4; both are neutrals (C* 18.6, 33.6, hues inside 30 to 95 degrees), so
   * harmony is 1. Second: maple with purpleheart (#5A2F59, L* 26.5, a gap of 49.9; purpleheart is
   * the one saturated wood, so no cost), then walnut with yellowheart (L* 69.4, gap 45.4) and
   * walnut with yellow birch (L* 65.7, gap 41.7). A swapped pair is the same board, so no pair
   * appears twice. Cherry and padauk are Recommended but fall behind: cherry (L* 49.8) is only 25.8
   * from walnut, and padauk (L* 36.0) 12.0.
   */
  @Test
  fun rankingPinnedForCatalog() {
    val (roles, weights) = exampleACompiled(Examples.a)
    val top =
      suggestWoods(request(roles = roles, weights = weights, mode = GrainMode.END_GRAIN)).map {
        it.woods
      }
    assertEquals(PINNED_TOP_FOUR, top)
  }

  private companion object {
    val PINNED_TOP_FOUR: List<List<String>> =
      listOf(
        listOf("black-walnut", "hard-maple"),
        listOf("hard-maple", "purpleheart"),
        listOf("black-walnut", "yellowheart"),
        listOf("black-walnut", "yellow-birch"),
      )
  }
}
