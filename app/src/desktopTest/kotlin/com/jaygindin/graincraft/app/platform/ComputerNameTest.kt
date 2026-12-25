package com.jaygindin.graincraft.app.platform

import kotlin.io.path.Path
import kotlin.io.path.createTempFile
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

class ComputerNameTest {
  @Test
  fun comesFromWindowsThenLinuxThenAFixedWord() {
    val file = createTempFile("hostname").apply { writeText("workshop\n") }
    assertEquals("SHOP-PC", computerName(mapOf("COMPUTERNAME" to "SHOP-PC"), file))
    assertEquals("workshop", computerName(emptyMap(), file))
    assertEquals("this computer", computerName(emptyMap(), Path("/nowhere/hostname")))
    file.writeText("\n")
    assertEquals("this computer", computerName(emptyMap(), file))
  }
}
