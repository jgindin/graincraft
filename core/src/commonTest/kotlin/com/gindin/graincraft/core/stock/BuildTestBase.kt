package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import kotlin.test.assertFailsWith

/**
 * Both halves of Plan again in one step, planning in between as the app does off its main thread.
 */
fun Rack.planAgain(id: String, strips: List<StripNeed>, profile: ShopProfile, now: Long): Rack {
  val changed = changeStrips(id, strips)
  val missing = changed.builds.single { it.id == id }.missing()
  return changed.claim(id, planLumber(missing, changed.unclaimed(), profile), now)
}

/** Example W's lumber, and two boards of example A's design to make from it. */
abstract class BuildTestBase {
  protected val profile = ShopProfile()

  protected val first = Examples.a.copy(id = "first", name = "First")
  protected val second = Examples.a.copy(id = "second", name = "Second")

  protected val rackW = Rack(listOf(PlanExamples.wal14, PlanExamples.wal9))

  /** What [rackW] leaves of `WAL 14`, as example W has it. */
  protected val end14 = PlanExamples.rough(Nominal.EIGHT_QUARTER, inch(6, 1, 4), inch(26, 7, 8))
  protected val edge14 = PlanExamples.surfaced(inch(1, 9, 16), inch(1, 1, 8), inch(23))

  private var ids = 0

  protected fun newId(): String = "new${++ids}"

  protected fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  protected fun walnut(n: Int, size: PieceSize) =
    PlanExamples.piece("wal$n", PieceLabel("WAL", listOf(n)), "black-walnut", size)

  protected fun Rack.planned(design: BoardDesign): LumberPlan =
    planLumber(stripsFor(design), unclaimed(), profile)

  protected fun Rack.started(design: BoardDesign, id: String, at: Long = 10): Rack =
    start(id, design, planned(design), at)

  protected fun Rack.build(id: String) = builds.single { it.id == id }

  protected fun Rack.piece(id: String) = pieces.single { it.id == id }

  protected fun Rack.cut14(build: String, spoiled: Set<Int> = emptySet(), at: Long = 20): Rack =
    recordCuts(build, "wal14", RecordedCuts(end14, listOf(edge14), spoiled), ::newId, at)

  protected fun BoardBuild.stripsIn(pieceId: String): List<Int> =
    pieces.getValue(pieceId).sections.flatMap { it.strips }.map { it.stripId }

  /** The strips held by the cuts of a piece, in order of id. */
  protected fun BoardBuild.cutFrom(pieceId: String): List<Int> =
    cuts.filter { it.pieceId == pieceId }.flatMap { held(it) }.sorted()

  protected fun LumberPlan.labels() = pieces.map { it.piece.label.toString() }

  protected fun List<StripNeed>.walnut() = filter { it.woodId == "black-walnut" }

  protected fun Map<String, BoardBuild>.ids() = mapValues { it.value.id }

  protected fun refused(change: () -> Unit) {
    assertFailsWith<IllegalArgumentException> { change() }
  }
}
