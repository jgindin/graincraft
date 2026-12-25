package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.core.design.BoardDesign
import com.jaygindin.graincraft.core.design.DesignJson
import com.jaygindin.graincraft.core.sync.copyName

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

/**
 * The id a version of a board gets when another version keeps the board's own id. It comes from the
 * contents, so whoever has this version can find its copy.
 */
internal fun conflictCopyId(design: BoardDesign): String = contentId(DesignJson.encode(design))

/** [design] as a board of its own, named for the device it was changed on. */
internal fun conflictCopy(design: BoardDesign, deviceName: String): BoardDesign =
  design.copy(id = conflictCopyId(design), name = copyName(design.name, deviceName))
