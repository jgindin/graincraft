package com.jaygindin.graincraft.app.sync.auth

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout

private const val CONNECT_MILLIS = 15_000L
private const val REQUEST_MILLIS = 60_000L

/** The client every call to a provider goes through. It logs nothing and follows no redirects. */
internal fun <T : HttpClientEngineConfig> providerHttpClient(
  engine: HttpClientEngineFactory<T>,
): HttpClient =
  HttpClient(engine) {
    followRedirects = false
    install(HttpTimeout) {
      connectTimeoutMillis = CONNECT_MILLIS
      requestTimeoutMillis = REQUEST_MILLIS
    }
  }
