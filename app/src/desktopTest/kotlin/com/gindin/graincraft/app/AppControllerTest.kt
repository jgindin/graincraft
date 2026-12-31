package com.gindin.graincraft.app

import com.gindin.graincraft.app.data.AppSettings
import com.gindin.graincraft.app.data.WindowPlacement
import com.gindin.graincraft.app.data.WorkspaceStore
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.ui.editor.EditorInputs
import com.gindin.graincraft.app.ui.editor.GatedStore
import com.gindin.graincraft.app.ui.editor.editor
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import com.gindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.gindin.graincraft.app.ui.settings.SettingsViewModel
import com.gindin.graincraft.app.ui.shop.ShopViewModel
import com.gindin.graincraft.app.ui.theme.ThemeChoice
import com.gindin.graincraft.core.shop.ShopProfile
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Closing the window: the open design and the window placement are written before exit. */
@OptIn(ExperimentalCoroutinesApi::class)
class AppControllerTest {
  private val placement = WindowPlacement(40, 60, 1300, 820)

  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun closeWritesTheOpenDesignAndThePlacement() = runTest {
    val store = FakeWorkspaceStore(settings = AppSettings(theme = ThemeChoice.DARK))
    val editor = editor(PreviewExamples.a, EditorInputs(store = store))
    val controller = AppController()
    controller.openEditor = editor
    controller.settings = SettingsViewModel(store)
    editor.edit { it.copy(finished = it.finished.copy(width = inch(14))) }

    controller.prepareToClose(placement)

    assertEquals(inch(14), store.designs.getValue(PreviewExamples.a.id).finished.width)
    // The placement joins the settings already there rather than replacing them.
    assertEquals(AppSettings(theme = ThemeChoice.DARK, window = placement), store.settings)
  }

  @Test
  fun closeKeepsAThemeChosenJustBefore() = runTest {
    val store = FakeWorkspaceStore()
    val settings = SettingsViewModel(store)
    val controller = AppController()
    controller.settings = settings

    settings.update(settings.settings.value.copy(theme = ThemeChoice.LIGHT))
    controller.prepareToClose(placement)

    assertEquals(AppSettings(theme = ThemeChoice.LIGHT, window = placement), store.settings)
  }

  @Test
  fun aStuckDiskDoesNotHoldTheCloseForever() = runTest {
    val gated = GatedStore()
    val editor = editor(PreviewExamples.a, EditorInputs(store = gated))
    val controller = AppController()
    controller.openEditor = editor
    controller.settings = SettingsViewModel(gated.inner)
    editor.edit { it.copy(finished = it.finished.copy(width = inch(14))) }

    controller.prepareToClose(placement)

    assertTrue(currentTime >= CLOSE_TIMEOUT_MILLIS, "gave up after $currentTime ms")
    assertTrue(gated.inner.designs.isEmpty())
    // The placement is still written, so the window opens where it was.
    assertEquals(placement, gated.inner.settings.window)
  }

  @Test
  fun closeWaitsForTheShopProfileToBeWritten() = runTest {
    val inner = FakeWorkspaceStore()
    val slow =
      object : WorkspaceStore by inner {
        override suspend fun saveShopProfile(p: ShopProfile, basedOn: ShopProfile?): ShopProfile {
          delay(100)
          return inner.saveShopProfile(p, basedOn)
        }
      }
    val shop = ShopViewModel(slow)
    val controller = AppController()
    controller.shop = shop
    // The typing is committed as the window closes.
    controller.commitTyping = { shop.update { it.copy(kerf = inch(0, 3, 32)) } }

    controller.prepareToClose(null)

    assertEquals(inch(0, 3, 32), inner.shopProfile.kerf)
  }

  @Test
  fun closeWithNothingOpenStillSavesThePlacement() = runTest {
    val store = FakeWorkspaceStore()
    val controller = AppController()
    controller.settings = SettingsViewModel(store)

    controller.prepareToClose(placement)

    assertEquals(placement, store.settings.window)
  }

  @Test
  fun aWriteThatFailsDoesNotStopTheClose() = runTest {
    val inner = FakeWorkspaceStore()
    val failing =
      object : WorkspaceStore by inner {
        override suspend fun saveSettings(s: AppSettings, basedOn: AppSettings?): AppSettings =
          throw IOException("No space left on device")
      }
    val controller = AppController()
    controller.settings = SettingsViewModel(failing)

    // Returning is all the window needs: it exits next.
    controller.prepareToClose(placement)

    assertEquals(null, inner.settings.window)
  }

  @Test
  fun aFailedWriteLeavesTheOthersToFinish() = runTest {
    val store = FakeWorkspaceStore()
    var typed = false
    val controller = AppController()
    controller.commitTyping = {
      if (!typed) typed = true else error("the typed length can't be used")
    }
    controller.openEditor = editor(PreviewExamples.a, EditorInputs(store = store))
    controller.settings = SettingsViewModel(store)

    controller.prepareToClose(placement)

    assertEquals(placement, store.settings.window)
  }
}
