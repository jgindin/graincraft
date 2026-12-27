package com.jaygindin.graincraft.app.data

import com.jaygindin.graincraft.app.sync.SyncPaths
import com.jaygindin.graincraft.app.sync.conflictCopyId
import com.jaygindin.graincraft.app.testutil.syncedBoard
import com.jaygindin.graincraft.app.ui.editor.customWood
import com.jaygindin.graincraft.app.ui.theme.ThemeChoice
import com.jaygindin.graincraft.core.design.DesignJson
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.Length
import com.jaygindin.graincraft.core.units.LengthUnit
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private const val REPLACEMENTS = 500

/** Saves by a screen that has not seen what a sync has just written. */
class StoreOutsideChangesTest : StoreTestBase() {
  private val one = syncedBoard("a", "One")
  private val two = syncedBoard("a", "Two", revision = 2)
  private val three = syncedBoard("a", "Three", revision = 3)
  private val kerf = Length.inches(0, 1, 16)

  @Test
  fun onlyASyncCountsAsAnOutsideChange() =
    runBlocking<Unit> {
      store.saveDesign(one)
      store.saveShopProfile(ShopProfile())
      assertEquals(0, store.outsideChanges.value)
      assertFalse(store.synced.replace(SyncPaths.design("a"), "other", "x", 0))
      assertEquals(0, store.outsideChanges.value)
      assertTrue(store.synced.replace(SyncPaths.design("b"), null, "x", 0))
      assertEquals(1, store.outsideChanges.value)
    }

  /** Windows refuses to replace a file that is being read. */
  @Test
  fun aSyncReplacesABoardWhileTheLibraryIsRead() =
    runBlocking<Unit> {
      store.saveDesign(one)
      val path = SyncPaths.design("a")
      val texts = listOf(one, two).map(DesignJson::encode)
      val reading =
        async(Dispatchers.IO) {
          val seen = mutableSetOf<StoredDesign>()
          while (isActive && store.outsideChanges.value < REPLACEMENTS) seen += store.listDesigns()
          seen
        }
      repeat(REPLACEMENTS) {
        assertTrue(store.synced.replace(path, texts[it % 2], texts[(it + 1) % 2], 0))
      }
      assertEquals(emptyList(), reading.await().filterIsInstance<StoredDesign.Unreadable>())
    }

  /** The same on every system, whatever it allows. */
  @Test
  fun theLibraryIsNotReadWhileAFileIsWritten() =
    runBlocking<Unit> {
      store.saveDesign(one)
      val listed =
        store.disk.lock.withLock {
          async { store.listDesigns() }
            .also { assertNull(withTimeoutOrNull(200) { it.join() }, "read during a write") }
        }
      assertEquals(1, listed.await().size)
    }

  @Test
  fun aShopProfileSavedOverAChangeKeepsBoth() =
    runBlocking<Unit> {
      val before = ShopProfile()
      store.saveShopProfile(before.copy(kerf = kerf))
      val saved = store.saveShopProfile(before.copy(glue = "Hide glue"), basedOn = before)
      assertEquals(before.copy(kerf = kerf, glue = "Hide glue"), saved)
      assertEquals(saved, store.loadShopProfile())
      // The same setting: the one being saved is the newer.
      store.saveShopProfile(before.copy(glue = "Epoxy"))
      assertEquals("Fish", store.saveShopProfile(before.copy(glue = "Fish"), before).glue)
    }

  @Test
  fun unitsSavedOverAChangeKeepBothAndTheTheme() =
    runBlocking<Unit> {
      val before = AppSettings()
      store.saveSettings(before.copy(units = LengthUnit.MILLIMETRE))
      val mine = before.copy(precision = FractionPrecision.THIRTY_SECOND, theme = ThemeChoice.DARK)
      val both = mine.copy(units = LengthUnit.MILLIMETRE)
      assertEquals(both, store.saveSettings(mine, basedOn = before))
      assertEquals(both, store.loadSettings())
    }

  @Test
  fun woodsSavedOverAChangeKeepBoth() =
    runBlocking<Unit> {
      val (olive, elm, ash) = listOf("olive", "elm", "ash").map(::customWood)
      store.saveCustomWoods(listOf(olive, elm))
      val saved = store.saveCustomWoods(listOf(olive, ash), basedOn = listOf(olive))
      assertEquals(setOf(olive, elm, ash), saved.toSet())
      assertEquals(saved, store.loadCustomWoods())
    }

  @Test
  fun aDesignIsNotSavedOverAVersionItIsNotBasedOn() =
    runBlocking<Unit> {
      store.saveDesign(two)
      assertFalse(store.saveDesign(three, basedOn = one))
      assertEquals(two, store.loadDesign("a"))
      // The save counters do not make another version.
      assertTrue(store.saveDesign(three, basedOn = two.copy(revision = 9)))
      assertTrue(store.saveDesign(one))
      assertEquals(one, store.loadDesign("a"))
    }

  @Test
  fun anEditOutlivesADeletionAndLeavesNoOldVersionInTheTrash() =
    runBlocking<Unit> {
      store.saveDesign(one)
      store.trashDesign("a")
      assertTrue(store.saveDesign(two, basedOn = one))
      assertEquals(emptyList(), root.resolve("trash").listDirectoryEntries())
      store.trashDesign("a")
      assertTrue(root.resolve(SyncPaths.trashed("a")).exists())
    }

  @Test
  fun aDeletedVersionNobodyHereHasSeenStaysInTheTrash() =
    runBlocking<Unit> {
      store.saveDesign(two)
      store.trashDesign("a")
      val trashedAt = root.resolve(SyncPaths.trashed("a")).getLastModifiedTime()
      assertTrue(store.saveDesign(three, basedOn = one))
      assertFalse(root.resolve(SyncPaths.trashed("a")).exists())
      val kept = root.resolve(SyncPaths.trashed(conflictCopyId(two)))
      assertEquals(DesignJson.encode(two.copy(id = conflictCopyId(two))), kept.readText())
      // It is still purged 30 days after it was deleted.
      assertEquals(trashedAt, kept.getLastModifiedTime())
    }
}
