package com.jaygindin.graincraft.app.sync.auth

import com.jaygindin.graincraft.app.platform.ExternalBrowser
import io.ktor.client.HttpClient
import io.ktor.client.engine.java.Java
import io.ktor.client.plugins.HttpTimeout
import java.nio.file.Path
import java.security.MessageDigest

private const val CONNECT_MILLIS = 15_000L
private const val REQUEST_MILLIS = 60_000L

/** The client every call to a provider goes through. It logs nothing and follows no redirects. */
internal fun desktopHttpClient(): HttpClient =
  HttpClient(Java) {
    followRedirects = false
    install(HttpTimeout) {
      connectTimeoutMillis = CONNECT_MILLIS
      requestTimeoutMillis = REQUEST_MILLIS
    }
  }

internal fun desktopSignIn(auth: GoogleAuth, browser: ExternalBrowser): SignIn =
  BrowserSignIn(auth, browser, ::sha256, LoopbackListener::open)

internal fun sha256(bytes: ByteArray): ByteArray =
  MessageDigest.getInstance("SHA-256").digest(bytes)

/** @param folder a folder of the app's that is never synced. */
internal fun desktopTokenStore(osName: String, folder: Path): TokenStore =
  SystemTokenStore(passwordStore(osName), folder)
