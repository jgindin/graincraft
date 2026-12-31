package com.gindin.graincraft.app.data

import com.gindin.graincraft.app.sync.StorageSettings
import com.gindin.graincraft.app.ui.theme.ThemeChoice
import com.gindin.graincraft.core.shop.ShopProfile
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeFalse

/** Files that go bad while the app runs, after they were loaded, are not saved over. */
class DamagedFilesTest : StoreTestBase() {
  private val account = StorageSettings("owner@example.com", "Shed")

  private fun kept(stem: String): Path = root.resolve("$stem.unreadable-$now.json")

  /** Makes reading [file] fail, where the system allows that: Windows does not, nor does root. */
  private fun unreadable(file: Path) {
    file.toFile().setReadable(false)
    assumeFalse(Files.isReadable(file))
  }

  @Test
  fun theAccountOutlivesAMomentWhenItsFileCannotBeRead() =
    runBlocking<Unit> {
      store.saveStorage(account)
      val file = root.resolve("device.json")
      unreadable(file)
      assertFailsWith<IOException> { store.saveSettings(AppSettings(theme = ThemeChoice.DARK)) }
      file.toFile().setReadable(true)
      store.saveSettings(AppSettings(theme = ThemeChoice.DARK))
      assertEquals(account, store.loadStorage())
      assertEquals(ThemeChoice.DARK, store.loadSettings().theme)
      assertEquals(emptyList(), store.notices.pending.value)
    }

  @Test
  fun aDamagedDeviceFileIsKeptAsideByTheNextSave() =
    runBlocking<Unit> {
      store.saveStorage(account)
      root.resolve("device.json").writeText("{")
      store.saveSettings(AppSettings(theme = ThemeChoice.DARK))
      assertEquals("{", kept("device").readText())
      assertEquals(ThemeChoice.DARK, store.loadSettings().theme)
      assertEquals(1, store.notices.pending.value.size)
    }

  @Test
  fun aShopFileIsNotSavedOverWhenItCannotBeRead() =
    runBlocking<Unit> {
      store.saveShopProfile(ShopProfile(glue = "Hide glue"))
      val file = root.resolve("shop-profile.json")
      unreadable(file)
      assertFailsWith<IOException> { store.saveShopProfile(ShopProfile(glue = "Epoxy")) }
      file.toFile().setReadable(true)
      assertEquals("Hide glue", store.loadShopProfile().glue)
    }

  @Test
  fun aDamagedShopFileIsKeptAsideByTheNextSave() =
    runBlocking<Unit> {
      val file = root.resolve("shop-profile.json")
      file.writeText("{")
      store.saveShopProfile(ShopProfile(glue = "Epoxy"), basedOn = ShopProfile())
      assertEquals("{", kept("shop-profile").readText())
      assertEquals("Epoxy", store.loadShopProfile().glue)
    }

  @Test
  fun aDesignIsNotSavedOverAFileThatCannotBeRead() =
    runBlocking<Unit> {
      store.saveDesign(design("x"))
      val file = file("designs", "x")
      unreadable(file)
      assertFailsWith<IOException> { store.saveDesign(design("x", name = "New")) }
      file.toFile().setReadable(true)
      assertEquals(design("x"), store.loadDesign("x"))
    }

  @Test
  fun aFileThatIsNotTextIsDamaged() =
    runBlocking<Unit> {
      val file = file("designs", "x")
      file.parent.createDirectories()
      Files.write(file, byteArrayOf(-1, -2))
      store.saveDesign(design("x"))
      assertTrue(file.resolveSibling("x.unreadable-$now.json").exists())
      assertEquals(design("x"), store.loadDesign("x"))
    }
}
