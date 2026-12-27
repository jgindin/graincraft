package com.jaygindin.graincraft.app.testutil

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.jaygindin.graincraft.core.stock.PieceLabel
import com.jaygindin.graincraft.core.stock.PieceSize
import com.jaygindin.graincraft.core.stock.PieceThickness
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.stock.Removal
import com.jaygindin.graincraft.core.stock.RemovalReason
import com.jaygindin.graincraft.core.stock.StockPiece
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.Nominal
import com.jaygindin.graincraft.core.wood.PoreType
import com.jaygindin.graincraft.core.wood.Rgb
import com.jaygindin.graincraft.core.wood.WoodSpecies
import com.jaygindin.graincraft.core.wood.derivedTones
import com.jaygindin.graincraft.core.wood.rateCustomWood

private const val ADDED = 1_700_000_000_000L

fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

fun surfaced(t: Length, w: Length, l: Length) = PieceSize(PieceThickness.Surfaced(t), w, l)

fun stockPiece(
  id: String,
  label: String,
  woodId: String,
  size: PieceSize,
  location: String = "",
  price: Long? = null,
  parentId: String? = null,
  removed: Removal? = null,
  keptAnyway: Boolean = false,
): StockPiece {
  val (code, numbers) = label.split(" ")
  return StockPiece(
    id = id,
    label = PieceLabel(code, numbers.split(".").map { it.toInt() }),
    woodId = woodId,
    size = size,
    location = location,
    pricePerBoardFoot = price,
    addedAtMillis = ADDED,
    parentId = parentId,
    keptAnyway = keptAnyway,
    removed = removed,
  )
}

/**
 * The design's mockup: rough cherry at 9.50 a board foot (example L), a walnut offcut (example K)
 * and the short end cut from it (example M), plus `WAL 3`, removed as used.
 */
fun mockupRack(): Rack =
  Rack(
    pieces =
      listOf(
        stockPiece(
          "wal-4",
          "WAL 4",
          "black-walnut",
          surfaced(inch(0, 13, 16), inch(2, 1, 2), inch(20)),
          "offcut bin 2",
        ),
        stockPiece(
          "che-1",
          "CHE 1",
          "american-cherry",
          PieceSize(PieceThickness.Rough(Nominal.FOUR_QUARTER), inch(6, 1, 4), inch(30)),
          "top shelf",
          price = 950,
        ),
        stockPiece(
          "wal-4-1",
          "WAL 4.1",
          "black-walnut",
          surfaced(inch(0, 13, 16), inch(3), inch(10)),
          "offcut bin 2",
          parentId = "wal-4",
        ),
        stockPiece(
          "wal-3",
          "WAL 3",
          "black-walnut",
          surfaced(inch(0, 13, 16), inch(4), inch(18)),
          "offcut bin 1",
          removed = Removal(ADDED, RemovalReason.USED),
        ),
      ),
  )

/** A custom wood named [name], rated as the rules rate a diffuse-porous wood of 1200 lbf. */
fun customWood(id: String, name: String): WoodSpecies {
  val base = Rgb.hex("#8A5A3C")
  return WoodSpecies(
    id = id,
    name = name,
    botanicalName = "Custom",
    jankaLbf = 1200,
    raw = derivedTones(base),
    oiled = derivedTones(base),
    poreType = PoreType.DIFFUSE,
    oily = false,
    bleedsColor = false,
    irritant = false,
    suitability = rateCustomWood(1200, PoreType.DIFFUSE, oily = false, irritant = false),
    notes = emptyList(),
    custom = true,
  )
}

/**
 * One piece of each verdict, from the design's examples: K (worth keeping), M (not worth keeping),
 * P (no board can use it), pine L (not for cutting boards), and an M-sized piece kept anyway.
 */
fun reviewRack(): Rack {
  val m = surfaced(inch(0, 13, 16), inch(3), inch(10))
  return Rack(
    pieces =
      listOf(
        stockPiece(
          "k",
          "WAL 1",
          "black-walnut",
          surfaced(inch(0, 13, 16), inch(2, 1, 2), inch(20)),
        ),
        stockPiece("m", "WAL 2", "black-walnut", m),
        stockPiece("p", "WAL 3", "black-walnut", surfaced(inch(0, 1, 8), inch(0, 1, 8), inch(30))),
        stockPiece(
          "pine",
          "PIN 1",
          "eastern-white-pine",
          PieceSize(PieceThickness.Rough(Nominal.FOUR_QUARTER), inch(6, 1, 4), inch(30)),
        ),
        stockPiece("kept", "WAL 5", "black-walnut", m, keptAnyway = true),
      ),
  )
}

/** Opens a wood's row on the Rack screen, so its pieces' rows show. */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.openWood(woodId: String) {
  onNodeWithTag("rack-wood-$woodId").performClick()
  waitForIdle()
}

/** The mockup with `WAL 4`, whose board still says `WAL 2`, and the piece cut from it. */
fun relabelledRack(): Rack {
  val marks = mapOf("wal-4" to listOf(2), "wal-4-1" to listOf(2, 1), "wal-3" to listOf(1))
  val rack = mockupRack()
  return rack.copy(
    pieces =
      rack.pieces.map { p ->
        p.copy(relabelFrom = marks[p.id]?.let { PieceLabel("WAL", it) })
      },
  )
}

/** The mockup with a dozen more walnut boards, so the list is longer than the screen. */
fun longRack(): Rack {
  val mockup = mockupRack()
  val more =
    (5..16).map { n ->
      stockPiece("wal-$n", "WAL $n", "black-walnut", surfaced(inch(1), inch(4), inch(24)), "rack 1")
    }
  return mockup.copy(pieces = mockup.pieces + more)
}
