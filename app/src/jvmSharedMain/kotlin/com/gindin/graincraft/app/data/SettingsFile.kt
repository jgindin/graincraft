package com.gindin.graincraft.app.data

import com.gindin.graincraft.app.sync.FileHealth
import com.gindin.graincraft.core.design.WorkspaceJson
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

private const val FIRST_VERSION = 1
private const val VERSION_KEY = "schemaVersion"

/**
 * One of the app's own files beside the designs, as `{"schemaVersion": n, ...fields}`. A list is
 * kept under [listKey]. A file without a version is version 1, and a bare list is read as the
 * version 1 list. A file written by an older version reads with the defaults of any field it lacks;
 * one written by a newer version is refused.
 *
 * @param version the schema version this build reads and writes.
 * @param stem the file name without `.json`.
 * @param label what the file holds, for a sentence like "Couldn't read your [label]".
 */
internal class SettingsFile<T>(
  val stem: String,
  val label: String,
  private val serializer: KSerializer<T>,
  private val version: Int = FIRST_VERSION,
  private val listKey: String? = null,
  val default: () -> T,
) {
  val fileName = "$stem.json"

  fun encode(value: T): String {
    val body = WorkspaceJson.json.encodeToJsonElement(serializer, value)
    val fields = if (listKey != null) mapOf(listKey to body) else (body as JsonObject).toMap()
    return WorkspaceJson.json.encodeToString(
      JsonObject.serializer(),
      JsonObject(mapOf(VERSION_KEY to JsonPrimitive(version)) + fields),
    )
  }

  /** True when the text is a JSON object whose version is newer than this build's. */
  fun isNewer(text: String): Boolean =
    try {
      val root = WorkspaceJson.json.parseToJsonElement(text)
      root is JsonObject && versionOf(root) > version
    } catch (_: IllegalArgumentException) {
      false
    }

  /** Null when the text is not this file or was written by a newer version. */
  fun decode(text: String): T? =
    try {
      when (val root = WorkspaceJson.json.parseToJsonElement(text)) {
        is JsonArray if listKey != null -> decodeBody(root)
        is JsonObject -> if (versionOf(root) > version) null else decodeObject(root)
        else -> null
      }
    } catch (_: IllegalArgumentException) {
      // SerializationException is an IllegalArgumentException, and so is a non-numeric version.
      null
    }

  /** The version that wrote [text]; null when this build can't read it. */
  fun versionIn(text: String): Int? =
    if (decode(text) == null) null
    else
      (WorkspaceJson.json.parseToJsonElement(text) as? JsonObject)?.let(::versionOf)
        ?: FIRST_VERSION

  fun health(text: String): FileHealth =
    when {
      decode(text) != null -> FileHealth.GOOD
      isNewer(text) -> FileHealth.NEWER
      else -> FileHealth.DAMAGED
    }

  private fun decodeObject(root: JsonObject): T? =
    if (listKey == null) decodeBody(JsonObject(root - VERSION_KEY))
    else root[listKey]?.let(::decodeBody)

  private fun decodeBody(body: JsonElement): T =
    WorkspaceJson.json.decodeFromJsonElement(serializer, body)

  private fun versionOf(root: JsonObject): Int =
    root[VERSION_KEY]?.let {
      requireNotNull(it.jsonPrimitive.intOrNull) { "schemaVersion is not a whole number" }
    } ?: FIRST_VERSION
}
