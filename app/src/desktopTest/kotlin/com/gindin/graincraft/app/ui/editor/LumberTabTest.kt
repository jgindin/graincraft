package com.gindin.graincraft.app.ui.editor

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import com.gindin.graincraft.app.testutil.inch
import com.gindin.graincraft.app.testutil.surfaced
import com.gindin.graincraft.app.ui.lumber.BoardLumberState
import com.gindin.graincraft.app.ui.lumber.CheckingLumber
import com.gindin.graincraft.app.ui.lumber.LumberTabHost
import com.gindin.graincraft.app.ui.lumber.PlanLumber
import com.gindin.graincraft.app.ui.lumber.lumberFor
import com.gindin.graincraft.app.ui.lumber.lumberTab
import com.gindin.graincraft.app.ui.lumber.storeWith
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.core.fabrication.cutListTable
import com.gindin.graincraft.core.packet.PacketLumber
import com.gindin.graincraft.core.packet.ShopPacketExporter
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Removal
import com.gindin.graincraft.core.stock.RemovalReason
import com.gindin.graincraft.core.stock.fromPieces
import com.gindin.graincraft.core.units.FractionPrecision
import com.gindin.graincraft.core.units.LengthUnit
import com.gindin.graincraft.core.units.UnitFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the Lumber tab says to buy, and that it shows the printed packet's cut list. */
@OptIn(ExperimentalTestApi::class)
class LumberTabTest {
  private val fmt = UnitFormatter(LengthUnit.INCH, FractionPrecision.SIXTEENTH)

  private fun escape(s: String) = s.replace("&", "&amp;").replace("\"", "&quot;")

  private val a = PreviewExamples.compile(PreviewExamples.a)

  /** A rack that gives nothing to plan from: none, an empty one, and one of removed pieces. */
  private val noLumber =
    listOf(
      null,
      emptyList(),
      listOf(PlanLumber.wal14.copy(removed = Removal(1, RemovalReason.USED))),
    )

  @Test
  fun theShoppingListHasALineForEachThickness() {
    for (pieces in noLumber) {
      lumberTab(PreviewExamples.compile(PreviewExamples.c), pieces) {
        onNodeWithTag("lumber-hard-maple-4").assertTextEquals("Hard Maple, 4/4", "2.6 BF")
        onNodeWithTag("lumber-hard-maple-8").assertTextEquals("Hard Maple, 8/4", "0.5 BF")
        onNodeWithText("From your lumber").assertDoesNotExist()
        onNodeWithTag("lumber-not-planned").assertDoesNotExist()
      }
    }
  }

  @Test
  fun theOwnersPiecesComeOffTheShoppingList() =
    lumberTab(a, PlanLumber.w) {
      onNodeWithText("From your lumber").assertExists()
      onNodeWithTag("plan-piece-wal9").assertTextEquals("WAL 9", "1 strip")
      onNodeWithTag("plan-piece-wal14").assertTextEquals("WAL 14", "3 strips")
      onNodeWithTag("lumber-hard-maple-8")
        .assertTextEquals(
          "Hard Maple, 8/4",
          "Boards at least 2\" wide and 23\" long",
          "2.7 BF",
        )
      onNodeWithTag("lumber-black-walnut-8").assertDoesNotExist()
      onNodeWithTag("lumber-total").assertTextEquals("Total", "2.7 BF")
      onNodeWithTag("lumber-not-planned").assertDoesNotExist()
      onNodeWithTag("cut-0").assertExists()
    }

  /** The packet prints the same rows, and its guide mills them from the same pieces. */
  @Test
  fun theCutListNamesThePiecesAsThePacketDoes() {
    val w = lumberFor(a, storeWith(PlanLumber.w))
    val table = cutListTable(a.cutList, PreviewExamples.woods, fmt, w.plan.fromPieces(a.cutList))
    assertEquals(listOf("WAL 9", "WAL 14"), table.rows.map { it.cells[3] }.filter { "WAL" in it })
    val packet =
      ShopPacketExporter.html(
        a,
        PreviewExamples.woods,
        w.profile,
        fmt,
        PacketLumber(
          w.plan,
          w.leftovers,
          w.shopping,
          held = false,
          offer = null,
          notPlanned = null,
        ),
      )
    lumberTab(a, PlanLumber.w) {
      table.rows.forEachIndexed { i, row ->
        onNodeWithTag("cut-$i").assertTextEquals(*row.cells.toTypedArray())
        for (cell in row.cells.drop(1)) assertTrue("<td>${escape(cell)}</td>" in packet, cell)
      }
    }
  }

  @Test
  fun lumberTooShortForAnyStripIsSaidNotToBePlanned() =
    lumberTab(a, listOf(PlanLumber.wal20)) {
      onNodeWithText("From your lumber").assertDoesNotExist()
      onNodeWithTag("lumber-not-planned")
        .assertTextEquals("Not planned from your lumber: 4 Black Walnut strips.")
      for ((id, name) in listOf("black-walnut" to "Black Walnut", "hard-maple" to "Hard Maple")) {
        onNodeWithTag("lumber-$id-8")
          .assertTextEquals(
            "$name, 8/4",
            "Boards at least 2\" wide and 23\" long",
            "2.7 BF",
          )
      }
    }

  @Test
  fun everyWoodNotFullyPlannedIsNamedInOneSentence() {
    // One section of three strips, so the fourth has no room.
    val short = PlanLumber.wal14.copy(size = surfaced(inch(1, 3, 4), inch(6), inch(24)))
    lumberTab(a, listOf(short, PlanLumber.map1)) {
      onNodeWithTag("lumber-not-planned")
        .assertTextEquals(
          "Not planned from your lumber: 1 Black Walnut strip and 4 Hard Maple strips.",
        )
    }
  }

  @Test
  fun aBoardWhollyFromTheRackHasNothingToBuy() =
    lumberTab(a, PlanLumber.w + PlanLumber.map2) {
      onNodeWithTag("lumber-nothing").assertTextEquals("Nothing to buy.")
      onNodeWithTag("lumber-total").assertDoesNotExist()
      onNodeWithText("Board feet include", substring = true).assertDoesNotExist()
      onNodeWithTag("cut-0").assertExists()
    }

  @Test
  fun aPartTooWideForOneBoardIsGluedUp() =
    runDesktopComposeUiTest(1600, 1200) {
      val y = lumberFor(a, storeWith(listOf(PlanLumber.wal20)))
      val lines = y.shopping.lines.map { it.copy(minWidth = null, minLength = inch(23, 1, 64)) }
      val wide =
        BoardLumberState(a, a, y.profile, y.pieces, y.plan, y.leftovers, y.shopping.copy(lines))
      setContent { LumberTabHost(a, wide) }
      onNodeWithTag("lumber-hard-maple-8")
        .assertTextEquals(
          "Hard Maple, 8/4",
          "Glue up from narrower boards, at least 23-1/4\" long",
          "2.7 BF",
        )
    }

  /** While an edit is planned, the plan at hand is still the last design's. */
  @Test
  fun thePlanOfAnotherDesignIsNotUsed() =
    runDesktopComposeUiTest(1600, 1200) {
      val before = lumberFor(PreviewExamples.compile(PreviewExamples.b), storeWith(PlanLumber.w))
      setContent { LumberTabHost(a, before) }
      onNodeWithText("From your lumber").assertDoesNotExist()
      // Nor is all of it to buy, as far as is known yet.
      onNodeWithText("Shopping list").assertDoesNotExist()
      onNodeWithTag("cut-0").assertExists()
    }

  @Test
  fun aBoardBeingPlannedShowsWhatIsCheckedAndNoPlan() =
    runDesktopComposeUiTest(1600, 1200) {
      val checking = mutableStateOf(CheckingLumber(a, PlanLumber.w, null))
      setContent { LumberTabHost(a, checking.value) }
      onNodeWithTag("lumber-checking").assertDoesNotExist()

      for (piece in PlanLumber.w) {
        checking.value = CheckingLumber(a, PlanLumber.w, piece.label)
        waitForIdle()
        onNodeWithTag("lumber-checking").assertTextEquals("Checking ${piece.label}")
        onNodeWithText("From your lumber").assertDoesNotExist()
        onNodeWithText("Shopping list").assertDoesNotExist()
      }
    }

  @Test
  fun theTabAndThePacketShowTheSameRowsForExamplesAToC() {
    for (design in listOf(PreviewExamples.a, PreviewExamples.b, PreviewExamples.c)) {
      val compiled = PreviewExamples.compile(design)
      val table = cutListTable(compiled.cutList, PreviewExamples.woods, fmt)
      val packet = ShopPacketExporter.html(compiled, PreviewExamples.woods, ShopProfile(), fmt)
      lumberTab(compiled, pieces = null) {
        onNodeWithTag("cut-header").assertTextEquals(*table.headers.toTypedArray())
        table.rows.forEachIndexed { i, row ->
          onNodeWithTag("cut-$i").assertTextEquals(*row.cells.toTypedArray())
          for (cell in row.cells.drop(1)) {
            assertTrue(packet.contains("<td>${escape(cell)}</td>"), "packet lacks $cell")
          }
        }
        onNodeWithTag("cut-${table.rows.size}").assertDoesNotExist()
      }
    }
  }
}
