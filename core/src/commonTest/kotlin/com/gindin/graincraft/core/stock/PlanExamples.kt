package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.Examples
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.compile.DesignCompiler
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import com.gindin.graincraft.core.wood.Woods
import kotlin.random.Random
import kotlin.test.assertIs

private const val RANDOM_PIECES = 80
private const val RANDOM_SEED = 2024

/** The lumber of the design's worked examples V to Z, and the designs they plan. */
object PlanExamples {
  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  fun piece(id: String, label: PieceLabel, woodId: String, size: PieceSize): StockPiece =
    StockPiece(id, label, woodId, size, addedAtMillis = 0)

  fun surfaced(t: Length, w: Length, l: Length) = PieceSize(PieceThickness.Surfaced(t), w, l)

  fun rough(n: Nominal, w: Length, l: Length) = PieceSize(PieceThickness.Rough(n), w, l)

  val wal14 =
    piece(
      "wal14",
      PieceLabel("WAL", listOf(14)),
      "black-walnut",
      rough(Nominal.EIGHT_QUARTER, inch(6, 1, 4), inch(50)),
    )
  val wal9 =
    piece(
      "wal9",
      PieceLabel("WAL", listOf(9)),
      "black-walnut",
      surfaced(inch(1, 3, 4), inch(1, 3, 4), inch(24)),
    )
  val wal20 =
    piece(
      "wal20",
      PieceLabel("WAL", listOf(20)),
      "black-walnut",
      surfaced(inch(1, 3, 4), inch(6), inch(22)),
    )
  val map3 =
    piece(
      "map3",
      PieceLabel("MAP", listOf(3)),
      "hard-maple",
      rough(Nominal.EIGHT_QUARTER, inch(4), inch(20)),
    )

  /** The owner's cherry board: one section, two strips, and most of the board left over. */
  val che3 =
    cutUp(
      piece(
        "che3",
        PieceLabel("CHE", listOf(3)),
        "american-cherry",
        rough(Nominal.SIX_QUARTER, inch(11), inch(96, 1, 2)),
      ),
      listOf(ripped(inch(0, 1, 2), 10, 11)),
    )

  /** The owner's walnut board: four sections, one of them planed thinner than the others. */
  val wal8 =
    cutUp(
      piece(
        "wal8",
        PieceLabel("WAL", listOf(8)),
        "black-walnut",
        rough(Nominal.FOUR_QUARTER, inch(5, 1, 2), inch(95, 1, 2)),
      ),
      listOf(
        ripped(inch(0, 9, 16), 20, 21, 22),
        ripped(inch(0, 9, 16), 23, 24, 25),
        ripped(inch(0, 9, 16), 26, 27) + ripped(inch(0, 1, 2), 0),
        ripped(inch(0, 1, 2), 1),
      ),
    )

  /** The owner's wide maple board: two sections of five strips, and an offcut beside each. */
  val wideMap3 =
    cutUp(
      map3.copy(size = rough(Nominal.EIGHT_QUARTER, inch(10), inch(81, 1, 2))),
      listOf(4..8, 9..13).map { ids -> ids.map { PlacedStrip(it, inch(1, 5, 8), inch(1, 1, 2)) } },
    )

  private fun ripped(thickness: Length, vararg ids: Int) = ids.map {
    PlacedStrip(it, thickness, inch(1, 9, 16))
  }

  /** [piece] cut into 23" sections, each of these strips. It doesn't depend on the matching. */
  private fun cutUp(piece: StockPiece, sections: List<List<PlacedStrip>>): LumberPlan {
    val strips =
      sections.flatten().map {
        val part = PartOrientation.EDGE_ON
        StripNeed(it.stripId, piece.woodId, it.thickness, it.rip, inch(23), part, listOf("1"))
      }
    val planned = PlannedPiece(piece, sections.map { PlanSection(inch(23), it) })
    return LumberPlan(strips, listOf(planned), emptyList())
  }

  /** Lumber of the woods given, narrow and thin pieces among it, the same each time. */
  fun randomPieces(woods: List<String>): List<StockPiece> {
    val random = Random(RANDOM_SEED)
    val sixteenth = inch(0, 1, 16)
    fun sizeUpTo(sixteenths: Int) = sixteenth * random.nextInt(1, sixteenths + 1)
    return List(RANDOM_PIECES) { n ->
      val narrow = random.nextInt(3) == 0
      val width = sizeUpTo(if (narrow) 16 else 128)
      val length = inch(random.nextInt(8, 61))
      val size =
        if (random.nextInt(4) == 0) rough(Nominal.entries.random(random), width, length)
        else surfaced(sizeUpTo(if (narrow) 16 else 32), width, length)
      piece("r$n", PieceLabel("WAL", listOf(n + 1)), woods.random(random), size)
    }
  }

  /**
   * Example W's plan for a board that was planned again. It was started for a larger first strip;
   * of the three small ones one was spoiled. Both are to come from the end of `WAL 14`, because
   * that uses less wood than `WAL 9` for one of them.
   */
  fun cutAndPlannedAgain(): LumberPlan {
    val profile = ShopProfile()
    val now = stripsFor(Examples.a)
    val large = walnutOf(Examples.a).first()
    val before = now.map {
      if (it.id == large.id) it.copy(length = it.length + inch(0, 1, 2)) else it
    }
    val rack = Rack(listOf(wal14, wal9))
    val plan = planLumber(before, rack.unclaimed(), profile)
    var ids = 0
    val newId = { "n${++ids}" }
    val end = wal14.size.copy(length = inch(26, 7, 8))
    val cuts = RecordedCuts(end, spoiled = setOf(walnutOf(Examples.a)[1].id))
    val again =
      rack
        .start("1", Examples.a, plan, 10)
        .recordCuts("1", "wal14", cuts, newId, 20)
        .planAgain("1", now, profile, 30)
    return again.planOf(again.builds.single())
  }

  /** [plan] for a board whose strips from `WAL 9` were all cut from `WAL 20` first, and spoiled. */
  fun spoiledFirst(plan: LumberPlan): LumberPlan {
    val sections = plan.pieces.single { it.piece == wal9 }.sections
    val spoiled = sections.flatMap { it.strips }.map { it.stripId }.toSet()
    val cut = PlannedPiece(wal20, sections, cut = true, plan.strips, notHeld = spoiled)
    return plan.copy(pieces = plan.pieces + cut)
  }

  /** Every design in [Examples]. */
  val designs: List<BoardDesign> =
    with(Examples) {
      listOf(a, b, c, d, e, e2, f, g, h, exampleG, exampleI, exampleH, exampleJ)
    }

  /**
   * The designs the default shop can build. `exampleI` is left out because it is meant to fail: its
   * face grain is thicker than the thickest stock.
   */
  val buildable: List<BoardDesign> = designs - Examples.exampleI
}

/** The design compiled with the default shop; fails the test when it can't be built in it. */
fun compiled(design: BoardDesign): CompiledDesign {
  val result = DesignCompiler.compile(design, Woods(emptyList()), ShopProfile(), Examples.fmt)
  return assertIs<CompileResult.Ok>(result, design.pattern.toString()).compiled
}

fun stripsFor(design: BoardDesign): List<StripNeed> = stripsOf(compiled(design).cutList)

fun walnutOf(design: BoardDesign): List<StripNeed> =
  stripsFor(design).filter { it.woodId == "black-walnut" }
