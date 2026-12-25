package com.jaygindin.graincraft.app.data

import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ReadTextTest {
  private fun read(bytes: ByteArray): String {
    val file = Files.createTempFile("read-text", ".json")
    return try {
      Files.write(file, bytes)
      readText(file)
    } finally {
      Files.delete(file)
    }
  }

  @Test fun readsUtf8() = assertEquals("Érable 1/2\"", read("Érable 1/2\"".encodeToByteArray()))

  // Reading it with marks in place of the damage would let the next save keep them.
  @Test
  fun aDamagedFileIsRefusedRatherThanReadWithMarksInIt() {
    assertFailsWith<IOException> { read(byteArrayOf('a'.code.toByte(), 0xFF.toByte())) }
  }
}
