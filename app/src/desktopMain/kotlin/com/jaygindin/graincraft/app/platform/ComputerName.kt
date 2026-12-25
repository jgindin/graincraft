package com.jaygindin.graincraft.app.platform

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * What the owner knows this computer as, without asking the network, which can take seconds.
 *
 * @param env the environment, where Windows gives the name.
 * @param hostname the file where Linux gives it.
 */
internal fun computerName(env: Map<String, String>, hostname: Path): String =
  (env["COMPUTERNAME"] ?: readName(hostname))?.trim()?.takeIf { it.isNotEmpty() } ?: "this computer"

private fun readName(file: Path): String? =
  try {
    Files.readString(file)
  } catch (_: IOException) {
    null
  }
