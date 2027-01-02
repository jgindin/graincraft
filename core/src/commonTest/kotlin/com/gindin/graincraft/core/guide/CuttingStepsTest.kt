package com.gindin.graincraft.core.guide

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.stock.LabelledLeftovers
import com.gindin.graincraft.core.stock.Leftovers
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.PieceLabel
import com.gindin.graincraft.core.stock.PlacedStrip
import com.gindin.graincraft.core.stock.PlanExamples
import com.gindin.graincraft.core.stock.PlanSection
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.RecordedCuts
import com.gindin.graincraft.core.stock.Removal
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.leftoversOf
import com.gindin.graincraft.core.stock.planLumber
import com.gindin.graincraft.core.stock.stripLetters
import com.gindin.graincraft.core.stock.stripsFor
import com.gindin.graincraft.core.stock.walnutOf
import com.gindin.graincraft.core.units.Length
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class CuttingStepsTest : CutPieces() {
  /** What [piece] leaves, in a rack of only the plan's pieces. */
  private fun LumberPlan.left(piece: StockPiece) =
    Rack(pieces.map { it.piece }).leftoversOf(of(piece), profile)

  private fun LumberPlan.steps(piece: StockPiece) =
    cuttingSteps(of(piece), strips, left(piece), profile, fmt)

  private fun LumberPlan.leaves(piece: StockPiece = only()) = leavesText(left(piece), fmt)

  /** The steps as they read, a line under a step indented. */
  private fun LumberPlan.texts(piece: StockPiece = only()): List<String> =
    steps(piece).flatMap { step -> listOf(step.text) + step.parts.map { "  $it" } }

  private fun check(label: String, left: String) =
    "Check that $label is still on the $left piece left over. Pencil it on again if your mark " +
      "was on a part you cut off."

  @Test
  fun oneSectionIsCutInThreeStepsThatNameItsStrips() {
    assertEquals(
      listOf(
        "Crosscut 23\" from one end.",
        "Joint one edge, and plane to 1/2\".",
        "Rip 2 strips 1-9/16\" wide: L and N.",
        "Pencil CHE 3.1 on the 7-3/8\" × 23\" offcut.",
        check("CHE 3", "73-3/8\""),
      ),
      PlanExamples.che3.texts(),
    )
  }

  @Test
  fun fourSectionsAreCutOneOperationAtATime() {
    assertEquals(
      listOf(
        "Crosscut 4 lengths of 23\" from one end: sections 1 to 4.",
        "Joint one edge of each section.",
        "Plane sections 1, 2 and 3 to 9/16\", and section 4 to 1/2\".",
        "Rip 3 strips 1-9/16\" wide from each of sections 1, 2 and 3:",
        "  Section 1: X, Y and Z",
        "  Section 2: AA, AB and AC",
        "  Section 3: AD, AE and A",
        "Rip 1 strip 1-9/16\" wide from section 4: B.",
        "Pencil WAL 8.1 on the 3-9/16\" × 23\" offcut from section 4.",
        "Plane strip A, from section 3, to 1/2\" thick.",
        check("WAL 8", "3\""),
      ),
      PlanExamples.wal8.texts(),
    )
    // The 3/16" left beside sections 1 to 3 is not worth keeping. Typed in with the rest before
    // section 4's offcut, it would get that one's label.
    val sliver = """9/16" × 3/16" × 23" (scrap)"""
    assertEquals(
      """Leaves 4/4 × 5-1/2" × 3" (WAL 8), 1/2" × 3-9/16" × 23" (WAL 8.1), """ +
        "$sliver, $sliver, and $sliver",
      PlanExamples.wal8.leaves(),
    )
  }

  @Test
  fun twoOffcutsAlikeAreLabelledInOneStep() {
    assertEquals(
      listOf(
        "Crosscut 2 lengths of 23\" from one end: sections 1 and 2.",
        "Joint one edge of each section.",
        "Plane each section to 1-5/8\".",
        "Rip 5 strips 1-1/2\" wide from each of sections 1 and 2:",
        "  Section 1: E, F, G, H and J",
        "  Section 2: K, L, N, P and Q",
        "Pencil MAP 3.1 and MAP 3.2 on the two 1-5/8\" × 23\" offcuts.",
        check("MAP 3", "35-1/4\""),
      ),
      PlanExamples.wideMap3.texts(),
    )
    assertEquals(
      """Leaves 8/4 × 10" × 35-1/4" (MAP 3), 1-5/8" × 1-5/8" × 23" (MAP 3.1), and """ +
        """1-5/8" × 1-5/8" × 23" (MAP 3.2)""",
      PlanExamples.wideMap3.leaves(),
    )
  }

  @Test
  fun exampleVSteps() {
    assertEquals(
      listOf(
        "Crosscut 2 lengths of 23\" from one end: sections 1 and 2.",
        "Joint one edge of each section.",
        "Plane section 1 to 1-5/8\", and section 2 to 1-9/16\".",
        "Rip 1 strip 1-9/16\" wide from section 1: A.",
        "Rip 3 strips 1-1/2\" wide from section 2: E, F and G.",
        "Pencil WAL 14.1 on the 4-5/16\" × 23\" offcut from section 1.",
        "Pencil WAL 14.2 on the 1-1/8\" × 23\" offcut from section 2.",
        check("WAL 14", "3-3/4\""),
      ),
      v.texts(PlanExamples.wal14),
    )
    assertEquals(
      """Leaves 8/4 × 6-1/4" × 3-3/4" (WAL 14), 1-5/8" × 4-5/16" × 23" (WAL 14.1), and """ +
        """1-9/16" × 1-1/8" × 23" (WAL 14.2)""",
      v.leaves(PlanExamples.wal14),
    )
  }

  @Test
  fun exampleWStepsAreTheDesigns() {
    assertEquals(
      listOf(
        "Crosscut 23\" from one end.",
        "Joint one edge, and plane to 1-9/16\".",
        "Rip 3 strips 1-1/2\" wide: E, F and G.",
        "Pencil WAL 14.1 on the 1-1/8\" × 23\" offcut.",
        check("WAL 14", "26-7/8\""),
      ),
      w.texts(PlanExamples.wal14),
    )
    assertEquals(
      """Leaves 8/4 × 6-1/4" × 26-7/8" (WAL 14), and 1-9/16" × 1-1/8" × 23" (WAL 14.1)""",
      w.leaves(PlanExamples.wal14),
    )
    assertEquals(
      listOf(
        "Crosscut 23\" from one end.",
        "Plane to 1-5/8\".",
        "Rip 1 strip 1-9/16\" wide: A.",
      ),
      w.texts(PlanExamples.wal9),
    )
    assertEquals(
      """Leaves 1-3/4" × 1-3/4" × 7/8" (scrap), and 1-5/8" × 1/16" × 23" (scrap)""",
      w.leaves(PlanExamples.wal9),
    )
  }

  @Test
  fun exampleXSteps() {
    val strips = List(2) { strip(it, inch(0, 3, 4), inch(1, 5, 16), inch(18)) }
    assertEquals(
      listOf(
        "Crosscut 18\" from one end.",
        "Joint one edge, and plane to 3/4\".",
        "Rip 2 strips 1-5/16\" wide: A and B.",
        "Pencil MAP 3.1 on the 7/8\" × 18\" offcut.",
        check("MAP 3", "1-7/8\""),
      ),
      plan(strips, PlanExamples.map3).texts(),
    )
  }

  @Test
  fun aSurfacedPieceAlreadyToSizeIsOnlyRippedToTheSixtyFourth() {
    val piece = maple(inch(0, 3, 4), inch(3), inch(18))
    val strips = listOf(strip(0, inch(0, 3, 4), inch(1, 17, 64), inch(18)))
    assertEquals(
      listOf(
        "Rip 1 strip 1-17/64\" wide: A.",
        "Pencil MAP 1.1 on the 1-5/8\" × 18\" offcut.",
      ),
      plan(strips, piece).texts(),
    )
  }

  @Test
  fun onlyTheSectionsThatNeedItArePlaned() {
    val piece = maple(inch(1), inch(2, 1, 2), inch(50))
    val strips =
      listOf(
        strip(0, inch(1), inch(2), inch(23)),
        strip(1, inch(0, 3, 4), inch(2), inch(23)),
      )
    val steps = plan(strips, piece).texts()
    assertEquals(listOf("Plane section 2 to 3/4\"."), steps.filter { "Plane" in it })
    assertTrue(steps.none { "Joint" in it })
  }

  @Test
  fun sectionsAllPlanedAlikeAreNotListed() {
    val piece = maple(inch(1), inch(2, 1, 2), inch(50))
    val strips = List(2) { strip(it, inch(0, 3, 4), inch(2), inch(23)) }
    assertEquals(
      listOf(
        "Crosscut 2 lengths of 23\" from one end: sections 1 and 2.",
        "Plane each section to 3/4\".",
        "Rip 1 strip 2\" wide from each of sections 1 and 2:",
        "  Section 1: A",
        "  Section 2: B",
        check("MAP 1", "3-3/4\""),
      ),
      plan(strips, piece).texts(),
    )
  }

  @Test
  fun eachLengthOfSectionIsACrosscutOfItsOwn() {
    val piece = maple(inch(0, 3, 4), inch(2), inch(80))
    val lengths = listOf(23, 18, 18, 12)
    val strips = lengths.mapIndexed { i, l -> strip(i, inch(0, 3, 4), inch(1, 1, 2), inch(l)) }
    assertEquals(
      listOf(
        "Crosscut 23\" from one end: section 1.",
        "Crosscut 2 lengths of 18\" from the same end: sections 2 and 3.",
        "Crosscut 12\" from the same end: section 4.",
      ),
      plan(strips, piece).texts().take(3),
    )
  }

  @Test
  fun sectionsWithAGapBetweenThemAreListedOneByOne() {
    val piece = maple(inch(1), inch(3), inch(80))
    val sections =
      List(6) { i ->
        val thickness = if (i == 2) inch(1) else inch(0, 3, 4)
        PlanSection(inch(12), listOf(PlacedStrip(i, thickness, inch(2))))
      }
    val placed = sections.flatMap { it.strips }
    val strips = placed.map { strip(it.stripId, it.thickness, it.rip, inch(12)) }
    val plan = LumberPlan(strips, listOf(PlannedPiece(piece, sections)), emptyList())
    assertEquals(
      listOf("Plane sections 1, 2, 4, 5 and 6 to 3/4\"."),
      plan.texts().filter { "Plane" in it },
    )
  }

  /** Cut in another order than their lengths', the sections would not be where they are drawn. */
  @Test
  fun equalLengthsApartFromEachOtherAreNotCutTogether() {
    val piece = maple(inch(0, 3, 4), inch(2), inch(80))
    val lengths = listOf(23, 18, 23)
    val strips = lengths.mapIndexed { i, l -> strip(i, inch(0, 3, 4), inch(1, 1, 2), inch(l)) }
    val sections = strips.map {
      PlanSection(it.length, listOf(PlacedStrip(it.id, it.width, it.height)))
    }
    val plan = LumberPlan(strips, listOf(PlannedPiece(piece, sections)), emptyList())
    assertEquals(
      listOf(
        "Crosscut 23\" from one end: section 1.",
        "Crosscut 18\" from the same end: section 2.",
        "Crosscut 23\" from the same end: section 3.",
        "Rip 1 strip 1-1/2\" wide from each of sections 1, 2 and 3:",
      ),
      plan.texts().take(4),
    )
  }

  @Test
  fun shorterStripsAreCutToLengthAfterRipping() {
    val piece = maple(inch(0, 3, 4), inch(6), inch(23))
    val strips =
      listOf(23, 18, 18, 12).mapIndexed { i, l -> strip(i, inch(0, 3, 4), inch(1), inch(l)) }
    assertEquals(
      listOf(
        "Rip 4 strips 1\" wide: A, B, C and D.",
        "Pencil MAP 1.1 on the 1-1/2\" × 23\" offcut.",
        "Cut strips B and C to 18\" long.",
        "Cut strip D to 12\" long.",
      ),
      plan(strips, piece).texts(),
    )
  }

  @Test
  fun eachWidthIsARipOfItsOwn() {
    val piece = maple(inch(1), inch(12), inch(20))
    val strips =
      listOf(
        strip(0, inch(1), inch(3), inch(20)),
        strip(1, inch(0, 3, 4), inch(2), inch(20)),
        strip(2, inch(0, 1, 2), inch(1), inch(20)),
      )
    assertEquals(
      listOf(
        "Rip 1 strip 3\" wide: A.",
        "Rip 1 strip 2\" wide: B.",
        "Rip 1 strip 1\" wide: C.",
        "Pencil MAP 1.1 on the 5-5/8\" × 20\" offcut.",
        "Plane strip B to 3/4\" thick.",
        "Plane strip C to 1/2\" thick.",
      ),
      plan(strips, piece).texts(),
    )
  }

  /** One planer setting does for strips of several sections and widths, as one stop does. */
  @Test
  fun stripsOfSeveralSectionsPlanedOrCutAlikeShareAStep() {
    val piece = maple(inch(1), inch(5), inch(50))
    fun placed(id: Int, thickness: Length, rip: Length) = PlacedStrip(id, thickness, rip)
    val thin = inch(0, 3, 4)
    val sections =
      listOf(
        PlanSection(
          inch(23),
          listOf(placed(0, inch(1), inch(2)), placed(1, thin, inch(1)), placed(2, thin, inch(1))),
        ),
        PlanSection(inch(23), listOf(placed(3, inch(1), inch(2)), placed(4, thin, inch(1, 1, 4)))),
      )
    val strips =
      sections
        .flatMap { it.strips }
        .map {
          strip(it.stripId, it.thickness, it.rip, if (it.thickness == thin) inch(18) else inch(23))
        }
    val plan = LumberPlan(strips, listOf(PlannedPiece(piece, sections)), emptyList())
    assertEquals(
      listOf(
        "Crosscut 2 lengths of 23\" from one end: sections 1 and 2.",
        "Rip 1 strip 2\" wide from each of sections 1 and 2:",
        "  Section 1: A",
        "  Section 2: D",
        "Rip 2 strips 1\" wide from section 1: B and C.",
        "Rip 1 strip 1-1/4\" wide from section 2: E.",
        "Pencil MAP 1.1 on the 1-1/2\" × 23\" offcut from section 2.",
        "Plane these strips to 3/4\" thick:",
        "  Section 1: B and C",
        "  Section 2: E",
        "Cut these strips to 18\" long:",
        "  Section 1: B and C",
        "  Section 2: E",
        check("MAP 1", "3-3/4\""),
      ),
      plan.texts(),
    )
  }

  /** An end too short to write on is scrap, whatever was on it. */
  @Test
  fun anEndTooShortForALabelIsNotChecked() {
    val strips = listOf(strip(0, inch(0, 3, 4), inch(1, 1, 2), inch(8)))
    fun last(left: Length): String {
      val piece = maple(inch(0, 3, 4), inch(2), inch(8) + profile.kerf + left)
      return plan(strips, piece).texts().last()
    }
    assertEquals(check("MAP 1", "1\""), last(inch(1)))
    assertEquals("Rip 1 strip 1-1/2\" wide: A.", last(inch(0, 15, 16)))
  }

  /** Two sections that take the whole board: the second is what the one crosscut leaves. */
  @Test
  fun theLastSectionThatUsesWhatRemainsIsNotCrosscut() {
    val piece =
      PlanExamples.wal14.copy(
        size = PlanExamples.wal14.size.copy(length = inch(46) + profile.kerf),
      )
    val steps = plan(walnutOf(Examples.a), piece).texts()
    assertEquals(
      "Crosscut 23\" from one end: section 1. The rest is section 2.",
      steps.first(),
    )
    assertEquals(1, steps.count { "Crosscut" in it })
    // Nothing is left to carry the label.
    assertTrue(steps.none { "Check" in it }, "$steps")
  }

  /** The sections leave offcuts [widths] wide, of boards this [deep] and [length] long. */
  private fun offcuts(
    widths: List<Length>,
    deep: List<Length> = widths.map { inch(0, 3, 4) },
    length: Length = inch(18),
  ): LumberPlan {
    val piece = maple(inch(1), inch(6) + profile.kerf, inch(120))
    val sections = widths.mapIndexed { i, width ->
      PlanSection(length, listOf(PlacedStrip(i, deep[i], inch(6) - width)))
    }
    val strips =
      sections.flatMap { it.strips }.map { strip(it.stripId, it.thickness, it.rip, length) }
    return LumberPlan(strips, listOf(PlannedPiece(piece, sections)), emptyList())
  }

  private fun LumberPlan.pencilled() = texts().filter { it.startsWith("Pencil MAP") }

  /** Labels follow the sections, so alike ones with another between them can't share a step. */
  @Test
  fun onlyNeighbouringOffcutsShareAStep() {
    assertEquals(
      listOf(
        "Pencil MAP 1.1 and MAP 1.2 on the two 2\" × 18\" offcuts from sections 1 and 2.",
        "Pencil MAP 1.3 on the 3\" × 18\" offcut from section 3.",
        "Pencil MAP 1.4 on the 2\" × 18\" offcut from section 4.",
      ),
      offcuts(listOf(2, 2, 3, 2).map { inch(it) }).pencilled(),
    )
  }

  /** The rack tells them apart, and so must the step. */
  @Test
  fun offcutsOfTwoThicknessesAreNotAlike() {
    val deep = listOf(inch(0, 3, 4), inch(0, 7, 8))
    assertEquals(
      listOf(
        "Pencil MAP 1.1 on the 2\" × 18\" offcut from section 1.",
        "Pencil MAP 1.2 on the 2\" × 18\" offcut from section 2.",
      ),
      offcuts(List(2) { inch(2) }, deep).pencilled(),
    )
  }

  @Test
  fun offcutsTheCheckWouldTossGetNoLabel() {
    assertEquals(emptyList(), offcuts(List(2) { inch(2) }, length = inch(11)).pencilled())
    // A sliver, which nobody keeps, takes no number from the one after it.
    assertEquals(
      listOf("Pencil MAP 1.1 on the 2\" × 18\" offcut from section 2."),
      offcuts(listOf(inch(0, 11, 16), inch(2))).pencilled(),
    )
  }

  /** The Cut dialog hands out labels in the order its leftovers are typed in. */
  @Test
  fun typingTheOffcutsInTheOrderOfTheStepsGivesTheirLabels() {
    val plan = offcuts(listOf(inch(2), inch(3), inch(0, 1, 2), inch(2), inch(2)))
    val piece = plan.only()
    fun child(vararg n: Int, was: PieceLabel? = null, removed: Removal? = null) =
      piece.copy(
        id = "child ${n.toList()}",
        label = PieceLabel("MAP", listOf(1) + n.toList()),
        relabelFrom = was,
        removed = removed,
      )
    val used = Removal(0, RemovalReason.USED)
    val racks =
      listOf(
        listOf(piece) to 1,
        listOf(piece, child(1), child(2)) to 3,
        listOf(piece, child(1), child(4, removed = used)) to 5,
        listOf(piece, child(1, was = PieceLabel("MAP", listOf(1, 6)))) to 7,
        // A grandchild's last number is not a child's.
        listOf(piece, child(1), child(1, 9)) to 2,
      )
    for ((pieces, first) in racks) {
      val rack = Rack(pieces)
      val left = rack.leftoversOf(plan.of(piece), profile)
      val steps = cuttingSteps(plan.of(piece), plan.strips, left, profile, fmt)
      val named =
        steps
          .filter { it.text.startsWith("Pencil MAP") }
          .flatMap { Regex("MAP [0-9.]*[0-9]").findAll(it.text).map { m -> m.value } }
      val offcuts = left.sizes.edges.zip(left.edges).filter { it.second != null }.map { it.first!! }
      var id = 0
      val cut = rack.cut(piece.id, RecordedCuts(left.sizes.end, offcuts), { "new ${id++}" }, 0)
      val recorded = cut.pieces.filter { it.id.startsWith("new ") }.map { "${it.label}" }
      assertEquals(List(4) { "MAP 1.${first + it}" }, named)
      assertEquals(recorded, named)
    }
  }

  /** Nothing of a board's strips came from it, so there is nothing to say of the board. */
  @Test
  fun aPieceThatGaveNoStripHasNoSteps() {
    for (piece in listOf(PlanExamples.wal14, PlanExamples.wal9)) {
      val plan =
        LumberPlan(v.strips, listOf(PlannedPiece(piece, emptyList(), cut = true)), emptyList())
      assertEquals(emptyList(), plan.steps(piece))
    }
  }

  @Test
  fun everyStripInAStepIsNamedFirstWhereItIsRipped() {
    for (plan in plans) for (planned in plan.pieces) assertNamedWhereRipped(planned, plan)
  }

  /** A strip a step names, and the section it says the strip is from, if any. */
  private class Named(val step: CuttingStep, val strip: String, val section: String?)

  private fun named(step: CuttingStep): List<Named> =
    (listOf(step.text) + step.parts).flatMap { line ->
      val section = Regex("[Ss]ection (\\d+)").find(line)?.groupValues?.get(1)
      Regex("\\b[A-Z]{1,2}\\b").findAll(line).map { Named(step, it.value, section) }
    }

  private fun assertNamedWhereRipped(planned: PlannedPiece, plan: LumberPlan) {
    val steps = plan.steps(planned.piece)
    val names = steps.filter { !it.text.startsWith("Check that ") }.flatMap(::named)
    val met = mutableMapOf<String, String?>()
    for (name in names) {
      if (name.step.text.startsWith("Rip ")) {
        assertTrue(name.strip !in met, "${name.strip} is ripped twice: ${name.step}")
        met[name.strip] = name.section
      }
      assertTrue(name.strip in met, "${name.strip} is not ripped before ${name.step}")
      assertEquals(met[name.strip], name.section, "${name.step}")
      assertEquals(planned.sections.size > 1, name.section != null, "${name.step}")
    }
    val strips = planned.sections.flatMap { s -> s.strips.map { stripLetters(it.stripId) } }
    assertEquals(strips.toSet(), met.keys)
  }

  /** The owner's pieces, and every buildable example planned on random lumber of its woods. */
  private val plans: List<LumberPlan> =
    listOf(PlanExamples.che3, PlanExamples.wal8, PlanExamples.wideMap3, v, w) +
      PlanExamples.buildable.map { design ->
        val strips = stripsFor(design)
        val pieces = PlanExamples.randomPieces(strips.map { it.woodId }.distinct())
        planLumber(strips, pieces, profile)
      }

  @Test
  fun nothingLeftHasNoText() {
    val nothing = LabelledLeftovers(Leftovers(null, listOf(null)), null, listOf(null))
    assertNull(leavesText(nothing, fmt))
  }
}
