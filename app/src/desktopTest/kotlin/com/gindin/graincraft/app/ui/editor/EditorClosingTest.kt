package com.gindin.graincraft.app.ui.editor

import com.gindin.graincraft.app.data.WorkspaceStore
import com.gindin.graincraft.app.testutil.FakeWorkspaceStore
import com.gindin.graincraft.app.ui.library.sampleDesign
import com.gindin.graincraft.core.design.BoardDesign
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** What may close the editor, and what of its edits is on disk by then. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorClosingTest {
  private val board = sampleDesign("d1", "Board")
  private val store = FakeWorkspaceStore().apply { designs["d1"] = board }

  private val notices
    get() = store.notices.pending.value

  private fun TestScope.open(store: WorkspaceStore = this@EditorClosingTest.store) =
    editor(board, EditorInputs(store))

  private fun EditorViewModel.rename(name: String) = edit { it.copy(name = name) }

  @Test
  fun aWriteThatCanWorkLaterKeepsItOpen() = runTest {
    val vm = open()
    vm.rename("A")
    store.writeFailure = IOException("No space left on device")
    assertFalse(vm.finish {})
    assertEquals(SaveStatus.ERROR, vm.state.value.saveStatus)
    assertEquals(emptyList(), notices)

    store.writeFailure = null
    var commits = 0
    assertTrue(vm.finish { if (++commits == 2) vm.rename("AB") })
    assertEquals("AB", store.designs.getValue("d1").name)
  }

  @Test
  fun aFileThatIsNotOverwrittenLetsItCloseAndSaysSo() = runTest {
    val vm = open()
    vm.rename("A")
    store.writeFailure = IllegalStateException("d1.graincraft.json is newer and not overwritten")
    assertTrue(vm.finish {})
    assertEquals(
      listOf("Couldn't save “A”: d1.graincraft.json is newer and not overwritten."),
      notices,
    )
  }

  @Test
  fun aBoardDeletedElsewhereLetsItCloseWhateverTheDiskDoes() = runTest {
    val vm = open()
    store.changeOutside { designs.remove("d1") }
    runCurrent()
    assertTrue(vm.state.value.deleted)
    vm.rename("A")
    store.writeFailure = IOException("No space left on device")
    assertTrue(vm.finish {})
    assertEquals("Couldn't save “A”: No space left on device.", notices.last())
  }

  @Test
  fun whatIsTypedDuringTheWriteIsWrittenToo() = runTest {
    val vm = open()
    vm.rename("A")
    var commits = 0
    // A field gives its text when it loses the focus, which it has again after the first write.
    assertTrue(vm.finish { if (++commits == 2) vm.rename("AB") })
    assertEquals("AB", store.designs.getValue("d1").name)
  }

  /** An edit in every write would otherwise hold the editor for ever. */
  @Test
  fun editsWithoutAPauseKeepItOpenAndAreNotLost() = runTest {
    var writes = 0
    var typing = true
    lateinit var vm: EditorViewModel
    val busy =
      object : WorkspaceStore by store {
        override suspend fun saveDesign(design: BoardDesign, basedOn: BoardDesign?): Boolean {
          check(++writes < 100) { "The writes never end" }
          if (typing) vm.rename("Typed $writes")
          return store.saveDesign(design, basedOn)
        }
      }
    vm = open(busy)
    vm.rename("A")
    assertFalse(vm.finish {})
    assertTrue(writes in 2..10, "$writes writes")

    typing = false
    val typed = vm.state.value.design.name
    advance(1000)
    assertEquals(typed, store.designs.getValue("d1").name)
  }
}
