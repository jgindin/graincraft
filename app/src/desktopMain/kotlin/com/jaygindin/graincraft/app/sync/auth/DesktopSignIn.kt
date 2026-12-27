package com.jaygindin.graincraft.app.sync.auth

import com.jaygindin.graincraft.app.platform.ExternalBrowser
import io.ktor.client.HttpClient
import io.ktor.client.engine.java.Java
import java.nio.file.Path
import java.security.MessageDigest

internal fun desktopHttpClient(): HttpClient = providerHttpClient(Java)

internal fun desktopSignIn(auth: GoogleAuth, browser: ExternalBrowser): SignIn =
  BrowserSignIn(auth, browser, ::sha256, LoopbackListener::open)

internal fun sha256(bytes: ByteArray): ByteArray =
  MessageDigest.getInstance("SHA-256").digest(bytes)

/** @param folder a folder of the app's that is never synced. */
internal fun desktopTokenStore(osName: String, folder: Path): TokenStore =
  SystemTokenStore(passwordStore(osName), folder)
