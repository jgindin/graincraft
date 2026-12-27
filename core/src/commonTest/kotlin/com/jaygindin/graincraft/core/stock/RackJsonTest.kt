package com.jaygindin.graincraft.core.stock

import com.jaygindin.graincraft.core.design.WorkspaceJson
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.Nominal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class RackJsonTest {
  private val json = WorkspaceJson.json

  private fun inch(w: Int, n: Int = 0, d: Int = 1) = Length.inches(w, n, d)

  private fun encode(rack: Rack) = json.encodeToString(Rack.serializer(), rack)

  private fun decode(text: String) = json.decodeFromString(Rack.serializer(), text)

  private val parent =
    StockPiece(
      id = "p",
      label = PieceLabel("WAL", listOf(14)),
      woodId = "black-walnut",
      size = PieceSize(PieceThickness.Rough(Nominal.FOUR_QUARTER), inch(6), inch(48)),
      addedAtMillis = 1,
      removed = Removal(9, RemovalReason.USED, "stripes"),
    )

  private val child =
    StockPiece(
      id = "c",
      label = PieceLabel("WAL", listOf(14, 1)),
      woodId = "black-walnut",
      size = PieceSize(PieceThickness.Surfaced(inch(0, 13, 16)), inch(2, 1, 2), inch(20)),
      location = "offcut bin 2",
      pricePerBoardFoot = 1450,
      note = "figured",
      addedAtMillis = 1_798_000_000_000,
      parentId = "p",
      keptAnyway = true,
      relabelFrom = PieceLabel("WAL", listOf(12, 1)),
    )

  private val rack =
    Rack(
      listOf(parent, child),
      codes = mapOf("custom-olive" to "OLIV"),
    )

  @Test
  fun roundTripsEveryField() {
    assertEquals(rack, decode(encode(rack)))
  }

  @Test
  fun sizeFieldsAreFlatInThePiece() {
    val piece = json.parseToJsonElement(encode(rack)).jsonObject["pieces"]!!.jsonArray[1].jsonObject
    assertEquals(
      listOf(
        "id",
        "label",
        "woodId",
        "thickness",
        "width",
        "length",
        "location",
        "pricePerBoardFoot",
        "note",
        "addedAtMillis",
        "parentId",
        "keptAnyway",
        "removed",
        "relabelFrom",
      ),
      piece.keys.toList(),
    )
    val thickness = piece["thickness"] as JsonObject
    assertEquals("surfaced", thickness["type"]!!.jsonPrimitive.content)
    assertEquals("20637500", thickness["thickness"]!!.jsonPrimitive.content)
  }

  @Test
  fun matchesDesignSample() {
    val sample =
      """
      {
        "schemaVersion": 1,
        "pieces": [
          {
            "id": "a1",
            "label": { "code": "WAL", "numbers": [14, 1] },
            "woodId": "black-walnut",
            "thickness": { "type": "surfaced", "thickness": 20637500 },
            "width": 63500000,
            "length": 508000000,
            "location": "offcut bin 2",
            "pricePerBoardFoot": 1450,
            "note": "",
            "addedAtMillis": 1798000000000,
            "parentId": "p0",
            "keptAnyway": false,
            "removed": null
          },
          {
            "id": "a2",
            "label": { "code": "CHE", "numbers": [1] },
            "woodId": "american-cherry",
            "thickness": { "type": "rough", "nominal": "FOUR_QUARTER" },
            "width": 158750000,
            "length": 762000000,
            "addedAtMillis": 1
          }
        ],
        "codes": { "custom-olive": "OLIV" }
      }
      """
    val decoded = decode(sample)
    assertEquals(
      child.copy(
        id = "a1",
        note = "",
        parentId = "p0",
        keptAnyway = false,
        relabelFrom = null,
      ),
      decoded.pieces[0],
    )
    assertEquals(PieceThickness.Rough(Nominal.FOUR_QUARTER), decoded.pieces[1].size.thickness)
    assertEquals(inch(6, 1, 4), decoded.pieces[1].size.width)
    assertEquals(null, decoded.pieces[0].relabelFrom)
    assertEquals(2, RACK_SCHEMA_VERSION)
  }

  @Test
  fun duplicateIdsRefused() {
    assertFailsWith<IllegalArgumentException> { Rack(listOf(child, child)) }
    val twice = encode(Rack(listOf(child, child.copy(id = "c2")))).replace("\"c2\"", "\"c\"")
    assertFailsWith<IllegalArgumentException> { decode(twice) }
  }

  @Test
  fun duplicateLabelsAccepted() {
    val again = child.copy(id = "c2")
    assertEquals(listOf(child, again), decode(encode(Rack(listOf(child, again)))).pieces)
  }

  @Test
  fun danglingParentAccepted() {
    assertEquals("p", decode(encode(Rack(listOf(child)))).pieces.single().parentId)
  }

  @Test
  fun outOfBoundsSizeAccepted() {
    val wide = child.copy(size = child.size.copy(width = inch(30)))
    assertEquals(inch(30), decode(encode(Rack(listOf(wide)))).pieces.single().size.width)
  }

  @Test
  fun unknownKeysAreIgnored() {
    // A key this build doesn't know, such as settings (the shop profile holds them), is skipped,
    // so the pieces in such a file still read.
    val text = """{ "pieces": [], "codes": {}, "settings": { "shortestWorthKeeping": 1 } }"""
    assertEquals(Rack(), decode(text))
  }
}
