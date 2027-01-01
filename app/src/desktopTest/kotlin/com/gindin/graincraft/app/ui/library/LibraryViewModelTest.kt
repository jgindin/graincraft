package com.gindin.graincraft.app.ui.library

import com.gindin.graincraft.app.testutil.FakePlatform
import com.gindin.graincraft.app.ui.rack.sharedRack
import com.gindin.graincraft.core.design.Dimensions
import com.gindin.graincraft.core.design.GrainMode
import com.gindin.graincraft.core.design.PatternKind
import com.gindin.graincraft.core.design.PatternSpec
import com.gindin.graincraft.core.design.startingPattern
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.units.Length
import com.gindin.graincraft.core.wood.Woods
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
  private val size = Dimensions(Length.inches(18), Length.inches(12), Length.inches(1, 1, 2))

  @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun createSavesAndLists() = runTest {
    val platform = FakePlatform()
    val vm = libraryViewModel(platform)

    val id = vm.create("Cutting board", GrainMode.END_GRAIN, PatternKind.CHECKERBOARD, size)

    assertEquals("id-1", id)
    val saved = platform.store.designs.getValue(id)
    assertEquals(1, saved.revision)
    assertEquals(platform.nowMillis, saved.updatedAtMillis)
    assertEquals(startingPattern(PatternKind.CHECKERBOARD), saved.pattern)
    val item = vm.state.value.items.single()
    assertEquals("Cutting board", item.name)
    assertEquals("18\" × 12\" · End-grain checkerboard", item.summary)
    assertNotNull(item.compiled)
  }

  @Test
  fun faceGrainBoardIsSummarisedAsFaceGrain() = runTest {
    val vm = libraryViewModel(FakePlatform())
    vm.create("Serving board", GrainMode.FACE_GRAIN, PatternKind.STRIPES, size)
    assertEquals("18\" × 12\" · Face-grain stripes", vm.state.value.items.single().summary)
  }

  @Test
  fun defaultPatternsMatchTheBrief() {
    val stripes = startingPattern(PatternKind.STRIPES) as PatternSpec.Stripes
    assertEquals(7, stripes.strips.size)
    assertEquals(
      List(7) { if (it % 2 == 0) "black-walnut" else "hard-maple" },
      stripes.strips.map { it.speciesId },
    )
    assertTrue(stripes.strips.all { it.width == Length.inches(1, 1, 2) })
    assertEquals(
      PatternSpec.Brick(
        "american-cherry",
        "hard-maple",
        Length.inches(3),
        Length.inches(1, 1, 2),
        Length.inches(0, 1, 4),
      ),
      startingPattern(PatternKind.BRICK),
    )
  }

  @Test
  fun duplicateGetsNewIdAndName() = runTest {
    val platform = FakePlatform()
    platform.store.designs["a"] = sampleDesign("a", "Walnut board")
    val vm = libraryViewModel(platform)

    vm.duplicate("a")

    val copy = platform.store.designs.getValue("id-1")
    assertEquals("Walnut board copy", copy.name)
    assertEquals(platform.store.designs.getValue("a").pattern, copy.pattern)
    assertEquals(2, vm.state.value.items.size)
  }

  @Test
  fun renameSavesNewNameAndRevision() = runTest {
    val platform = FakePlatform()
    platform.store.designs["a"] = sampleDesign("a", "Old")
    val vm = libraryViewModel(platform)

    vm.rename("a", "New")

    val saved = platform.store.designs.getValue("a")
    assertEquals("New", saved.name)
    assertEquals(2, saved.revision)
  }

  @Test
  fun deleteThenUndoRestores() = runTest {
    val platform = FakePlatform()
    platform.store.designs["a"] = sampleDesign("a", "Walnut board")
    val vm = libraryViewModel(platform)

    vm.delete("a")
    assertTrue(vm.state.value.items.isEmpty())
    assertEquals("Walnut board", vm.state.value.pendingUndo)
    assertTrue("a" in platform.store.trash)

    vm.endUndo(restore = true)
    assertEquals("a", vm.state.value.items.single().id)
    assertNull(vm.state.value.pendingUndo)
  }

  @Test
  fun designsAreCompiledOnTheComputeDispatcher() = runTest {
    val platform = FakePlatform()
    platform.store.designs["a"] = sampleDesign("a", "Walnut board")
    // Not run until this test advances it, so nothing compiles on the (immediate) main thread.
    val compute = StandardTestDispatcher(testScheduler)
    val vm =
      LibraryViewModel(
        platform.graph,
        sharedRack(platform.store).load,
        { Woods(emptyList()) },
        { ShopProfile() },
        compileDispatcher = compute,
      )
    assertFalse(vm.state.value.loaded)

    advanceUntilIdle()

    assertTrue(vm.state.value.loaded)
    assertNotNull(vm.state.value.items.single().compiled)
  }

  @Test
  fun inputChangesAreDebouncedAndSkippedWhenNothingChanged() = runTest {
    val platform = FakePlatform()
    var profile = ShopProfile()
    val woods = Woods(emptyList())
    val vm =
      LibraryViewModel(platform.graph, sharedRack(platform.store).load, { woods }, { profile })
    assertEquals(1, platform.store.listCount)

    repeat(5) {
      profile = profile.copy(kerf = profile.kerf + Length.inches(0, 1, 64))
      vm.inputsChanged()
      advanceTimeBy(100)
    }
    assertEquals(1, platform.store.listCount)
    advanceTimeBy(201)
    assertEquals(2, platform.store.listCount)

    vm.inputsChanged()
    advanceUntilIdle()
    assertEquals(2, platform.store.listCount)
  }
}
