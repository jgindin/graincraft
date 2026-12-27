package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.core.design.WorkspaceJson
import com.jaygindin.graincraft.core.stock.RACK_SCHEMA_VERSION
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.stock.StockPiece
import com.jaygindin.graincraft.core.sync.CombinedFields
import com.jaygindin.graincraft.core.sync.FieldChoice
import com.jaygindin.graincraft.core.sync.ItemsSide
import com.jaygindin.graincraft.core.sync.RackSide
import com.jaygindin.graincraft.core.sync.Side
import com.jaygindin.graincraft.core.sync.combineFields
import com.jaygindin.graincraft.core.sync.combineItems
import com.jaygindin.graincraft.core.sync.combineRacks
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val VERSION_KEY = "schemaVersion"

/**
 * A combined file.
 *
 * @param relabelled the rack's pieces that got a new label.
 */
internal class CombinedFile(
  val value: JsonObject,
  val choices: List<FieldChoice>,
  val relabelled: List<StockPiece> = emptyList(),
)

/**
 * Combines two versions of this file that both started from [base].
 *
 * @param inUse the ids of the items that stay although one side deleted them.
 */
internal fun SettingsKind.combine(
  base: JsonObject?,
  a: Side,
  b: Side,
  inUse: Set<String> = emptySet(),
): CombinedFile {
  if (this == SettingsKind.RACK) return combineRackFiles(base, a, b)
  val result = if (listKey == null) combineFields(base, a, b, tables) else items(base, a, b, inUse)
  // An older app writes the file with an older version but without losing the newer fields.
  val version = maxOf(versionOf(a.value), versionOf(b.value))
  return CombinedFile(
    JsonObject(result.value + (VERSION_KEY to JsonPrimitive(version))),
    result.choices.filter { it.path != listOf(VERSION_KEY) },
  )
}

private fun SettingsKind.items(
  base: JsonObject?,
  a: Side,
  b: Side,
  inUse: Set<String>,
): CombinedFields {
  val result =
    combineItems(
      base?.let { itemsOf(it) }.orEmpty(),
      ItemsSide(itemsOf(a.value), a.changedAtMillis),
      ItemsSide(itemsOf(b.value), b.changedAtMillis),
      inUse,
    )
  val list = mapOf(checkNotNull(listKey) to JsonArray(result.items))
  return CombinedFields(JsonObject(list), result.choices)
}

/** Its choices name the piece by its label, which is what the owner knows it by. */
private fun combineRackFiles(base: JsonObject?, a: Side, b: Side): CombinedFile {
  val result =
    combineRacks(
      base?.let(::rackOf),
      RackSide(rackOf(a.value), a.changedAtMillis),
      RackSide(rackOf(b.value), b.changedAtMillis),
    )
  val labels = result.rack.pieces.associate { it.id to it.label.toString() }
  val fields = WorkspaceJson.json.encodeToJsonElement(Rack.serializer(), result.rack).jsonObject
  return CombinedFile(
    JsonObject(mapOf(VERSION_KEY to JsonPrimitive(RACK_SCHEMA_VERSION)) + fields),
    result.choices.map {
      it.copy(path = listOf(labels.getValue(it.path.first())) + it.path.drop(1))
    },
    result.relabelled,
  )
}

/** The rack in a file that this app can read. */
internal fun rackOf(file: JsonObject): Rack =
  WorkspaceJson.json.decodeFromJsonElement(Rack.serializer(), file)

/** The ids of the items in a file that is a list. */
internal fun SettingsKind.idsIn(file: JsonObject): Set<String> =
  itemsOf(file).map { it.getValue("id").jsonPrimitive.content }.toSet()

/** The file as an object, whatever version wrote it: early lists had no object around them. */
internal fun SettingsKind.parse(text: String): JsonObject {
  val root = WorkspaceJson.json.parseToJsonElement(text)
  return if (root is JsonArray) JsonObject(mapOf(checkNotNull(listKey) to root))
  else root.jsonObject
}

private fun SettingsKind.itemsOf(file: JsonObject): List<JsonObject> =
  file[listKey]?.jsonArray.orEmpty().map { it.jsonObject }

private fun versionOf(file: JsonObject): Int = file[VERSION_KEY]?.jsonPrimitive?.int ?: 1
