package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.app.testutil.InMemoryRemote
import com.jaygindin.graincraft.app.testutil.TestDevice
import com.jaygindin.graincraft.core.design.WorkspaceJson
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.Nominal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

abstract class SyncSettingsBase {
  protected var now = 1_000_000L
  protected val remote = InMemoryRemote(refusesStaleWrites = false)
  protected val laptop = TestDevice("Laptop", remote) { now }
  protected val phone = TestDevice("Phone", remote) { now }
  protected val sixteenth = Length.inches(0, 1, 16)
  protected val quarter = Length.inches(0, 1, 4)

  protected fun shopText(profile: ShopProfile): String {
    val fields =
      WorkspaceJson.json.encodeToJsonElement(ShopProfile.serializer(), profile).jsonObject
    return JsonObject(mapOf("schemaVersion" to JsonPrimitive(2)) + fields).toString()
  }

  protected fun TestDevice.saveShop(profile: ShopProfile) = put(SyncPaths.SHOP, shopText(profile))

  protected val TestDevice.shop: ShopProfile
    get() =
      WorkspaceJson.json.decodeFromString(
        ShopProfile.serializer(),
        files.files.getValue(SyncPaths.SHOP).text,
      )

  protected suspend fun settle() {
    repeat(3) {
      now += 600_000
      laptop.sync()
      phone.sync()
    }
    for (path in listOf(SyncPaths.SHOP, SyncPaths.WOODS, SyncPaths.SETTINGS)) assertEquals(
      laptop.files.files[path]?.text,
      phone.files.files[path]?.text,
    )
  }

  protected suspend fun agreeOn(profile: ShopProfile) {
    laptop.saveShop(profile)
    laptop.join(ShopChoice.THIS_DEVICE)
    phone.join()
    settle()
  }
}

/** The shop profile, app settings and custom woods of devices that have joined. */
class SyncSettingsTest : SyncSettingsBase() {
  @Test
  fun differentShopSettingsAreBothKept() = runTest {
    agreeOn(ShopProfile())
    laptop.saveShop(ShopProfile(kerf = sixteenth))
    phone.saveShop(ShopProfile(glue = "Hide glue"))
    settle()
    assertEquals(ShopProfile(kerf = sixteenth, glue = "Hide glue"), phone.shop)
  }

  @Test
  fun theLaterChangeWinsHoweverLateItIsUploaded() = runTest {
    agreeOn(ShopProfile())
    laptop.recordEvents(backgroundScope)
    phone.saveShop(ShopProfile(kerf = quarter))
    now += 1000
    laptop.saveShop(ShopProfile(kerf = sixteenth))
    now += 1000
    // The older change goes up first, long after both were made.
    phone.sync()
    laptop.sync()
    settle()
    assertEquals(sixteenth, phone.shop.kerf)
    val event = assertIs<SyncEvent.FieldsChosen>(laptop.events.single())
    assertEquals(listOf("kerf"), event.choices.single().path)
    assertEquals("Phone", event.device)
    assertTrue(event.keptHere)
  }

  @Test
  fun aChangeMadeEarlierLosesEvenWhenUploadedLast() = runTest {
    agreeOn(ShopProfile())
    laptop.recordEvents(backgroundScope)
    laptop.saveShop(ShopProfile(kerf = sixteenth))
    now += 1000
    phone.saveShop(ShopProfile(kerf = quarter))
    now += 1000
    phone.sync()
    laptop.sync()
    settle()
    assertEquals(quarter, laptop.shop.kerf)
    assertFalse(assertIs<SyncEvent.FieldsChosen>(laptop.events.single()).keptHere)
  }

  @Test
  fun anOlderAppNeverLowersTheVersionOrDropsFields() = runTest {
    laptop.put(SyncPaths.SETTINGS, """{"schemaVersion":2,"units":"INCH","later":1}""")
    laptop.join()
    phone.recordEvents(backgroundScope)
    phone.put(SyncPaths.SETTINGS, """{"schemaVersion":1,"units":"INCH"}""")
    phone.join()
    assertEquals(emptyList(), phone.events, "the file version is no choice of the owner's")
    phone.put(SyncPaths.SETTINGS, """{"schemaVersion":1,"units":"MILLIMETRE"}""")
    settle()
    assertEquals(
      Json.parseToJsonElement("""{"schemaVersion":2,"units":"MILLIMETRE","later":1}"""),
      Json.parseToJsonElement(laptop.files.files.getValue(SyncPaths.SETTINGS).text),
    )
  }

  @Test
  fun aShopFileMissingOnEitherSideIsCopiedBack() = runTest {
    agreeOn(ShopProfile(kerf = sixteenth))
    phone.files.files.remove(SyncPaths.SHOP)
    settle()
    assertEquals(sixteenth, phone.shop.kerf)
    remote.files.remove(SyncPaths.SHOP)
    settle()
    assertTrue(SyncPaths.SHOP in remote.files)
  }

  @Test
  fun aProfileStartedAfterAnUnreadableOneGivesWay() = runTest {
    agreeOn(ShopProfile(kerf = sixteenth, glue = "Hide glue"))
    val fresh = LocalFile(shopText(ShopProfile(kerf = quarter)), now + 1, setAside = true)
    phone.files.files[SyncPaths.SHOP] = fresh
    settle()
    assertEquals(ShopProfile(kerf = sixteenth, glue = "Hide glue"), laptop.shop)
  }

  @Test
  fun aProfileThatHappensToEqualTheAgreedOneIsNotAlwaysSetAside() = runTest {
    agreeOn(ShopProfile())
    val file = phone.files.files.getValue(SyncPaths.SHOP)
    phone.files.files[SyncPaths.SHOP] = file.copy(setAside = true)
    phone.sync()
    val edited = LocalFile(shopText(ShopProfile(kerf = quarter)), now + 1)
    val setAside = phone.files.files.getValue(SyncPaths.SHOP).setAside
    phone.files.files[SyncPaths.SHOP] = edited.copy(setAside = setAside)
    settle()
    assertEquals(quarter, laptop.shop.kerf)
  }

  @Test
  fun aChangeSavedDuringTheSyncJoinsTheOthers() = runTest {
    agreeOn(ShopProfile())
    laptop.saveShop(ShopProfile(kerf = sixteenth))
    laptop.sync()
    phone.saveShop(ShopProfile(minPanelLength = quarter))
    phone.files.beforeReplace = {
      phone.saveShop(ShopProfile(minPanelLength = quarter, glue = "Hide glue"))
    }
    phone.sync()
    settle()
    val all = ShopProfile(kerf = sixteenth, minPanelLength = quarter, glue = "Hide glue")
    assertEquals(all, laptop.shop)
  }

  @Test
  fun tableEntriesAreCombinedOneByOne() = runTest {
    val start = ShopProfile().surfacedThickness
    agreeOn(ShopProfile())
    laptop.saveShop(ShopProfile(surfacedThickness = start + (Nominal.FOUR_QUARTER to quarter)))
    phone.saveShop(ShopProfile(surfacedThickness = start + (Nominal.SIX_QUARTER to sixteenth)))
    settle()
    val both = start + (Nominal.FOUR_QUARTER to quarter) + (Nominal.SIX_QUARTER to sixteenth)
    assertEquals(both, laptop.shop.surfacedThickness)
  }

  @Test
  fun aMissingFolderIsNoticedWithoutAnyBoards() = runTest {
    agreeOn(ShopProfile())
    remote.files.clear()
    remote.folderExists = false
    phone.sync()
    assertEquals(SyncStatus.FolderMissing, phone.engine.status.value)
  }

  @Test
  fun customWoodsAreCombinedOneByOne() = runTest {
    fun woods(vararg names: String) =
      names.joinToString(",", """{"schemaVersion":1,"woods":[""", "]}") {
        """{"id":"$it","name":"$it"}"""
      }
    laptop.put(SyncPaths.WOODS, woods("olive", "elm"))
    laptop.join()
    phone.join()
    laptop.put(SyncPaths.WOODS, woods("olive", "elm", "yew"))
    // The oldest version of this file was a bare list.
    phone.put(SyncPaths.WOODS, """[{"id":"olive","name":"olive"},{"id":"ash","name":"ash"}]""")
    settle()
    val text = laptop.files.files.getValue(SyncPaths.WOODS).text
    val names = Regex("""name": *"(\w+)""").findAll(text).map { it.groupValues[1] }.toList()
    assertEquals(listOf("olive", "ash", "yew"), names)
  }
}

/** Shop changes that another device's upload replaced at the provider. */
class SyncSettingsOverwriteTest : SyncSettingsBase() {
  @Test
  fun everyQuickSaveIsRepaired() = runTest {
    agreeOn(ShopProfile())
    phone.saveShop(ShopProfile(glue = "Hide glue"))
    remote.inTheGap = {
      laptop.saveShop(ShopProfile(kerf = sixteenth))
      laptop.sync()
      laptop.saveShop(ShopProfile(kerf = sixteenth, minPanelLength = quarter))
      laptop.sync()
    }
    phone.sync()
    settle()
    val all = ShopProfile(kerf = sixteenth, minPanelLength = quarter, glue = "Hide glue")
    assertEquals(all, laptop.shop)
  }

  @Test
  fun aChangeMadeKnowingTheFirstSaveCounts() = runTest {
    agreeOn(ShopProfile())
    laptop.saveShop(ShopProfile(kerf = sixteenth))
    laptop.sync()
    phone.sync()
    // The phone undoes the kerf it saw, over a save it did not see.
    phone.saveShop(ShopProfile())
    remote.inTheGap = {
      laptop.saveShop(ShopProfile(kerf = sixteenth, glue = "Hide glue"))
      laptop.sync()
    }
    phone.sync()
    settle()
    assertEquals(ShopProfile(glue = "Hide glue"), laptop.shop)
  }

  @Test
  fun anOverwrittenShopChangeIsRepaired() = runTest {
    agreeOn(ShopProfile())
    laptop.saveShop(ShopProfile(kerf = sixteenth))
    phone.saveShop(ShopProfile(glue = "Hide glue"))
    remote.inTheGap = { laptop.sync() }
    phone.sync()
    settle()
    assertEquals(ShopProfile(kerf = sixteenth, glue = "Hide glue"), laptop.shop)
  }
}

/** What joining does to what both sides already have. */
class SyncJoinTest : SyncSettingsBase() {
  @Test
  fun joiningPreviewsWhatItWouldDoAndWritesNothing() = runTest {
    laptop.save("a", "One")
    laptop.save("b", "Two")
    laptop.saveShop(ShopProfile(kerf = sixteenth))
    laptop.join(ShopChoice.THIS_DEVICE)
    phone.save("c", "Three")
    phone.saveShop(ShopProfile(kerf = quarter))
    val writes = remote.writes
    val preview = phone.engine.previewJoin()
    assertEquals(1 to 2, preview.boardsHere to preview.boardsThere)
    assertEquals(listOf(listOf("kerf")), preview.shopDifferences.map { it.path })
    assertEquals(
      JsonPrimitive(quarter.nanometres) to JsonPrimitive(sixteenth.nanometres),
      preview.shopDifferences.single().let { it.kept to it.dropped },
    )
    assertEquals(writes, remote.writes)
  }

  @Test
  fun joiningKeepsEveryBoardAndTheChosenShop() = runTest {
    laptop.save("a", "One")
    laptop.saveShop(ShopProfile(kerf = sixteenth))
    laptop.put(SyncPaths.SETTINGS, """{"units":"MILLIMETRE"}""")
    laptop.join(ShopChoice.THIS_DEVICE)
    now += 1000
    phone.save("c", "Three")
    phone.saveShop(ShopProfile(kerf = quarter))
    phone.put(SyncPaths.SETTINGS, """{"units":"INCH"}""")
    val replaced = shopText(ShopProfile(kerf = sixteenth))
    phone.join(ShopChoice.THIS_DEVICE)
    assertEquals(mapOf("shop-profile.replaced-$now.json" to replaced), phone.files.beside.toMap())
    assertEquals(null, phone.states.state.joining, "joining is over")
    settle()
    assertEquals(listOf("One", "Three"), laptop.boards)
    assertEquals(quarter, laptop.shop.kerf)
    assertTrue("MILLIMETRE" in phone.files.files.getValue(SyncPaths.SETTINGS).text)
  }

  @Test
  fun aShopProfileNobodyEditedGivesWayWithoutAsking() = runTest {
    laptop.saveShop(ShopProfile(kerf = sixteenth))
    laptop.join(ShopChoice.THIS_DEVICE)
    phone.saveShop(ShopProfile())
    val preview = phone.engine.previewJoin()
    assertEquals(emptyList(), preview.shopDifferences)
    assertEquals(ShopChoice.REMOTE, preview.shopChoice)
    phone.join(preview.shopChoice)
    assertEquals(sixteenth, phone.shop.kerf)
    assertTrue(phone.files.beside.isEmpty())
  }

  @Test
  fun anUneditedProfileAtTheProviderGivesWayToo() = runTest {
    laptop.saveShop(ShopProfile())
    laptop.join(ShopChoice.THIS_DEVICE)
    phone.saveShop(ShopProfile(kerf = quarter))
    assertEquals(ShopChoice.THIS_DEVICE, phone.engine.previewJoin().shopChoice)
  }
}
