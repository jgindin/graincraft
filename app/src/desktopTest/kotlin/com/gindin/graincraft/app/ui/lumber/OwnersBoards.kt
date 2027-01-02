package com.gindin.graincraft.app.ui.lumber

import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.stockPiece
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.LumberPlan
import com.gindin.graincraft.core.stock.PieceSize
import com.gindin.graincraft.core.stock.PieceThickness
import com.gindin.graincraft.core.stock.PlacedStrip
import com.gindin.graincraft.core.stock.PlanSection
import com.gindin.graincraft.core.stock.PlannedPiece
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.stock.StripNeed
import com.gindin.graincraft.core.stock.leftoversOf
import com.gindin.graincraft.core.stock.shoppingFor
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal

/** Long boards from the owner's shop, cut as set here, whatever a planner would choose. */
internal object OwnersBoards {
  private val rip = inch(1, 9, 16)
  private val half = inch(0, 1, 2)
  private val thicker = inch(0, 9, 16)

  /** 2 strips from a wide board that stays mostly whole. */
  val che3 =
    lumber(
      rough("che3", "CHE 3", "american-cherry", Nominal.SIX_QUARTER, inch(11), inch(96, 1, 2)),
      listOf(strips(half, 10, 11)),
    )

  /** 10 strips from all but 3" of a board, in four sections. */
  val wal8 =
    lumber(
      rough("wal8", "WAL 8", "black-walnut", Nominal.FOUR_QUARTER, inch(5, 1, 2), inch(95, 1, 2)),
      listOf(
        strips(thicker, 20, 21, 22),
        strips(thicker, 23, 24, 25),
        strips(thicker, 26, 27) + strips(half, 0),
        strips(half, 1),
      ),
    )

  /** 10 strips from two sections of a wide board, with an offcut beside each. */
  val map3 =
    lumber(
      rough("map3", "MAP 3", "hard-maple", Nominal.EIGHT_QUARTER, inch(10), inch(81, 1, 2))
        .copy(location = "bottom rack"),
      listOf(4..8, 9..13).map { ids ->
        ids.map { PlacedStrip(it, inch(1, 5, 8), inch(1, 1, 2)) }
      },
    )

  /** A board like WAL 8 in [count] sections of [length], three strips in each, with [end] left. */
  fun sectionsOf(
    length: Length,
    count: Int,
    end: Length,
    width: Length = inch(5, 1, 2),
  ): BoardLumberState {
    val whole = (length + ShopProfile().kerf) * count + end
    val piece = rough("wal8", "WAL 8", "black-walnut", Nominal.FOUR_QUARTER, width, whole)
    val cut = List(count) { strips(half, 3 * it + 15, 3 * it + 16, 3 * it + 17) }
    return lumber(piece, cut, length)
  }

  private fun rough(
    id: String,
    label: String,
    wood: String,
    grade: Nominal,
    width: Length,
    length: Length,
  ) = stockPiece(id, label, wood, PieceSize(PieceThickness.Rough(grade), width, length))

  private fun strips(thickness: Length, vararg ids: Int) = ids.map {
    PlacedStrip(it, thickness, rip)
  }

  private fun lumber(
    piece: StockPiece,
    sections: List<List<PlacedStrip>>,
    length: Length = inch(23),
  ): BoardLumberState {
    val compiled = PreviewExamples.compile(PreviewExamples.a)
    val profile = ShopProfile()
    val needs =
      sections.flatten().map {
        val part = PartOrientation.EDGE_ON
        StripNeed(it.stripId, piece.woodId, it.thickness, it.rip, length, part, listOf("1"))
      }
    val planned = PlannedPiece(piece, sections.map { PlanSection(length, it) })
    val plan = LumberPlan(needs, listOf(planned), emptyList())
    return BoardLumberState(
      compiled = compiled,
      guide = compiled,
      profile = profile,
      pieces = listOf(piece),
      plan = plan,
      leftovers = Rack(listOf(piece)).leftoversOf(plan, profile),
      shopping = shoppingFor(emptyList(), profile),
    )
  }
}
