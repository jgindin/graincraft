package com.jaygindin.graincraft.core

/** Node runs the tests from the test package, which holds the resources under `kotlin/`. */
@OptIn(ExperimentalWasmJsInterop::class)
@JsFun("(path) => process.getBuiltinModule('fs').readFileSync('kotlin/' + path, 'utf8')")
private external fun readPackageFile(path: String): String

actual fun readTestResource(path: String): String = readPackageFile(path)
