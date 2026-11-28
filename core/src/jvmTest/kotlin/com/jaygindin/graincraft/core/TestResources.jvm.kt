package com.jaygindin.graincraft.core

actual fun readTestResource(path: String): String =
  checkNotNull(Thread.currentThread().contextClassLoader.getResource(path)) { "no $path" }
    .readText()
