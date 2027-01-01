package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RackTest {
  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun label(code: String, vararg n: Int) = PieceLabel(code, n.toList())

  private val walnutBoard =
    PieceSize(PieceThickness.Surfaced(inch(0, 13, 16)), inch(2, 1, 2), inch(20))

  private var ids = 0

  private fun newId(): String = "id${++ids}"

  private fun walnut(n: Int, removed: Removal? = null) =
    StockPiece(
      id = "w$n",
      label = label("WAL", n),
      woodId = "black-walnut",
      size = walnutBoard,
      location = "bin 2",
      pricePerBoardFoot = 1450,
      addedAtMillis = 1,
      removed = removed,
    )

  private val cherry1 =
    StockPiece(
      id = "c1",
      label = label("CHE", 1),
      woodId = "american-cherry",
      size = PieceSize(PieceThickness.Rough(Nominal.FOUR_QUARTER), inch(6, 1, 4), inch(30)),
      addedAtMillis = 1,
    )

  private val used = Removal(2, RemovalReason.USED)

  /** Example R's starting rack. */
  private val start = Rack(listOf(walnut(1), walnut(2, used), walnut(3), cherry1))

  private fun Rack.labels() = inRack().map { it.label.toString() }

  private fun Rack.byLabel(text: String) = pieces.single { it.label.toString() == text }

  private val walnutPiece = NewPiece("black-walnut", walnutBoard, location = "rack")

  @Test
  fun exampleR() {
    var rack = start.add(walnutPiece, 3, ::newId, nowMillis = 10)
    assertEquals(
      listOf("CHE 1", "WAL 1", "WAL 3", "WAL 4", "WAL 5", "WAL 6"),
      rack.labels(),
    )

    rack = rack.remove(rack.byLabel("WAL 6").id, RemovalReason.MISTAKE, "", nowMillis = 11)
    rack = rack.add(walnutPiece, 1, ::newId, nowMillis = 12)
    assertEquals("WAL 7", rack.pieces.last().label.toString())

    val wal4 = rack.byLabel("WAL 4").id
    val shorter = walnutBoard.copy(length = inch(10))
    val leftover = walnutBoard.copy(length = inch(8))
    rack = rack.cut(wal4, RecordedCuts(shorter, listOf(leftover)), ::newId, nowMillis = 13)
    assertEquals(inch(10), rack.byLabel("WAL 4").size.length)
    assertEquals(wal4, rack.byLabel("WAL 4").id)
    assertEquals(wal4, rack.byLabel("WAL 4.1").parentId)

    rack =
      rack.cut(wal4, RecordedCuts(shorter, listOf(leftover, leftover)), ::newId, nowMillis = 14)
    rack =
      rack.cut(rack.byLabel("WAL 4.1").id, RecordedCuts(leftover, listOf(leftover)), ::newId, 15)
    rack = rack.add(NewPiece("american-cherry", cherry1.size), 1, ::newId, nowMillis = 16)

    assertEquals(
      listOf(
        "CHE 1",
        "CHE 2",
        "WAL 1",
        "WAL 3",
        "WAL 4",
        "WAL 4.1",
        "WAL 4.1.1",
        "WAL 4.2",
        "WAL 4.3",
        "WAL 5",
        "WAL 7",
      ),
      rack.labels(),
    )
  }

  @Test
  fun addedPiecesCarryTheirFields() {
    val rack = start.add(walnutPiece.copy(pricePerBoardFoot = 900, note = "figured"), 2, ::newId, 7)
    val added = rack.pieces.takeLast(2)
    assertEquals(listOf("id1", "id2"), added.map { it.id })
    assertTrue(added.all { it.location == "rack" && it.pricePerBoardFoot == 900L })
    assertTrue(added.all { it.note == "figured" && it.addedAtMillis == 7L && it.parentId == null })
  }

  @Test
  fun addNeedsACodeAndASensibleCount() {
    assertFailsWith<IllegalArgumentException> {
      start.add(NewPiece("custom-olive", walnutBoard), 1, ::newId, 1)
    }
    assertFailsWith<IllegalArgumentException> { start.add(walnutPiece, 0, ::newId, 1) }
    assertFailsWith<IllegalArgumentException> { start.add(walnutPiece, 51, ::newId, 1) }
    assertEquals(50, start.add(walnutPiece, 50, ::newId, 1).pieces.size - start.pieces.size)
  }

  @Test
  fun customCodeRules() {
    val olive = NewPiece("custom-olive", walnutBoard)
    val withCode = start.withCustomCode("custom-olive", "OLIV")
    assertEquals("OLIV", withCode.codeFor("custom-olive"))
    assertEquals("WAL", withCode.codeFor("black-walnut"))
    assertNull(withCode.codeFor("custom-fig"))
    assertEquals("OLIV 1", withCode.add(olive, 1, ::newId, 1).pieces.last().label.toString())

    assertFailsWith<IllegalArgumentException> { start.withCustomCode("custom-olive", "OLV") }
    assertFailsWith<IllegalArgumentException> { withCode.withCustomCode("custom-fig", "OLIV") }
    assertFailsWith<IllegalArgumentException> { start.withCustomCode("black-walnut", "WALN") }
    // Before any piece uses it, the code can still change.
    assertEquals("OL", withCode.withCustomCode("custom-olive", "OL").codeFor("custom-olive"))
    val used = withCode.add(olive, 1, ::newId, 1)
    assertFailsWith<IllegalArgumentException> { used.withCustomCode("custom-olive", "OL") }
  }

  /** A shop that surfaces 8/4 to 2-1/8" plans offcuts as thick, though 8/4 is 2" by its name. */
  @Test
  fun aCutMayBeAsThickAsTheShopSurfacesThePiece() {
    val rough = PieceSize(PieceThickness.Rough(Nominal.EIGHT_QUARTER), inch(6), inch(50))
    val rack = start.add(NewPiece("black-walnut", rough), 1, ::newId, 1)
    val id = rack.pieces.last().id
    val profile =
      ShopProfile().let {
        it.copy(surfacedThickness = it.surfacedThickness + (Nominal.EIGHT_QUARTER to inch(2, 1, 8)))
      }
    val stock = rough.stockThickness(profile)
    assertEquals(inch(2, 1, 8), stock)
    assertEquals(inch(2), rough.stockThickness(ShopProfile()))
    val offcut = PieceSize(PieceThickness.Surfaced(stock), inch(1), inch(23))
    val cut = rack.cut(id, RecordedCuts(rough, listOf(offcut), stock = stock), ::newId, 2)
    assertEquals(offcut, cut.pieces.last().size)
    val thicker = offcut.copy(thickness = PieceThickness.Surfaced(inch(2, 3, 16)))
    assertFailsWith<IllegalArgumentException> {
      rack.cut(id, RecordedCuts(rough, listOf(thicker), stock = stock), ::newId, 2)
    }
  }

  @Test
  fun cutRules() {
    val wal1 = "w1"
    val usedUp =
      start.cut(wal1, RecordedCuts(null, listOf(walnutBoard.copy(length = inch(5)))), ::newId, 9)
    assertEquals(RemovalReason.USED, usedUp.pieces.single { it.id == wal1 }.removed?.reason)
    val child = usedUp.byLabel("WAL 1.1")
    assertEquals("bin 2", child.location)
    assertEquals(1450L, child.pricePerBoardFoot)
    assertEquals("black-walnut", child.woodId)

    // When it was cut is the cut piece's own, used up or not.
    assertEquals(9, usedUp.pieces.single { it.id == wal1 }.cutAtMillis)
    assertNull(child.cutAtMillis)
    val shorter = start.cut(wal1, RecordedCuts(walnutBoard.copy(length = inch(9))), ::newId, 8)
    assertEquals(listOf(8L, null, null, null), shorter.pieces.map { it.cutAtMillis })

    // Its next cut is later, also by a clock that stands still or went back.
    val size = walnutBoard.copy(length = inch(9))
    for ((now, then) in listOf(50L to 50L, 8L to 9L, 3L to 9L)) {
      val again = shorter.cut(wal1, RecordedCuts(size, listOf(size)), ::newId, now)
      assertEquals(then, again.pieces.single { it.id == wal1 }.cutAtMillis)
      val gone = shorter.cut(wal1, RecordedCuts(null), ::newId, now).pieces.single { it.id == wal1 }
      assertEquals(then, gone.cutAtMillis)
      // The history tells when by the clock.
      assertEquals(now, gone.removed?.atMillis)
    }

    val longer = walnutBoard.copy(length = inch(20, 1, 16))
    assertFailsWith<IllegalArgumentException> {
      start.cut(wal1, RecordedCuts(null, listOf(longer)), ::newId, 9)
    }
    assertFailsWith<IllegalArgumentException> { start.cut(wal1, RecordedCuts(longer), ::newId, 9) }
    val thicker = walnutBoard.copy(thickness = PieceThickness.Rough(Nominal.FOUR_QUARTER))
    assertFailsWith<IllegalArgumentException> {
      start.cut(wal1, RecordedCuts(null, listOf(thicker)), ::newId, 9)
    }
    assertFailsWith<IllegalArgumentException> { start.cut("w2", RecordedCuts(null), ::newId, 9) }
  }

  @Test
  fun editKeepsWoodAndLabel() {
    val surfaced = PieceSize(PieceThickness.Surfaced(inch(0, 3, 4)), inch(6), inch(29))
    val rack = start.edit("c1", surfaced, "top", 950, "edited")
    val c1 = rack.pieces.single { it.id == "c1" }
    assertEquals(
      cherry1.copy(size = surfaced, location = "top", pricePerBoardFoot = 950, note = "edited"),
      c1,
    )
  }

  @Test
  fun removeAndRestore() {
    val removed = start.remove("w1", RemovalReason.DISCARDED, "split", nowMillis = 5)
    assertEquals(Removal(5, RemovalReason.DISCARDED, "split"), removed.pieces[0].removed)
    assertEquals(listOf("CHE 1", "WAL 3"), removed.labels())
    assertFailsWith<IllegalArgumentException> {
      removed.remove("w1", RemovalReason.USED, "", nowMillis = 6)
    }
    assertEquals(start, removed.restore("w1"))
  }

  @Test
  fun keepAnyway() {
    assertTrue(start.keepAnyway("w1", true).pieces[0].keptAnyway)
    assertEquals(start, start.keepAnyway("w1", true).keepAnyway("w1", false))
  }

  @Test
  fun totals() {
    val k = walnutBoard
    val m = PieceSize(PieceThickness.Surfaced(inch(0, 13, 16)), inch(3), inch(10))
    fun piece(id: String, l: PieceLabel, wood: String, size: PieceSize, price: Long?) =
      StockPiece(id, l, wood, size, pricePerBoardFoot = price, addedAtMillis = 1)
    val rack =
      Rack(
        listOf(
          piece("a", label("WAL", 4), "black-walnut", k, null),
          piece("b", label("CHE", 1), "american-cherry", cherry1.size, 950),
          piece("c", label("WAL", 4, 1), "black-walnut", m, null),
          piece("d", label("WAL", 5), "black-walnut", k, 100).copy(removed = used),
        ),
      )
    val totals = rack.totals()
    assertEquals(listOf("american-cherry", "black-walnut"), totals.byWood.map { it.woodId })
    val (cherry, walnut) = totals.byWood
    assertEquals(1, cherry.pieces)
    assertEquals(187.5 / 144, cherry.boardFeet, 1e-9)
    assertEquals(1237L, cherry.value)
    assertEquals(2, walnut.pieces)
    assertEquals((40.625 + 24.375) / 144, walnut.boardFeet, 1e-9)
    assertNull(walnut.value)
    assertNull(totals.all.woodId)
    assertEquals(3, totals.all.pieces)
    assertEquals((187.5 + 65.0) / 144, totals.all.boardFeet, 1e-9)
    assertEquals(1237L, totals.all.value)
  }

  @Test
  fun duplicateLabelsFound() {
    val rack = Rack(listOf(walnut(3), walnut(3).copy(id = "w3b"), cherry1))
    assertEquals(setOf(label("WAL", 3)), rack.duplicateLabels())
    assertEquals(listOf(label("WAL", 4)), rack.nextLabels("WAL", 1))
    assertTrue(start.duplicateLabels().isEmpty())
  }
}
