package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.units.sum
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val WALNUT = "black-walnut"

private fun sixteenths(n: Int) = Length.inches(0, n, 16)

private val GREEDY_ONLY = SearchBudget(amounts = 0, table = 0, all = 0, pairs = 0, each = 0)

/** Which of the layouts that fit is taken: the rules one by one, then the search against others. */
class BestLayoutTest {
  private val profile = ShopProfile()

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  /** A face-grain strip: [thick] comes from the board's thickness, and it rips [wide]. */
  private fun strip(id: Int, wide: Length, thick: Length, length: Length) =
    StripNeed(id, WALNUT, wide, thick, length, PartOrientation.FLAT, listOf("1"))

  private fun board(label: Int, t: Length, w: Length, l: Length) =
    PlanExamples.piece(
      "p$label",
      PieceLabel("WAL", listOf(label)),
      WALNUT,
      PlanExamples.surfaced(t, w, l),
    )

  /** For each piece used, the strips in each of its sections. */
  private fun LumberPlan.cuts() = pieces.associate { p ->
    p.piece.label.toString() to p.sections.map { s -> s.strips.map { it.stripId } }
  }

  /** The plan, having checked that it can be cut and that no other is better. */
  private fun best(
    strips: List<StripNeed>,
    vararg pieces: StockPiece,
    shop: ShopProfile = profile,
  ): Map<String, List<List<Int>>> {
    val found = searchLumber(strips, pieces.toList(), shop)
    assertTrue(found.exhaustive)
    assertCanBeCut(found.plan, pieces.toList(), shop)
    return found.plan.cuts()
  }

  /** The widest first puts both 4" strips in one section, and then the last 3" one fits nowhere. */
  @Test
  fun rule1MoreStripsArePlaced() {
    val widths = listOf(4, 4, 3, 3, 3, 3)
    val strips = widths.mapIndexed { i, w -> strip(i, inch(w), inch(1), inch(20)) }
    val piece = board(1, inch(1), inch(10, 1, 4), inch(40, 1, 8))
    val greedy = searchLumber(strips, listOf(piece), profile, GREEDY_ONLY)
    assertEquals(listOf(5), greedy.plan.unplaced.map { it.id })
    assertEquals(mapOf("WAL 1" to listOf(listOf(0, 2, 3), listOf(1, 4, 5))), best(strips, piece))
  }

  /**
   * WAL 1 is shorter, but uses up all of its 2 × 3 × 24 but 2 × 7/8 × 20. WAL 2 leaves an end and
   * an edge worth keeping, and uses up 1 × (2-1/8 × 20 + 8 × 1/8).
   */
  @Test
  fun rule2LessWoodIsUsedUp() {
    val strips = listOf(strip(0, inch(2), inch(1), inch(20)))
    val thick = board(1, inch(2), inch(3), inch(24))
    val thin = board(2, inch(1), inch(8), inch(60))
    assertEquals(mapOf("WAL 2" to listOf(listOf(0))), best(strips, thick, thin))
  }

  /**
   * From the 4/4, all of 1 × 5-1/2 × 30 but 1/2 × 3-9/16 × 23 goes: 124 cubic inches, 7" of the end
   * among it. From the 6/4, 1-1/2 × 11 × 23-1/8 less 1/2 × 9-1/16 × 23 goes, 277 cubic inches,
   * nearly all of it planed off to leave 1/2".
   */
  @Test
  fun rule2CountsWhatIsPlanedOffAnOffcut() {
    val half =
      StripNeed(
        0,
        WALNUT,
        inch(0, 1, 2),
        inch(1, 9, 16),
        inch(23),
        PartOrientation.EDGE_ON,
        listOf("1"),
      )
    fun rough(label: Int, n: Nominal, w: Length, l: Length) =
      board(label, inch(1), w, l).copy(size = PlanExamples.rough(n, w, l))
    val wide = rough(1, Nominal.SIX_QUARTER, inch(11), inch(96))
    val short = rough(2, Nominal.FOUR_QUARTER, inch(5, 1, 2), inch(30))
    assertEquals(mapOf("WAL 2" to listOf(listOf(0))), best(listOf(half), wide, short))
  }

  /**
   * One section or two, where a shop's 4/4 is 1-1/2" once surfaced. Two would only be less wood
   * used up if the second one's offcut counted for more than the board it came from.
   */
  @Test
  fun rule2DoesNotChopUpABoardThatIsThickerThanItsName() {
    val shop =
      profile.copy(
        surfacedThickness = profile.surfacedThickness + (Nominal.FOUR_QUARTER to inch(1, 1, 2)),
        roughEdgeAllowance = Length.ZERO,
      )
    val strips = List(2) { strip(it, inch(1), inch(1, 1, 2), inch(20)) }
    val piece =
      board(1, inch(1), inch(8), inch(60))
        .copy(size = PlanExamples.rough(Nominal.FOUR_QUARTER, inch(8), inch(60)))
    assertEquals(mapOf("WAL 1" to listOf(listOf(0, 1))), best(strips, piece, shop = shop))
  }

  /** Either way the strips, a kerf beside each and one 4" long after each section are used up. */
  @Test
  fun rule3FewerPiecesAreCutInto() {
    val strips = List(2) { strip(it, inch(2), inch(1), inch(20)) }
    val both = board(3, inch(1), inch(4), inch(80))
    val one = board(1, inch(1), inch(4), inch(39))
    val other = board(2, inch(1), inch(4), inch(39))
    assertEquals(mapOf("WAL 3" to listOf(listOf(0), listOf(1))), best(strips, one, other, both))
  }

  @Test
  fun rule3ShorterAndThenNarrowerPiecesAreCutInto() {
    val strips = listOf(strip(0, inch(2), inch(1), inch(20)))
    val long = board(1, inch(1), inch(4), inch(60))
    val wide = board(2, inch(1), inch(4, 1, 16), inch(40))
    val narrow = board(3, inch(1), inch(4), inch(40))
    assertEquals(setOf("WAL 3"), best(strips, long, narrow).keys)
    // The crosscut takes a little more from a wider board, so a saw without a kerf makes it a tie.
    val shop = profile.copy(kerf = Length.ZERO)
    assertEquals(setOf("WAL 3"), best(strips, wide, narrow, shop = shop).keys)
  }

  /** A shop that keeps nothing under 24" has no leftover either way. */
  @Test
  fun rule4FewerCrosscutsComeBeforeLessPlaning() {
    val shop = profile.copy(shortestWorthKeeping = inch(24))
    val strips =
      listOf(
        strip(0, inch(2), inch(1), inch(20)),
        strip(1, inch(2), inch(0, 3, 4), inch(20)),
      )
    val piece = board(1, inch(1), inch(6), inch(43))
    assertEquals(mapOf("WAL 1" to listOf(listOf(0, 1))), best(strips, piece, shop = shop))
  }

  /**
   * The owner's strips, of which 0 and 1 are 1/2" and the others 9/16", on a board 3/4" wider than
   * theirs. Strip 0 beside two others is planed again; beside strip 1 it isn't, and the offcuts
   * come to the same: 15/16 + 4-5/16 = 2-5/8 + 2-5/8.
   */
  @Test
  fun rule5FewerStripsArePlanedAgain() {
    val rules = LeftoverRules(profile)
    val owners = PlanExamples.wal8.pieces.single()
    val piece = owners.piece.copy(size = owners.piece.size.copy(width = inch(6, 1, 4)))
    val before = rules.score(piece.size, owners.sections)
    val after =
      scoreOf(searchLumber(PlanExamples.wal8.strips, listOf(piece), profile).plan, profile)
    assertEquals(before.woodUsed, after.woodUsed)
    assertEquals(before.crosscuts, after.crosscuts)
    assertEquals(1 to 0, before.planedAgain to after.planedAgain)
    assertEquals(wal8AsItIsCut, best(PlanExamples.wal8.strips, piece))
  }

  /** On the owner's own board the full sections leave slivers, so the two 1-7/8" offcuts win. */
  @Test
  fun theOwnersBoardHasItsHalfInchStripsSideBySide() {
    val piece = PlanExamples.wal8.pieces.single().piece
    assertEquals(wal8AsItIsCut, best(PlanExamples.wal8.strips, piece))
  }

  private val wal8AsItIsCut =
    mapOf("WAL 8" to listOf(listOf(20, 21, 22), listOf(23, 24, 25), listOf(26, 27), listOf(0, 1)))

  /**
   * Example W, with WAL 9 wide enough that a small strip, 1-1/2", leaves 3/4" of it. That is worth
   * planing two strips again for. A hair less isn't, and then it gives the large one, strip 0.
   */
  @Test
  fun anOffcutIsSavedFromThreeQuartersOfAnInchWide() {
    val strips = stripsFor(Examples.a).filter { it.woodId == WALNUT }
    fun fromNine(width: Length): LumberPlan {
      val nine = PlanExamples.wal9.copy(size = PlanExamples.wal9.size.copy(width = width))
      val pieces = listOf(nine, PlanExamples.wal14)
      assertTrue(searchLumber(strips, pieces, profile).exhaustive)
      return planLumber(strips, pieces, profile)
    }
    fun LumberPlan.score() = scoreOf(this, profile)
    val large = strips.maxWith(compareBy { it.width.nanometres * it.height.nanometres }).id
    val wide = fromNine(inch(2, 3, 8))
    assertFalse(wide.pieces[0].sections.single().strips.single().stripId == large)
    assertEquals(2, wide.score().planedAgain)
    val narrower = fromNine(inch(2, 3, 8) - Length(1))
    assertEquals(large, narrower.pieces[0].sections.single().strips.single().stripId)
    assertEquals(0, narrower.score().planedAgain)
  }

  /**
   * Longest first puts a 1" and a 3/4" strip on each board, so each has the planer set twice. That
   * is also so in a shop that keeps no end, where the later strips are cut from waste.
   */
  @Test
  fun rule5ThenThePlanerIsSetLessOften() {
    val lengths = listOf(30 to inch(1), 24 to inch(0, 3, 4), 23 to inch(1), 21 to inch(0, 3, 4))
    val strips = lengths.mapIndexed { i, (l, thick) -> strip(i, inch(2), thick, inch(l)) }
    val pieces = Array(2) { board(it + 1, inch(1, 1, 4), inch(2), inch(55)) }
    for (shop in listOf(profile, profile.copy(shortestWorthKeeping = inch(60)))) {
      assertEquals(
        mapOf("WAL 1" to listOf(listOf(0), listOf(2)), "WAL 2" to listOf(listOf(1), listOf(3))),
        best(strips, *pieces, shop = shop),
      )
    }
  }

  /**
   * The offcuts come to 6-1/2" wide however the four are shared out. Widest first leaves 1-3/4" and
   * 4-3/4"; the 4" strip on its own leaves 4-7/8", and the others 1-5/8". A 3" strip on its own
   * would leave more, but the 5/8" beside the others is too narrow to save.
   */
  @Test
  fun rule6TheLargestLeftoverIsLarger() {
    val widths = listOf(1, 3, 4, 3)
    val strips = widths.mapIndexed { i, w -> strip(i, inch(w), inch(1), inch(12)) }
    assertEquals(
      mapOf("WAL 1" to listOf(listOf(1, 3, 0), listOf(2))),
      best(strips, board(1, inch(1), inch(9), inch(30))),
    )
  }

  @Test
  fun rule7TheFirstLabelIsTakenOfEqualBoards() {
    val strips = List(3) { strip(it, inch(2), inch(1), inch(20)) }
    val pieces = listOf(14, 3, 9).map { board(it, inch(1), inch(3), inch(24)) }
    assertEquals(
      mapOf("WAL 3" to listOf(listOf(0)), "WAL 9" to listOf(listOf(1))),
      best(strips.take(2), *pieces.toTypedArray()),
    )
  }

  /** Strips of up to three sizes, and lumber among which some is too small for them. */
  private class Case(
    random: Random,
    strips: Int,
    pieces: Int,
    orientation: PartOrientation? = null,
  ) {
    val pieces =
      List(pieces) { n ->
        val width = sixteenths(random.nextInt(16, 128))
        val length = Length.inches(random.nextInt(12, 70))
        val size =
          if (random.nextBoolean())
            PlanExamples.rough(Nominal.entries.random(random), width, length)
          else PlanExamples.surfaced(sixteenths(random.nextInt(8, 32)), width, length)
        PlanExamples.piece("r$n", PieceLabel("WAL", listOf(n + 1)), WALNUT, size)
      }
    val strips: List<StripNeed>

    init {
      val sizes =
        List(random.nextInt(1, 4)) {
          StripNeed(
            0,
            WALNUT,
            sixteenths(random.nextInt(4, 28)),
            sixteenths(random.nextInt(4, 40)),
            Length.inches(listOf(12, 14, 20, 23, 30).random(random)),
            orientation ?: PartOrientation.entries.random(random),
            listOf("1"),
          )
        }
      this.strips = List(strips) { sizes.random(random).copy(id = it) }
    }
  }

  /** A shop with its own saw, jointer and planer, some of which make a board thicker than named. */
  private fun shop(random: Random): ShopProfile {
    fun inches(vararg sixtyFourths: Int) = Length.inches(0, sixtyFourths.random(random), 64)
    return profile.copy(
      kerf = inches(0, 0, 4, 6, 8),
      shortestWorthKeeping = Length.inches(listOf(6, 12, 20).random(random)),
      roughEdgeAllowance = inches(0, 16, 32),
      surfacedThickness =
        mapOf(
          Nominal.FOUR_QUARTER to inches(52, 80),
          Nominal.FIVE_QUARTER to inches(68, 88),
          Nominal.SIX_QUARTER to inches(84, 104),
          Nominal.EIGHT_QUARTER to inches(112, 144),
        ),
    )
  }

  /** By the table, and by going through the layouts, which many sizes of strip need. */
  @Test
  fun noLayoutIsBetterWhereAllWereTried() {
    var improved = 0
    for (seed in 1..SMALL_CASES) {
      val random = Random(seed)
      val case = Case(random, strips = random.nextInt(1, 5), pieces = random.nextInt(1, 4))
      val shop = shop(random)
      val best = bruteForce(case.strips, case.pieces, shop)
      for (budget in listOf(QUICK, QUICK.copy(amounts = 0))) {
        val found = searchLumber(case.strips, case.pieces, shop, budget)
        assertCanBeCut(found.plan, case.pieces, shop)
        assertTrue(found.exhaustive, "seed $seed")
        assertEquals(best, rulesOf(found.plan, shop), "seed $seed, $budget")
      }
      val greedy = searchLumber(case.strips, case.pieces, shop, GREEDY_ONLY)
      if (rulesOf(greedy.plan, shop) != best) improved++
    }
    assertTrue(improved > SMALL_CASES / 10, "only $improved were better than greedy")
  }

  /** Strips from 1/32" wide, on boards that some of them nearly fill. */
  private fun thinCase(random: Random, kerf: Length): Pair<List<StripNeed>, List<StockPiece>> {
    val lengths = List(2) { inch(random.nextInt(12, 24)) }
    val strips =
      List(random.nextInt(2, 6)) {
        val wide = Length.inches(0, listOf(1, 1, 2, 3, 20, 41).random(random), 32)
        strip(it, wide, Length.inches(0, random.nextInt(8, 11), 16), lengths.random(random))
      }
    val pieces =
      List(random.nextInt(1, 3)) { n ->
        val beside = strips.shuffled(random).take(random.nextInt(1, strips.size + 1))
        val width = beside.map { it.width + kerf }.sum() + Length.inches(0, random.nextInt(3), 32)
        val length = lengths.random(random) * random.nextInt(1, 3) + inch(random.nextInt(2))
        board(n + 1, Length.inches(0, 11, 16), maxOf(width, inch(1)), length)
      }
    return strips to pieces
  }

  /**
   * A thin strip can be cut from what is too narrow to be a leftover at all, so that wood isn't
   * used up until every strip is placed.
   */
  @Test
  fun thinStripsComeOutOfWhatIsTooNarrowToKeep() {
    for (seed in 1..THIN_CASES) {
      val random = Random(seed)
      val shop = shop(random)
      val (strips, pieces) = thinCase(random, shop.kerf)
      val best = bruteForce(strips, pieces, shop)
      for (budget in listOf(QUICK, QUICK.copy(amounts = 0), GREEDY_ONLY.copy(all = 4_000))) {
        val found = searchLumber(strips, pieces, shop, budget)
        assertCanBeCut(found.plan, pieces, shop)
        assertTrue(found.exhaustive, "seed $seed")
        assertEquals(best, rulesOf(found.plan, shop), "seed $seed, $budget")
      }
    }
  }

  /**
   * Strips that may lie either way can take as much of a board at different thicknesses. In these
   * cases the better of two such sections isn't the one that looks better by itself.
   */
  @Test
  fun theTableKeepsWhatMayStillTurnOutBetter() {
    for (seed in listOf(41, 741, 963, 1740, 5436)) {
      val random = Random(seed)
      val strips = random.nextInt(2, 8)
      val case = Case(random, strips, pieces = random.nextInt(1, 4), PartOrientation.CHEAPEST)
      val shop = shop(random)
      val found = searchLumber(case.strips, case.pieces, shop, QUICK.copy(pairs = 0))
      assertCanBeCut(found.plan, case.pieces, shop)
      val best = bruteForce(case.strips, case.pieces, shop)
      assertEquals(best, rulesOf(found.plan, shop), "seed $seed")
    }
  }

  @Test
  fun aSearchThatRanOutDoesNotClaimTheBest() {
    val case = Case(Random(1), strips = 8, pieces = 3)
    for (steps in listOf(1, 20)) {
      val found = searchLumber(case.strips, case.pieces, profile, GREEDY_ONLY.copy(1_000, steps))
      assertFalse(found.exhaustive, "$steps steps")
    }
  }

  /** As most designs are: up to 16 strips of two sizes, from a few boards of the same wood. */
  @Test
  fun theBestLayoutOfAnOrdinaryBoardIsFound() {
    for (seed in 1..ORDINARY_CASES) {
      val random = Random(seed)
      val widths = listOf(random.nextInt(4, 9), random.nextInt(9, 13))
      val high = random.nextInt(20, 30)
      val strips =
        List(random.nextInt(10, 17)) {
          val wide = Length.inches(0, widths[if (it < 4) 0 else 1], 16)
          strip(it, wide, Length.inches(0, high, 16), inch(20))
            .copy(orientation = PartOrientation.EDGE_ON)
        }
      val pieces =
        List(random.nextInt(2, 6)) {
          val wide = Length.inches(0, high * random.nextInt(2, 5) + random.nextInt(6, 26), 16)
          val size = PlanExamples.rough(Nominal.FOUR_QUARTER, wide, inch(random.nextInt(24, 90)))
          board(it + 1, inch(1), inch(1), inch(1)).copy(size = size)
        }
      val found = searchLumber(strips, pieces, profile)
      assertCanBeCut(found.plan, pieces, profile)
      assertTrue(found.exhaustive, "seed $seed")
      val longer = QUICK.copy(amounts = 0, all = 40_000)
      val other = searchLumber(strips, pieces, profile, longer)
      val better =
        FIRST_DIFFERENCE.compare(rulesOf(other.plan, profile), rulesOf(found.plan, profile))
      if (other.exhaustive) assertEquals(0, better, "seed $seed")
      assertTrue(better >= 0, "seed $seed")
    }
  }

  /** Every size more multiplies the ways to share the strips out between the pieces. */
  @Test
  fun theBestLayoutOfFiveOrSixSizesIsFoundToo() {
    for (seed in 1..SIZES_CASES) {
      val random = Random(seed)
      val sizes = List(random.nextInt(5, 7)) { Length.inches(0, random.nextInt(16, 56), 32) }
      val way = if (sizes.size == 5) PartOrientation.CHEAPEST else PartOrientation.EDGE_ON
      val strips =
        List(16) {
          strip(it, sizes[it % sizes.size], sixteenths(25), inch(20)).copy(orientation = way)
        }
      val pieces = Case(random, strips = 1, pieces = 5).pieces
      val found = searchLumber(strips, pieces, profile)
      assertCanBeCut(found.plan, pieces, profile)
      assertTrue(found.exhaustive, "seed $seed")
    }
  }

  /** So that the steps bound the time: with a large rack, most sections are only looked at. */
  @Test
  fun lookingAtSectionsTakesSteps() {
    val sizes = List(6) { Length.inches(0, 9 + 3 * it, 32) }
    val strips =
      List(9) {
        strip(it, sizes[it % 6], sixteenths(13), inch(20))
          .copy(orientation = PartOrientation.CHEAPEST)
      }
    val pieces = Case(Random(1), strips = 1, pieces = 200).pieces
    val budget = QUICK.copy(table = LOOKS)
    assertFalse(searchLumber(strips, pieces, profile, budget).exhaustive)
  }

  /** So that the steps bound the time of a board of many woods as well. */
  @Test
  fun theWoodsOfABoardShareTheStepsOfTheTable() {
    val case = Case(Random(3), strips = 8, pieces = 5)
    fun of(wood: String) =
      case.strips.map { it.copy(id = it.id + wood.length * 100, woodId = wood) } to
        case.pieces.map { it.copy(id = it.id + wood, woodId = wood) }
    val (strips, pieces) = of(WALNUT)
    val (otherStrips, otherPieces) = of("oak")
    fun proven(s: List<StripNeed>, p: List<StockPiece>, steps: Int) =
      searchLumber(s, p, profile, GREEDY_ONLY.copy(amounts = 5_000, table = steps)).exhaustive
    val enough = generateSequence(1) { it * 5 / 4 + 1 }.first { proven(strips, pieces, it) }
    assertTrue(proven(otherStrips, otherPieces, enough))
    assertFalse(proven(strips + otherStrips, pieces + otherPieces, enough))
  }

  @Test
  fun aSearchStopsWhenItsResultIsNoLongerWanted() {
    class Stopped : Exception()
    val strips = List(10) { strip(it, sixteenths(16 + it), sixteenths(12 + it), inch(20)) }
    val pieces = List(20) { board(it + 1, inch(2), sixteenths(60 + it), inch(70)) }
    var calls = 0
    assertFailsWith<Stopped> {
      planLumber(strips, pieces, profile) { if (++calls == 50) throw Stopped() }
    }
    assertEquals(50, calls)
  }

  /** What the owner is shown of a long search: each piece, of every wood, as it is tried. */
  @Test
  fun aSearchTellsOfEveryPieceItTries() {
    val hard = REAL_CASES.single { "$it" == "edge 16 widths of walnut, mixed" }
    val oak = "red-oak"
    val strips = hard.strips + hard.strips.map { it.copy(id = it.id + 100, woodId = oak) }
    val pieces = hard.pieces + hard.pieces.map { it.copy(id = "${it.id} too", woodId = oak) }
    fun tried(budget: SearchBudget) =
      mutableListOf<String>().also { ids ->
        searchLumber(strips, pieces, hard.shop, budget, PlanWatch({ ids += it.id }, {}))
      }
    val useful = pieces.filter { p ->
      strips.any { it.woodId == p.woodId && it.fits(p.size.usable(hard.shop)) }
    }
    assertTrue(useful.size < pieces.size, "some are of no use")

    val quick = tried(QUICK)
    val all = tried(QUICK.copy(longer = 400_000, group = 400_000))

    assertEquals(useful.map { it.id }.toSet(), quick.toSet())
    assertEquals(quick, all.take(quick.size))
    val longer = all.drop(quick.size)
    assertEquals(useful.map { it.id }.toSet(), longer.toSet())
    val changes = longer.zipWithNext().count { (a, b) -> a != b }
    assertTrue(changes > longer.size / 2, "$changes changes in ${longer.size}")
  }

  /** Equal pieces are cut alike, so the table works that out once, but it tries each of them. */
  @Test
  fun theTableTellsOfPiecesOfOneSizeToo() {
    val strips = List(4) { strip(it, inch(2), inch(1), inch(20)) }
    val pieces = List(3) { board(it + 1, inch(2), inch(5), inch(30)) }
    val tried = mutableListOf<String>()
    val tableOnly = QUICK.copy(all = 0, pairs = 0)

    searchLumber(strips, pieces, profile, tableOnly, PlanWatch({ tried += it.id }, {}))

    // First how to cut a piece of their size, then each piece.
    assertEquals(listOf(pieces[0].id) + pieces.map { it.id }, tried)
  }

  /** A mistyped size in a file still loads, and its area alone is more than a `Long` holds. */
  @Test
  fun aNonsensePieceIsPlannedLikeAnyOther() {
    val strips = List(2) { strip(it, inch(2), inch(1), inch(20)) }
    val huge = Length(Long.MAX_VALUE / 2)
    val nonsense = board(1, inch(1), huge, huge)
    val thick = board(2, huge, huge, huge)
    val right = board(3, inch(1), inch(4, 1, 8), inch(20))
    assertEquals(mapOf("WAL 3" to listOf(listOf(0, 1))), best(strips, nonsense, thick, right))
    assertEquals(setOf("WAL 1"), best(strips, nonsense, thick).keys)
    val long = board(4, inch(1), inch(4, 1, 8), huge)
    assertEquals(setOf("WAL 3"), best(strips, right, long).keys)
    assertEquals(setOf("WAL 4"), best(strips, long, nonsense).keys)
  }

  @Test
  fun aLargeSearchIsNeverWorseThanGreedyAndRepeatsInAnyOrder() {
    var cutShort = 0
    var improved = 0
    for (seed in 1..LARGE_CASES) {
      val random = Random(seed)
      val case = Case(random, strips = random.nextInt(8, 40), pieces = random.nextInt(4, 60))
      // Few boards are too much for the table, so half of these do without it.
      val budget = if (seed % 2 == 0) QUICK else QUICK.copy(amounts = 0)
      val found = searchLumber(case.strips, case.pieces, profile, budget)
      assertCanBeCut(found.plan, case.pieces, profile)
      val greedy = searchLumber(case.strips, case.pieces, profile, GREEDY_ONLY).plan
      assertCanBeCut(greedy, case.pieces, profile)
      val better = BEST_LAYOUT_FIRST.compare(scoreOf(greedy, profile), scoreOf(found.plan, profile))
      assertTrue(better >= 0, "seed $seed is worse than greedy")
      val strips = case.strips.shuffled(random)
      val again = searchLumber(strips, case.pieces.shuffled(random), profile, budget).plan
      assertEquals(found.plan.pieces, again.pieces, "seed $seed")
      assertEquals(found.plan.unplaced, again.unplaced, "seed $seed")
      if (better > 0) improved++
      if (!found.exhaustive) cutShort++
    }
    assertTrue(improved > LARGE_CASES / 2, "only $improved were better than greedy")
    assertTrue(cutShort > 0, "every search was exhaustive, so moving between pieces is untested")
  }

  /** With no steps to try every layout in, only swapping strips between pieces can find it. */
  @Test
  fun twoPiecesAtATimeFindsALayoutWhenThereAreTooManyToTry() {
    val some = Case(Random(5), strips = 30, pieces = 20)
    fun score(budget: SearchBudget) =
      scoreOf(searchLumber(some.strips, some.pieces, profile, budget).plan, profile)
    val moved = score(SearchBudget(amounts = 0, table = 0, all = 0, pairs = 8_000, each = 400))
    assertTrue(BEST_LAYOUT_FIRST.compare(moved, score(GREEDY_ONLY)) < 0)
  }

  /** Each of two hard woods gets its share of the longer search, or the second would get none. */
  @Test
  fun theWoodsOfABoardShareTheStepsOfTheLongerSearch() {
    val hard = REAL_CASES.single { "$it" == "edge 16 widths of walnut, mixed" }
    val oak = "red-oak"
    val strips = hard.strips + hard.strips.map { it.copy(id = it.id + 100, woodId = oak) }
    val pieces = hard.pieces + hard.pieces.map { it.copy(id = "${it.id} too", woodId = oak) }
    fun scores(budget: SearchBudget): List<LayoutScore> {
      val plan = searchLumber(strips, pieces, hard.shop, budget).plan
      return plan.woods().map { scoreOf(plan.of(it), hard.shop) }
    }
    val quick = scores(QUICK)
    val longer = scores(QUICK.copy(longer = 400_000, group = 400_000))
    assertEquals(2, longer.size)
    for ((better, before) in longer.zip(quick)) {
      assertTrue(BEST_LAYOUT_FIRST.compare(better, before) < 0)
    }
  }

  /** With hundreds of strips that nothing has room for, the steps would all go to the first few. */
  @Test
  fun stripsOfOneSizeThatFindNoPlaceAreLaidOutAfreshOnce() {
    val board = listOf(board(1, inch(1), inch(4, 1, 8), inch(20)))
    fun tried(count: Int): Int {
      val strips = List(count) { strip(it, inch(2), inch(1), inch(20)) }
      var tried = 0
      fun plan(budget: SearchBudget) =
        searchLumber(strips, board, profile, budget, PlanWatch({ tried++ }, {})).plan
      plan(GREEDY_ONLY)
      val before = tried
      // Few enough amounts that first none of the others can join the two that have a place, and
      // then 27 can at a time.
      val plan = plan(GREEDY_ONLY.copy(amounts = 3, longer = 100_000, group = 100_000))
      assertEquals(count - 2, plan.unplaced.size)
      return tried - 2 * before
    }
    val few = tried(2 + 2 * 27)
    assertTrue(few > 0)
    assertEquals(few, tried(2 + 20 * 27))
  }

  /** As many strips as calls on the stack, were each tried. */
  @Test
  fun thousandsOfStripsArePlannedWithoutASearch() {
    val strips = List(3_000) { strip(it, inch(0, 1, 4), inch(0, 1, 4), inch(12)) }
    val pieces = List(3) { board(it + 1, inch(1), inch(24), inch(240)) }
    val found = searchLumber(strips, pieces, profile, QUICK.copy(amounts = 0))
    assertFalse(found.exhaustive)
    assertCanBeCut(found.plan, pieces, profile)
    assertEquals(emptyList(), found.plan.unplaced)
  }

  private companion object {
    const val SMALL_CASES = 300
    const val SIZES_CASES = 20
    const val LOOKS = 250_000
    const val THIN_CASES = 2_500
    const val ORDINARY_CASES = 40
    const val LARGE_CASES = 60
  }
}
