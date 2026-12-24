package com.jaygindin.graincraft.app.sync

private const val FNV_PRIME = 0x100000001b3uL
private const val FNV_OFFSET = 0xcbf29ce484222325uL
private const val OTHER_OFFSET = 0x9e3779b97f4a7c15uL
private const val HEX_DIGITS = 16

/** An id that is the same for the same [text], and safe as a file name. */
internal fun contentId(text: String): String = hash(text, FNV_OFFSET) + hash(text, OTHER_OFFSET)

/** FNV-1a, which tells apart the versions of one board; nothing here has to resist an attacker. */
private fun hash(text: String, offset: ULong): String =
  text
    .encodeToByteArray()
    .fold(offset) { h, byte -> (h xor byte.toUByte().toULong()) * FNV_PRIME }
    .toString(HEX_DIGITS)
    .padStart(HEX_DIGITS, '0')
