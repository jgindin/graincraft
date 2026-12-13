package com.jaygindin.graincraft.app.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OpenCommandTest {
  @Test
  fun linuxOpensWithXdgOpen() {
    assertEquals(listOf("xdg-open", "/a b"), openCommand("Linux", "/a b"))
  }

  @Test
  fun windowsUsesTheAwtHandler() {
    assertNull(openCommand("Windows 10", "C:\\x"))
  }

  @Test
  fun macUsesTheAwtHandler() {
    assertNull(openCommand("Mac OS X", "/x"))
  }
}
