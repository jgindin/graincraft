package com.gindin.graincraft.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.gindin.graincraft.app.data.WorkspaceStore
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.customWood
import com.gindin.graincraft.app.ui.woods.WoodsViewModel
import com.gindin.graincraft.core.wood.WoodSpecies
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Closing the window just after the custom woods changed. */
@OptIn(ExperimentalCoroutinesApi::class)
class AppControllerListsTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  private val inner = FakeWorkspaceStore()
  private val slow =
    object : WorkspaceStore by inner {
      override suspend fun saveCustomWoods(
        w: List<WoodSpecies>,
        basedOn: List<WoodSpecies>?,
      ): List<WoodSpecies> {
        delay(100)
        return inner.saveCustomWoods(w, basedOn)
      }
    }

  @Test
  fun closeWaitsForTheCustomWoodsToBeWritten() = runTest {
    val woods = WoodsViewModel(slow)
    val controller = AppController()
    controller.finishBeforeClosing(woods::flush)
    woods.saveCustom(customWood("custom-olive", "Olive"))

    controller.prepareToClose(null)

    assertEquals(listOf("custom-olive"), inner.customWoods.map { it.id })
  }
}

@OptIn(ExperimentalTestApi::class)
class AppControllerRegistersTest {
  @Test
  fun theAppFinishesTheWoodsAndTheRackFromTheStart() = runComposeUiTest {
    val controller = AppController()
    val platform = FakePlatform()
    setContent { AppShell(platform.graph, "1.0", controller) }
    waitForIdle()
    assertEquals(2, controller.finishing)
    onNodeWithTag("rail-lumber").performClick()
    waitForIdle()
    assertEquals(2, controller.finishing)
  }
}
