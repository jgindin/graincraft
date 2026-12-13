package com.jaygindin.graincraft.app.data

import com.jaygindin.graincraft.app.platform.isWindows
import java.nio.file.Path

private const val XDG_APP_DIR = "graincraft-studio"
private const val WINDOWS_APP_DIR = "GrainCraft Studio"

/**
 * Where the app keeps its files: `%APPDATA%\GrainCraft Studio` on Windows (under
 * `<home>\AppData\Roaming` when `APPDATA` is unset), else `$XDG_DATA_HOME/graincraft-studio` or
 * `~/.local/share/graincraft-studio`. Windows never reads `XDG_DATA_HOME`, which shells such as Git
 * Bash can set.
 */
fun appDataRoot(osName: String, env: Map<String, String>, home: String): Path =
  if (isWindows(osName)) {
    val roaming =
      env["APPDATA"]?.takeIf { it.isNotBlank() }?.let { Path.of(it) }
        ?: Path.of(home, "AppData", "Roaming")
    roaming.resolve(WINDOWS_APP_DIR)
  } else {
    val base = env["XDG_DATA_HOME"]?.takeIf { it.isNotBlank() }?.let { Path.of(it) }
    (base ?: Path.of(home, ".local", "share")).resolve(XDG_APP_DIR)
  }
