package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.core.design.WorkspaceJson
import com.jaygindin.graincraft.core.sync.CombinedFields
import com.jaygindin.graincraft.core.sync.ItemsSide
import com.jaygindin.graincraft.core.sync.Side
import com.jaygindin.graincraft.core.sync.combineFields
import com.jaygindin.graincraft.core.sync.combineItems
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val VERSION_KEY = "schemaVersion"

/** Combines two versions of this file that both started from [base]. */
internal fun SettingsKind.combine(base: JsonObject?, a: Side, b: Side): CombinedFields {
  val result = if (listKey == null) combineFields(base, a, b, tables) else items(base, a, b)
  // An older app writes the file with an older version but without losing the newer fields.
  val version = maxOf(versionOf(a.value), versionOf(b.value))
  return result.copy(
    value = JsonObject(result.value + (VERSION_KEY to JsonPrimitive(version))),
    choices = result.choices.filter { it.path != listOf(VERSION_KEY) },
  )
}

private fun SettingsKind.items(base: JsonObject?, a: Side, b: Side): CombinedFields {
  val result =
    combineItems(
      base?.let { itemsOf(it) }.orEmpty(),
      ItemsSide(itemsOf(a.value), a.changedAtMillis),
      ItemsSide(itemsOf(b.value), b.changedAtMillis),
    )
  val list = mapOf(checkNotNull(listKey) to JsonArray(result.items))
  return CombinedFields(JsonObject(list), result.choices)
}

/** The file as an object, whatever version wrote it: early lists had no object around them. */
internal fun SettingsKind.parse(text: String): JsonObject {
  val root = WorkspaceJson.json.parseToJsonElement(text)
  return if (root is JsonArray) JsonObject(mapOf(checkNotNull(listKey) to root))
  else root.jsonObject
}

private fun SettingsKind.itemsOf(file: JsonObject): List<JsonObject> =
  file[listKey]?.jsonArray.orEmpty().map { it.jsonObject }

private fun versionOf(file: JsonObject): Int = file[VERSION_KEY]?.jsonPrimitive?.int ?: 1
