package com.jaygindin.graincraft.app.data

import com.jaygindin.graincraft.app.sync.StorageSettings
import com.jaygindin.graincraft.app.ui.theme.ThemeChoice
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.LengthUnit
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** The theme and window belong to one device, so they are kept apart from the shared settings. */
class DeviceSettingsTest : StoreTestBase() {
  private val settingsFile: Path = root.resolve("settings.json")
  private val deviceFile: Path = root.resolve("device.json")
  private val window = WindowPlacement(1, 2, 3, 4)
  private val custom =
    AppSettings(
      LengthUnit.MILLIMETRE,
      FractionPrecision.THIRTY_SECOND,
      ThemeChoice.DARK,
      window,
    )

  private fun keysOf(file: Path) = Json.parseToJsonElement(file.readText()).jsonObject.keys

  @Test
  fun savingSplitsSharedAndDeviceSettings() =
    runBlocking<Unit> {
      store.saveSettings(custom)
      assertEquals(setOf("schemaVersion", "units", "precision"), keysOf(settingsFile))
      val device = setOf("schemaVersion", "theme", "window", "account", "deviceName")
      assertEquals(device, keysOf(deviceFile))
      assertEquals(custom, store.loadSettings())
    }

  @Test
  fun olderSettingsFileKeepsItsThemeAndWindow() =
    runBlocking<Unit> {
      settingsFile.writeText(
        """
        {"schemaVersion": 1, "units": "MILLIMETRE", "precision": "THIRTY_SECOND", "theme": "DARK",
         "window": {"x": 1, "y": 2, "width": 3, "height": 4}}
        """,
      )
      assertEquals(custom, store.loadSettings())
      store.saveSettings(custom)
      assertEquals(custom, store.loadSettings())
    }

  @Test
  fun storageAndTheOtherDeviceSettingsKeepEachOther() =
    runBlocking<Unit> {
      val storage = StorageSettings("owner@example.com", "Shed")
      settingsFile.writeText("""{"schemaVersion": 1, "theme": "DARK"}""")
      store.saveStorage(storage)
      assertEquals(ThemeChoice.DARK, store.loadSettings().theme)
      store.saveSettings(custom)
      assertEquals(storage, store.loadStorage())
      store.saveStorage(StorageSettings())
      assertEquals(custom, store.loadSettings())
      assertEquals(StorageSettings(), store.loadStorage())
    }

  @Test
  fun deviceFileWinsOverAnOldThemeInSettings() =
    runBlocking<Unit> {
      settingsFile.writeText("""{"schemaVersion": 1, "units": "MILLIMETRE", "theme": "LIGHT"}""")
      deviceFile.writeText("""{"schemaVersion": 1, "theme": "DARK"}""")
      assertEquals(
        AppSettings(units = LengthUnit.MILLIMETRE, theme = ThemeChoice.DARK),
        store.loadSettings(),
      )
    }

  @Test
  fun unreadableDeviceFileLeavesUnitsAlone() =
    runBlocking<Unit> {
      store.saveSettings(custom)
      deviceFile.writeText("{")
      assertEquals(custom.copy(theme = ThemeChoice.SYSTEM, window = null), store.loadSettings())
      assertFalse(deviceFile.exists())
      assertTrue(root.resolve("device.unreadable-$now.json").exists())
      assertEquals(
        listOf(
          "Couldn't read your device settings; it was kept as device.unreadable-$now.json",
        ),
        store.notices.pending.value,
      )
    }
}
