package com.gindin.graincraft.app.ui.editor

import com.gindin.graincraft.app.data.FileWorkspaceStore
import com.gindin.graincraft.app.data.StoredDesign
import com.gindin.graincraft.app.data.WorkspaceStore
import com.gindin.graincraft.app.data.loadDesign
import com.gindin.graincraft.app.sync.ShopChoice
import com.gindin.graincraft.app.sync.SyncDevice
import com.gindin.graincraft.app.sync.SyncEngine
import com.gindin.graincraft.app.sync.conflictCopy
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.testutil.InMemoryRemote
import com.gindin.graincraft.app.testutil.TestDevice
import com.gindin.graincraft.app.ui.library.sampleDesign
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.wood.Woods
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout

/** A sync changes the open design's file. */
class EditorOutsideChangeTest {
  private val opened = sampleDesign("d1", "Board")
  private val theirs = opened.copy(name = "Theirs", revision = 7)
  private val store = FakeWorkspaceStore().apply { designs["d1"] = opened }

  private val notices
    get() = store.notices.pending.value

  @Test
  fun withNothingUnsavedTheNewVersionShows() = runTest {
    val vm = editor(opened, EditorInputs(store))
    vm.edit { it.copy(name = "Mine") }
    advance(1000)
    store.changeOutside { designs["d1"] = theirs }
    advance(150)
    assertEquals(theirs, vm.state.value.design)
    assertEquals("Theirs", vm.compiledName())
    assertFalse(vm.state.value.canUndo)
    assertEquals(listOf(changedElsewhere("Theirs")), notices)
    // The next edit starts from the new version, so it is an ordinary save.
    vm.edit { it.copy(name = "Mine again") }
    advance(1000)
    assertEquals(setOf("d1"), store.designs.keys)
    assertEquals("Mine again", store.designs.getValue("d1").name)
  }

  @Test
  fun aFileThatCannotBeReadIsToldAndTheNextChangeStillShows() = runTest {
    var broken = true
    val failing =
      object : WorkspaceStore by store {
        override suspend fun listDesigns(): List<StoredDesign> =
          if (broken) throw IOException("Input/output error") else store.listDesigns()
      }
    val vm = editor(opened, EditorInputs(failing))
    store.changeOutside { designs["d1"] = theirs }
    advance(150)
    assertEquals(opened, vm.state.value.design)
    assertEquals(listOf("Couldn't read \u201cBoard\u201d again: Input/output error."), notices)

    broken = false
    store.changeOutside {}
    advance(150)
    assertEquals(theirs, vm.state.value.design)
  }

  @Test
  fun aChangeToAnotherDesignDoesNothing() = runTest {
    val vm = editor(opened, EditorInputs(store))
    vm.edit { it.copy(name = "Mine") }
    advance(1000)
    store.changeOutside { designs["d2"] = sampleDesign("d2", "Other") }
    advance(1000)
    assertTrue(vm.state.value.canUndo)
    assertEquals(emptyList(), notices)
  }

  @Test
  fun unsavedChangesCarryOnAsACopy() = runTest {
    val vm = editor(opened, EditorInputs(store))
    vm.edit { it.copy(finished = it.finished.copy(width = it.finished.length)) }
    store.changeOutside { designs["d1"] = theirs }
    advance(1000)
    assertEquals(theirs, store.designs.getValue("d1"))
    val copy = store.designs.values.single { it.id != "d1" }
    assertEquals("Board (from Laptop)", copy.name)
    assertEquals(copy, vm.state.value.design)
    assertEquals(listOf(nowEditingCopy("Board", "Board (from Laptop)")), notices)

    // Undo is still there, and stays on the copy.
    vm.undo()
    advance(1000)
    assertEquals(theirs, store.designs.getValue("d1"))
    assertEquals(2, store.designs.size)
    assertEquals("Board (from Laptop)", vm.state.value.design.name)
    assertEquals(opened.finished, store.designs.getValue(copy.id).finished)
  }

  @Test
  fun aNameTypedWhileTheCopyIsWrittenStays() = runTest {
    val gated = GatedStore(store)
    val vm = editor(opened, EditorInputs(gated))
    vm.edit { it.copy(finished = it.finished.copy(width = it.finished.length)) }
    store.changeOutside { designs["d1"] = theirs }
    advance(0)
    vm.edit { it.copy(name = "Typed") }
    gated.gate.complete(Unit)
    advance(1000)
    assertEquals("Typed", vm.state.value.design.name)
    assertEquals(theirs, store.designs.getValue("d1"))
    assertEquals("Typed", store.designs.getValue(vm.state.value.design.id).name)
  }

  @Test
  fun unsavedChangesGoToTheCopyTheSyncHasMade() = runTest {
    val vm = editor(opened, EditorInputs(store))
    vm.edit { it.copy(finished = it.finished.copy(width = it.finished.length)) }
    val made = conflictCopy(opened, "Laptop")
    store.changeOutside {
      designs[made.id] = made
      designs["d1"] = theirs
    }
    advance(1000)
    assertEquals(setOf("d1", made.id), store.designs.keys)
    assertEquals(vm.state.value.design, store.designs.getValue(made.id))
    assertEquals(opened.finished.length, vm.state.value.design.finished.width)
  }

  @Test
  fun anEditMadeWhileTheFileIsReadIsNotReplaced() = runTest {
    val slow =
      object : WorkspaceStore by store {
        override suspend fun listDesigns(): List<StoredDesign> =
          store.listDesigns().also { delay(100) }
      }
    val vm = editor(opened, EditorInputs(slow))
    store.changeOutside { designs["d1"] = theirs }
    advance(50)
    vm.edit { it.copy(name = "Mine") }
    advance(2000)
    assertEquals("Mine (from Laptop)", vm.state.value.design.name)
    assertEquals(theirs, store.designs.getValue("d1"))
  }

  @Test
  fun aDeletedDesignClosesTheEditor() = runTest {
    val vm = editor(opened, EditorInputs(store))
    store.changeOutside { designs.remove("d1") }
    advance(0)
    assertTrue(vm.state.value.deleted)
    assertEquals(listOf(deletedElsewhere("Board")), notices)
    assertTrue(store.savedDesigns.isEmpty())
  }

  @Test
  fun unsavedChangesOutliveADeletion() = runTest {
    val vm = editor(opened, EditorInputs(store))
    vm.edit { it.copy(name = "Mine") }
    store.changeOutside { designs.remove("d1") }
    advance(1000)
    assertFalse(vm.state.value.deleted)
    assertEquals("Mine", store.designs.getValue("d1").name)
  }
}

/** The open editor, the real store and the sync engine together. */
class EditorSyncTest {
  @Test
  fun aSavedChangeThatLostItsFileIsFollowedToTheCopyTheSyncMade() =
    runBlocking<Unit> {
      var now = 1_000_000L
      val store = FileWorkspaceStore(createTempDirectory("editor-sync")) { now }
      val remote = InMemoryRemote(refusesStaleWrites = false)
      val phone = TestDevice("Phone", remote) { now }
      var ids = 0
      val device = SyncDevice({ "Laptop" }, { now }) { "laptop${ids++}" }
      val engine = SyncEngine(store.synced, remote, store.syncState("me"), device)
      store.saveDesign(sampleDesign("d1", "Board"))
      engine.join(ShopChoice.THIS_DEVICE)
      engine.sync()
      phone.join()

      val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
      val vm =
        EditorViewModel(
          initial = store.loadDesign("d1")!!,
          store = store,
          woods = MutableStateFlow(Woods(emptyList())),
          profile = MutableStateFlow(ShopProfile()),
          formatter = MutableStateFlow(inchFormatter),
          clock = { now },
          deviceName = "Laptop",
          scope = scope,
        )
      vm.edit { it.copy(name = "Mine") }
      vm.flush()
      phone.save("d1", "Theirs")
      phone.sync()
      now += 1000
      engine.sync()

      val state = withTimeout(5000) { vm.state.first { it.design.name == "Mine (from Laptop)" } }
      assertEquals("Theirs", store.loadDesign("d1")?.name)
      vm.edit { it.copy(finished = it.finished.copy(width = it.finished.length)) }
      vm.flush()
      assertEquals(2, store.listDesigns().size)
      assertEquals(vm.state.value.design, store.loadDesign(state.design.id))
      scope.cancel()
    }
}

/** The open design's file is damaged by something other than the app. */
class EditorDamagedFileTest {
  @Test
  fun aDamagedFileIsNotTakenForADeletedDesign() = runTest {
    val opened = sampleDesign("d1", "Board")
    val store = FakeWorkspaceStore()
    val damaged =
      object : WorkspaceStore by store {
        override suspend fun listDesigns(): List<StoredDesign> =
          listOf(StoredDesign.Unreadable("d1.graincraft.json", "not JSON"))
      }
    val vm = editor(opened, EditorInputs(damaged))
    store.changeOutside {}
    advance(150)
    assertFalse(vm.state.value.deleted)
    assertEquals(emptyList(), store.notices.pending.value)
    // The design is still here, and the next change writes it again.
    vm.edit { it.copy(name = "Mine") }
    advance(1000)
    assertEquals("Mine", store.designs.getValue("d1").name)
  }
}
