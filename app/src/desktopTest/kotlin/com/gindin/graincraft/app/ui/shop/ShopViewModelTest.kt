package com.gindin.graincraft.app.ui.shop

import com.gindin.graincraft.app.data.WorkspaceStore
import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ShopViewModelTest {
  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun updateSavesAndResetRestoresDefaults() = runTest {
    val platform = FakePlatform()
    platform.store.shopProfile = ShopProfile(kerf = Length.inches(0, 3, 32))
    val vm = ShopViewModel(platform.store)
    assertEquals(Length.inches(0, 3, 32), vm.profile.value.kerf)

    vm.update { vm.profile.value.copy(glue = "Hide glue") }
    assertEquals("Hide glue", platform.store.shopProfile.glue)

    vm.resetToDefaults()
    assertEquals(ShopProfile(), vm.profile.value)
    assertEquals(ShopProfile(), platform.store.shopProfile)
  }

  @Test
  fun aProfileThatCannotBeSavedIsToldAndSavedBeforeClosing() = runTest {
    val inner = FakePlatform().store
    var full = true
    val store =
      object : WorkspaceStore by inner {
        override suspend fun saveShopProfile(p: ShopProfile, basedOn: ShopProfile?): ShopProfile =
          if (full) throw IOException("No space left on device")
          else inner.saveShopProfile(p, basedOn)
      }
    val vm = ShopViewModel(store)
    vm.update { it.copy(glue = "Hide glue") }
    assertEquals("Hide glue", vm.profile.value.glue)
    assertEquals(
      listOf(
        "Couldn't save your shop setup: No space left on device. " +
          "The app tries again with your next change.",
      ),
      inner.notices.pending.value,
    )

    full = false
    vm.flush()
    assertEquals("Hide glue", inner.shopProfile.glue)
  }
}
