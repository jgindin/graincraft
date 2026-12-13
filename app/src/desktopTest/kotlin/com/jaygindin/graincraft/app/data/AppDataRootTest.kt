package com.jaygindin.graincraft.app.data

import com.jaygindin.graincraft.app.platform.isWindows
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppDataRootTest {
  private val roaming = "C:\\Users\\a\\AppData\\Roaming"

  @Test
  fun usesXdgDataHomeWhenSet() {
    assertEquals(
      Path.of("/data/x", "graincraft-studio"),
      appDataRoot("Linux", mapOf("XDG_DATA_HOME" to "/data/x"), "/home/me"),
    )
  }

  @Test
  fun fallsBackToHomeLocalShare() {
    assertEquals(
      Path.of("/home/me", ".local", "share", "graincraft-studio"),
      appDataRoot("Linux", emptyMap(), "/home/me"),
    )
  }

  @Test
  fun emptyOrBlankXdgDataHomeCountsAsUnset() {
    val expected = Path.of("/home/me", ".local", "share", "graincraft-studio")
    assertEquals(expected, appDataRoot("Linux", mapOf("XDG_DATA_HOME" to ""), "/home/me"))
    assertEquals(expected, appDataRoot("Linux", mapOf("XDG_DATA_HOME" to "  "), "/home/me"))
  }

  @Test
  fun trailingSlashIsNotDoubled() {
    assertEquals(
      Path.of("/data/x", "graincraft-studio"),
      appDataRoot("Linux", mapOf("XDG_DATA_HOME" to "/data/x/"), "/home/me"),
    )
  }

  @Test
  fun macKeepsTheXdgRule() {
    assertEquals(
      Path.of("/home/me", ".local", "share", "graincraft-studio"),
      appDataRoot("Mac OS X", emptyMap(), "/home/me"),
    )
  }

  @Test
  fun windowsUsesAppData() {
    assertEquals(
      Path.of(roaming, "GrainCraft Studio"),
      appDataRoot("Windows 11", mapOf("APPDATA" to roaming), "C:\\Users\\a"),
    )
  }

  @Test
  fun windowsIgnoresXdg() {
    assertEquals(
      Path.of(roaming, "GrainCraft Studio"),
      appDataRoot(
        "Windows 11",
        mapOf("APPDATA" to roaming, "XDG_DATA_HOME" to "C:\\msys\\data"),
        "C:\\Users\\a",
      ),
    )
  }

  @Test
  fun windowsWithoutAppDataFallsBackToHome() {
    val expected = Path.of("C:\\Users\\a", "AppData", "Roaming", "GrainCraft Studio")
    assertEquals(expected, appDataRoot("Windows 11", mapOf("APPDATA" to "  "), "C:\\Users\\a"))
    assertEquals(expected, appDataRoot("Windows 11", emptyMap(), "C:\\Users\\a"))
  }

  @Test
  fun onlyNamesStartingWithWindowsAreWindows() {
    assertTrue(isWindows("Windows 11"))
    assertTrue(isWindows("windows server 2022"))
    assertFalse(isWindows("Linux"))
    assertFalse(isWindows("Mac OS X"))
  }
}
