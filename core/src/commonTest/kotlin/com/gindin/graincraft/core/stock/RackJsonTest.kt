package com.gindin.graincraft.core.stock

import com.gindin.graincraft.core.design.WorkspaceJson
import com.gindin.graincraft.core.fabrication.PartOrientation
import com.gindin.graincraft.core.recipe.BevelRip
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.units.Nominal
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
      cutAtMillis = 1_798_000_000_001,
      checkLeftovers = true,
    )

  private val rack =
    Rack(
      listOf(parent, child),
      codes = mapOf("custom-olive" to "OLIV"),
    )

  /** One strip, which the piece given holds. */
  private fun build(id: String, piece: String) =
    BoardBuild(
      id,
      designId = "d$id",
      designName = "Walnut end grain",
      startedAtMillis = 1_798_000_000_000,
      strips =
        listOf(
          StripNeed(
            4,
            "black-walnut",
            inch(1, 1, 2),
            inch(1, 9, 16),
            inch(23),
            PartOrientation.CHEAPEST,
            listOf("A", "B"),
            laminated = true,
            bevel = BevelRip(30.0, inch(1), stockOnEdge = true, depth = inch(2)),
          ),
        ),
      pieces =
        mapOf(
          piece to
            BuildPiece(
              listOf(PlanSection(inch(23), listOf(PlacedStrip(4, inch(1, 9, 16), inch(1, 1, 2))))),
              1_798_000_000_002,
              pieceCutAtMillis = 1_798_000_000_001,
            ),
        ),
    )

  @Test
  fun roundTripsABuild() {
    val held = build("one", "p")
    val sections = held.pieces.getValue("p").sections
    val cuts =
      listOf(
        BuildCut("k1", "c", child.size, sections, held.strips, 6, 7),
        BuildCut("k2", "c", child.size, sections, held.strips, 7, 8, spoiled = setOf(4)),
      )
    val lost = held.pieces.getValue("p").copy(lost = LostReason.CLAIMED_ELSEWHERE)
    val full = held.copy(builtAtMillis = 9, pieces = held.pieces + ("x" to lost), cuts = cuts)
    val withBuilds = rack.copy(builds = listOf(full, build("two", "c")))
    assertEquals(withBuilds, decode(encode(withBuilds)))
  }

  /** Written by hand from a version 2 file, so that it stays what that version wrote. */
  @Test
  fun aVersion2FileLoadsWithNoBuilds() {
    val text =
      """
      {
        "schemaVersion": 2,
        "pieces": [
          {
            "id": "a1",
            "label": { "code": "WAL", "numbers": [14] },
            "woodId": "black-walnut",
            "thickness": { "type": "rough", "nominal": "EIGHT_QUARTER" },
            "width": 158750000,
            "length": 1270000000,
            "location": "top rack",
            "pricePerBoardFoot": null,
            "note": "",
            "addedAtMillis": 1798000000000,
            "parentId": null,
            "keptAnyway": false,
            "removed": null,
            "relabelFrom": { "code": "WAL", "numbers": [12] }
          },
          {
            "id": "a2",
            "label": { "code": "WAL", "numbers": [14, 1] },
            "woodId": "black-walnut",
            "thickness": { "type": "surfaced", "thickness": 20637500 },
            "width": 63500000,
            "length": 508000000,
            "location": "",
            "pricePerBoardFoot": 1450,
            "note": "figured",
            "addedAtMillis": 1798000000001,
            "parentId": "a1",
            "keptAnyway": true,
            "removed": { "atMillis": 1798000000002, "reason": "USED", "note": "" },
            "relabelFrom": null
          }
        ],
        "codes": { "custom-olive": "OLIV" }
      }
      """
    val loaded = decode(text)
    assertEquals(emptyList(), loaded.builds)
    assertEquals(PlanExamples.wal14.size, loaded.pieces[0].size)
    assertEquals(PieceLabel("WAL", listOf(12)), loaded.pieces[0].relabelFrom)
    assertEquals(Removal(1_798_000_000_002, RemovalReason.USED), loaded.pieces[1].removed)
    assertEquals(listOf(null, null), loaded.pieces.map { it.cutAtMillis })
    assertEquals(listOf(false, false), loaded.pieces.map { it.checkLeftovers })
    assertEquals(mapOf("custom-olive" to "OLIV"), loaded.codes)
  }

  @Test
  fun twoBuildsClaimingOnePieceLoad() {
    val both = rack.copy(builds = listOf(build("one", "p"), build("two", "p")))
    assertEquals(both, decode(encode(both)))
  }

  @Test
  fun buildsNamingUnknownPiecesAndStripsLoad() {
    val odd = build("one", "nowhere").copy(strips = emptyList())
    assertEquals(listOf(odd), decode(encode(rack.copy(builds = listOf(odd)))).builds)
  }

  @Test
  fun twoBuildsWithOneIdAreUnreadable() {
    val text = encode(rack.copy(builds = listOf(build("one", "p"), build("two", "p"))))
    val twice = text.replace("\"two\"", "\"one\"")
    assertFailsWith<IllegalArgumentException> { decode(twice) }
  }

  @Test
  fun aSectionWithNoStripsIsLeftOutOnLoading() {
    val good = build("one", "p")
    val held = good.pieces.getValue("p")
    val empty = PlanSection(inch(5), emptyList())
    val holed = held.copy(sections = listOf(empty) + held.sections + empty)
    val cut = BuildCut("k", "p", parent.size, held.sections, good.strips, 6, 7)
    val holedCut = cut.copy(sections = held.sections + empty)
    val odd = good.copy(pieces = mapOf("p" to holed), cuts = listOf(holedCut))
    val file = encode(rack.copy(builds = listOf(odd)))
    assertEquals(listOf(good.copy(cuts = listOf(cut))), decode(file).builds)
  }

  @Test
  fun aSpoiledStripThatTheCutDoesNotHaveStillLoads() {
    val good = build("one", "p")
    val sections = good.pieces.getValue("p").sections
    val cut = BuildCut("k", "p", parent.size, sections, good.strips, 6, 7)
    val odd = good.copy(cuts = listOf(cut.copy(spoiled = setOf(77))), pieces = emptyMap())
    val loaded = decode(encode(rack.copy(builds = listOf(odd)))).builds.single()
    assertEquals(setOf(4), loaded.held(loaded.cuts.single()))
    assertEquals(emptyList(), loaded.missing())
  }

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
        "cutAtMillis",
        "checkLeftovers",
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
        cutAtMillis = null,
        checkLeftovers = false,
      ),
      decoded.pieces[0],
    )
    assertEquals(PieceThickness.Rough(Nominal.FOUR_QUARTER), decoded.pieces[1].size.thickness)
    assertEquals(inch(6, 1, 4), decoded.pieces[1].size.width)
    assertEquals(null, decoded.pieces[0].relabelFrom)
    assertEquals(3, RACK_SCHEMA_VERSION)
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
