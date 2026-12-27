package com.jaygindin.graincraft.app.ui.settings

import com.jaygindin.graincraft.app.sync.FileHealth
import com.jaygindin.graincraft.app.sync.FileProblem
import com.jaygindin.graincraft.app.sync.JoinPreview
import com.jaygindin.graincraft.app.sync.RackPreview
import com.jaygindin.graincraft.app.sync.ShopChoice
import com.jaygindin.graincraft.app.sync.SyncEvent
import com.jaygindin.graincraft.app.sync.SyncPaths
import com.jaygindin.graincraft.app.sync.SyncProgress
import com.jaygindin.graincraft.app.sync.SyncStatus
import com.jaygindin.graincraft.app.testutil.inch
import com.jaygindin.graincraft.app.testutil.stockPiece
import com.jaygindin.graincraft.app.testutil.surfaced
import com.jaygindin.graincraft.core.design.FlatteningMethod
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.stock.PieceLabel
import com.jaygindin.graincraft.core.sync.FieldChoice
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.LengthUnit
import com.jaygindin.graincraft.core.units.UnitFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

private val INCHES = UnitFormatter(LengthUnit.INCH, FractionPrecision.THIRTY_SECOND)

private fun nm(length: Length): JsonElement = JsonPrimitive(length.nanometres)

private val KERF =
  FieldChoice(listOf("kerf"), nm(Length.inches(0, 1, 8)), nm(Length.inches(0, 3, 32)))

private fun change(name: String) = FieldChoice(listOf(name), JsonPrimitive(1), JsonPrimitive(2))

class SyncNoticeTest {
  private fun notice(event: SyncEvent) =
    syncNotice(event, "Phone", "computer", INCHES) { id -> "Zebrawood".takeIf { id == "custom-1" } }

  private fun chosen(vararg choices: FieldChoice, keptHere: Boolean = false) =
    notice(SyncEvent.FieldsChosen(SyncPaths.SHOP, choices.toList(), "Laptop", keptHere))

  @Test
  fun oneChoiceNamesBothValuesAndWhoMadeThem() {
    assertEquals("Saw kerf is now 1/8\", changed on Laptop. Phone had 3/32\".", chosen(KERF))
    assertEquals(
      "Saw kerf is now 1/8\", changed on Phone. Laptop had 3/32\".",
      chosen(KERF, keptHere = true),
    )
    assertEquals(
      "Saw kerf is now 1/8\", changed on Phone. Another device had 3/32\".",
      notice(SyncEvent.FieldsChosen(SyncPaths.SHOP, listOf(KERF), null, keptHere = true)),
    )
  }

  @Test
  fun manyChoicesAreOneNotice() {
    assertEquals(
      "Changed on both Phone and Laptop: Saw kerf, End trim. The newer changes were kept.",
      chosen(KERF, change("endTrim")),
    )
    assertEquals(
      "Changed on both Phone and Laptop: Saw kerf, End trim, Cut depth and 2 more. " +
        "The newer changes were kept.",
      chosen(
        KERF,
        change("endTrim"),
        change("maxCutDepth"),
        change("resawCleanup"),
        change("minPanelLength"),
      ),
    )
  }

  @Test
  fun woodsAreNamedOnceEach() {
    val choices =
      listOf("custom-1" to "name", "custom-1" to "oily", "gone" to "oily").map { (id, field) ->
        FieldChoice(listOf(id, field), JsonPrimitive(1), JsonPrimitive(2))
      }
    assertEquals(
      "Changed on both Phone and Laptop: Zebrawood, a custom wood. The newer changes were kept.",
      notice(SyncEvent.FieldsChosen(SyncPaths.WOODS, choices, "Laptop")),
    )
  }

  @Test
  fun rackPiecesAreNamedByTheirLabels() {
    val choice = FieldChoice(listOf("WAL 4", "location"), JsonPrimitive("a"), JsonPrimitive("b"))
    assertEquals(
      "Changed on both Phone and Laptop: WAL 4. The newer changes were kept.",
      notice(SyncEvent.FieldsChosen(SyncPaths.RACK, listOf(choice), "Laptop")),
    )
  }

  @Test
  fun aNewLabelSaysWhatToWriteOnTheBoard() {
    fun piece(from: Int, to: Int) =
      stockPiece("p$to", "WAL $to", "black-walnut", surfaced(inch(1), inch(3), inch(20)))
        .copy(relabelFrom = PieceLabel("WAL", listOf(from)))
    assertEquals(
      "Relabel this board: WAL 15 is now WAL 17.",
      notice(SyncEvent.Relabelled(listOf(piece(15, 17)))),
    )
    assertEquals(
      "Relabel these boards: WAL 1 is now WAL 5, WAL 2 is now WAL 6, WAL 3 is now WAL 7 " +
        "and 1 more.",
      notice(SyncEvent.Relabelled((1..4).map { piece(it, it + 4) })),
    )
  }

  @Test
  fun joiningSpeaksOfTheRack() {
    fun text(here: Int, there: Int, rack: RackPreview) =
      combinedText(JoinPreview(here, there, emptyList(), ShopChoice.REMOTE, rack), "computer")
    assertEquals(
      "Drive has 12 boards and this computer has 5. They will be combined. " +
        "3 rack pieces will need new labels.",
      text(5, 12, RackPreview(4, 6, 3)),
    )
    assertEquals(
      "Drive has 1 rack piece and this computer has 2. They will be combined. " +
        "1 rack piece will need a new label.",
      text(0, 0, RackPreview(2, 1, 1)),
    )
    assertEquals(
      "Drive has 1 board and this computer has 1. They will be combined.",
      text(1, 1, RackPreview(0, 4, 0)),
    )
  }

  @Test
  fun aCopySaysWhatThisVersionIsCalled() {
    assertEquals(
      "“Walnut (small)” was also changed on another device. " +
        "This device's version is now “Walnut (small) (from Phone)”.",
      notice(SyncEvent.CopyKept("a", "b", "Walnut (small) (from Phone)")),
    )
  }

  @Test
  fun stoppingSaysWhatTheOwnerHasToDo() {
    assertEquals(
      "Google Drive is full, so your changes stay on this computer.",
      notice(SyncEvent.Stopped(SyncStatus.StorageFull)),
    )
    assertEquals(
      "Your GrainCraft Studio folder is missing from Google Drive. " +
        "Open Settings to choose what to do.",
      notice(SyncEvent.Stopped(SyncStatus.FolderMissing)),
    )
  }
}

class FieldTextTest {
  private val formatter = UnitFormatter(LengthUnit.INCH, FractionPrecision.SIXTEENTH)

  private fun shown(path: List<String>, value: JsonElement) =
    fieldValues(FieldChoice(path, value, JsonNull), formatter).first

  private fun value(name: String, value: JsonElement) = shown(listOf(name), value)

  @Test
  fun everyShopSettingHasANameAndAReadableValue() {
    val profile = Json.encodeToJsonElement(ShopProfile()).jsonObject
    for ((name, field) in profile) {
      val paths =
        if (field is JsonObject) field.map { (key, v) -> listOf(name, key) to v }
        else listOf(listOf(name) to field)
      for ((path, v) in paths) {
        assertNotEquals(path.first(), fieldLabel(path))
        assertEquals(false, "null" in fieldLabel(path) || "()" in fieldLabel(path), "$path")
        assertEquals(
          false,
          Regex("[0-9]{4}|[A-Z]_").containsMatchIn(shown(path, v)),
        )
      }
    }
  }

  @Test
  fun valuesReadAsTheScreensShowThem() {
    assertEquals("none", value("planerMaxWidth", JsonNull))
    assertEquals("13\"", value("planerMaxWidth", nm(Length.inches(13))))
    assertEquals("30%", value("millingWaste", JsonPrimitive(0.30)))
    assertEquals("45°", value("maxBladeTiltDegrees", JsonPrimitive(45.0)))
    assertEquals("22.5°", value("maxBladeTiltDegrees", JsonPrimitive(22.5)))
    assertEquals("Router sled", value("endGrainFlattening", JsonPrimitive("ROUTER_SLED")))
    assertEquals("Titebond III", value("glue", JsonPrimitive("Titebond III")))
    assertEquals("Metric", value("units", Json.encodeToJsonElement(LengthUnit.MILLIMETRE)))
    val fine = Json.encodeToJsonElement(FractionPrecision.THIRTY_SECOND)
    assertEquals("1/32\"", value("precision", fine))
    val coarse = Json.encodeToJsonElement(FractionPrecision.SIXTEENTH)
    assertEquals("1/16\"", value("precision", coarse))
    assertEquals(
      "End-grain allowance (Drum sander)",
      fieldLabel(listOf("endGrainFlattenAllowance", FlatteningMethod.DRUM_SANDER.name)),
    )
    assertEquals("Surfaced 4/4 stock", fieldLabel(listOf("surfacedThickness", "FOUR_QUARTER")))
  }

  @Test
  fun lengthsThatRoundToTheSameTextAreShownFiner() {
    fun both(a: Length, b: Length, unit: LengthUnit = LengthUnit.INCH) =
      fieldValues(
        FieldChoice(listOf("kerf"), nm(a), nm(b)),
        UnitFormatter(unit, FractionPrecision.SIXTEENTH),
      )
    val eighth = Length.inches(0, 1, 8)
    assertEquals("1/8\"" to "1/16\"", both(eighth, Length.inches(0, 1, 16)))
    assertEquals("1/8\"" to "3/32\"", both(eighth, Length.inches(0, 3, 32)))
    assertEquals("""1/8" (0.125")""" to """1/8" (0.118")""", both(eighth, Length(3_000_000)))
    val metric = LengthUnit.MILLIMETRE
    assertEquals("3.2 mm" to "3.0 mm", both(eighth, Length(3_000_000), metric))
    assertEquals(
      """1/8" (0.125")""" to """1/8" (0.126")""",
      both(eighth, Length(3_200_000), metric),
    )
  }
}

class StorageTextTest {
  private fun upToDate(minutesAgo: Long) =
    statusText(SyncProgress(SyncStatus.UpToDate(0, emptyList())), minutesAgo * 60_000, "computer")

  @Test
  fun theLastSyncIsCountedInMinutesThenHours() {
    assertEquals("Up to date, just now", upToDate(0))
    assertEquals("Up to date, 1 minute ago", upToDate(1))
    assertEquals("Up to date, 59 minutes ago", upToDate(59))
    assertEquals("Up to date, 1 hour ago", upToDate(60))
    assertEquals("Up to date, 3 hours ago", upToDate(200))
  }

  @Test
  fun everyStateHasItsWords() {
    fun text(status: SyncStatus) = statusText(SyncProgress(status), 0, "computer")
    assertEquals("Syncing", text(SyncStatus.Syncing))
    assertEquals("Google Drive is full", text(SyncStatus.StorageFull))
    assertEquals(
      "Another open GrainCraft Studio is syncing",
      statusText(SyncProgress(SyncStatus.Idle, elsewhere = true), 0, "computer"),
    )
  }

  @Test
  fun filesLeftAloneAreNamed() {
    val newer = listOf(SyncPaths.SHOP, SyncPaths.design("a"), SyncPaths.design("b"))
    val problems =
      newer.map { FileProblem(it, FileHealth.NEWER) } +
        FileProblem(SyncPaths.WOODS, FileHealth.DAMAGED)
    assertEquals(
      listOf(
        "Update GrainCraft Studio to sync your shop setup",
        "Update GrainCraft Studio to sync your boards",
        "Not synced because it can't be read: custom-woods.json",
      ),
      problemTexts(problems),
    )
  }
}
