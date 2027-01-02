package com.gindin.graincraft.app

import com.gindin.graincraft.app.ui.editor.editor
import com.gindin.graincraft.app.ui.preview.PreviewExamples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest

class ShellNavigationTest {
  private var covered = false
  private var disk = CompletableDeferred(Unit)

  private val controller = AppController()

  private val navigation =
    ShellNavigation(
      CoroutineScope(Dispatchers.Unconfined),
      controller,
      canOpen = {
        disk.await()
        true
      },
      isCovered = { covered },
      onLeftEditor = {},
    )

  private val woods = Place(Destination.WOODS)
  private val shop = Place(Destination.SHOP)
  private val designA = Place(Destination.DESIGNS, "a")

  @Test
  fun onlyTheLastPlacesAreRemembered() {
    repeat(MAX_PLACES) {
      navigation.select(Destination.WOODS)
      navigation.select(Destination.SHOP)
    }
    repeat(MAX_PLACES - 2) { navigation.back() }
    assertEquals(shop, navigation.place)
    navigation.back()
    assertEquals(woods, navigation.place)
    navigation.back()
    assertEquals(woods, navigation.place)
  }

  @Test
  fun choosingThePlaceOnShowIsNotAVisit() {
    navigation.select(Destination.WOODS)
    navigation.select(Destination.SHOP)
    navigation.back()
    navigation.select(Destination.WOODS)
    navigation.forward()
    assertEquals(shop, navigation.place)
  }

  @Test
  fun theListInPlaceOfAGoneDesignIsNotAnotherPlace() {
    navigation.select(Destination.WOODS)
    navigation.select(Destination.DESIGNS)
    navigation.openDesign("a")
    navigation.openDesignGone()
    navigation.back()
    assertEquals(woods, navigation.place)
  }

  @Test
  fun aSecondBackWhileTheFirstReadsTheDiskGoesNoFurther() {
    navigation.openDesign("a")
    navigation.select(Destination.WOODS)
    disk = CompletableDeferred()
    navigation.back()
    navigation.back()
    disk.complete(Unit)
    assertEquals(designA, navigation.place)
  }

  /** Writing the field being typed in takes the focus from the dialog's. */
  @Test
  fun backTouchesNothingUnderAnOpenDialog() = runTest {
    navigation.openDesign("a")
    controller.openEditor = editor(PreviewExamples.a.copy(id = "a"))
    var commits = 0
    controller.commitTyping = { commits++ }
    covered = true
    navigation.back()
    assertEquals(designA, navigation.place)
    assertEquals(0, commits)
  }

  @Test
  fun aPlaceChosenWhileBackReadsTheDiskWins() {
    navigation.openDesign("a")
    navigation.select(Destination.WOODS)
    disk = CompletableDeferred()
    navigation.back()
    navigation.select(Destination.SHOP)
    disk.complete(Unit)
    assertEquals(shop, navigation.place)
    navigation.back()
    navigation.back()
    assertEquals(designA, navigation.place)
  }

  @Test
  fun aDialogOpenedWhileBackReadsTheDiskStays() = runTest {
    navigation.openDesign("b")
    navigation.openDesign("a")
    controller.openEditor = editor(PreviewExamples.a.copy(id = "a"))
    var commits = 0
    controller.commitTyping = { commits++ }
    disk = CompletableDeferred()
    navigation.back()
    covered = true
    disk.complete(Unit)
    assertEquals(designA, navigation.place)
    assertEquals(0, commits)
  }

  /** With an editor open, whose change leaving has to write. */
  @Test
  fun theRailWinsOverABackThatStillReadsTheDisk() = runTest {
    navigation.openDesign("b")
    navigation.openDesign("a")
    controller.openEditor = editor(PreviewExamples.a.copy(id = "a"))
    disk = CompletableDeferred()
    navigation.back()
    navigation.select(Destination.SHOP)
    assertEquals(shop, navigation.place)
    disk.complete(Unit)
    assertEquals(shop, navigation.place)
  }

  @Test
  fun aDesignGoneWhileBackReadsTheDiskLeavesTheList() = runTest {
    navigation.openDesign("b")
    navigation.openDesign("a")
    controller.openEditor = editor(PreviewExamples.a.copy(id = "a"))
    disk = CompletableDeferred()
    navigation.back()
    navigation.openDesignGone()
    disk.complete(Unit)
    assertEquals(Place(Destination.DESIGNS), navigation.place)
  }

  /** The list stays in its place, so only the request tells that something came after back. */
  @Test
  fun aNewDesignAskedForWhileBackReadsTheDiskStaysAtTheList() {
    navigation.openDesign("a")
    navigation.select(Destination.DESIGNS)
    disk = CompletableDeferred()
    navigation.back()
    navigation.newDesign()
    disk.complete(Unit)
    assertEquals(Place(Destination.DESIGNS), navigation.place)
    assertTrue(navigation.creatingDesign)
  }

  /** Until the next frame, the controller has the editor of the design before. */
  @Test
  fun theEditorJustLeftIsNotTakenForTheOneOpened() = runTest {
    controller.openEditor = editor(PreviewExamples.a.copy(id = "a"))
    navigation.openDesign("b")
    navigation.select(Destination.WOODS)
    navigation.select(Destination.DESIGNS)
    assertEquals(Place(Destination.DESIGNS, "b"), navigation.place)
  }
}
