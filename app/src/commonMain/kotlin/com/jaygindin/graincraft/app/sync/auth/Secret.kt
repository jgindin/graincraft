package com.jaygindin.graincraft.app.sync.auth

/** A value that must never be shown, logged or exported, so it does not print itself. */
class Secret(val value: String) {
  override fun toString(): String = "Secret"

  override fun equals(other: Any?): Boolean = other is Secret && other.value == value

  override fun hashCode(): Int = value.hashCode()
}

/** GrainCraft's registration with a provider, which the build supplies. */
class OAuthClient(val id: Secret, val secret: Secret)

/** What a provider gives after a sign-in or a refresh; [refresh] is absent when it is unchanged. */
class Tokens(val access: Secret, val refresh: Secret?, val expiresAtMillis: Long)
