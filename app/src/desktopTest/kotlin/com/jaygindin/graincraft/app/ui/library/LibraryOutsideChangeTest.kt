package com.jaygindin.graincraft.app.ui.library

import com.jaygindin.graincraft.app.testutil.FakePlatform
import com.jaygindin.graincraft.core.units.Length
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** A sync changes designs while the library is open. */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryOutsideChangeTest {
  private val platform = FakePlatform().apply { store.designs["a"] = sampleDesign("a", "Old") }

  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun manyChangesInARowAreListedOnce() = runTest {
    val vm = libraryViewModel(platform)
    val before = platform.store.listCount
    repeat(5) { platform.store.changeOutside { designs["n$it"] = sampleDesign("n$it", "New $it") } }
    advanceTimeBy(1000)
    assertEquals(6, vm.state.value.items.size)
    assertEquals(before + 1, platform.store.listCount)
  }

  @Test
  fun theFirstListingDoesNotWait() = runTest {
    assertEquals(1, libraryViewModel(platform).state.value.items.size)
  }

  @Test
  fun aRenameKeepsAChangeThatJustArrived() = runTest {
    val vm = libraryViewModel(platform)
    val old = platform.store.designs.getValue("a")
    val wider = old.copy(finished = old.finished.copy(width = Length.inches(5)))
    platform.store.beforeSave = { platform.store.designs["a"] = wider }
    vm.rename("a", "New")
    val saved = platform.store.designs.getValue("a")
    assertEquals("New" to wider.finished, saved.name to saved.finished)
  }
}
