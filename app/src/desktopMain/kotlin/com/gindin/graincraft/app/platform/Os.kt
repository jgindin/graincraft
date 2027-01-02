package com.gindin.graincraft.app.platform

/** True for every Windows edition (`Windows 11`, `Windows Server 2022`); the JVM names them so. */
fun isWindows(osName: String): Boolean = osName.startsWith("Windows", ignoreCase = true)

fun isLinux(osName: String): Boolean = osName.startsWith("Linux", ignoreCase = true)
