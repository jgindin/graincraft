package com.jaygindin.graincraft.app.platform

/** True for every Windows edition (`Windows 11`, `Windows Server 2022`); the JVM names them so. */
fun isWindows(osName: String): Boolean = osName.startsWith("Windows", ignoreCase = true)
