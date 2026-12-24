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

/** Both versions of a settings file. */
private class Both(val here: LocalFile, val there: RemoteFile, val thereText: String)

/** Syncs one of the app's own files, which is never deleted: missing on one side, it is copied. */
internal class SettingsSync(
  private val pass: SyncPass,
  private val kind: SettingsKind,
  private val joining: ShopChoice?,
) {
  private val path = kind.path
  private val agreed = pass.agreed(path)

  suspend fun run() {
    val here = pass.here[path]
    val there = pass.there[path]
    when {
      there == null -> if (here == null) pass.remember(path, null) else uploadNew(here)
      here == null -> take(there, pass.read(there, agreed))
      isUnchanged(here, there) ->
        pass.remember(path, checkNotNull(agreed).settled(pass.device.clock()))
      else -> combineBoth(Both(here, there, pass.read(there, agreed)))
    }
  }

  private fun isUnchanged(here: LocalFile, there: RemoteFile) =
    agreed != null &&
      !here.setAside &&
      here.text == agreed.file.text &&
      there.version == agreed.version

  private suspend fun uploadNew(here: LocalFile) {
    if (!pass.isReadable(path, here.text)) return
    val file = FileText(path, here.text)
    pass.upload(path, file, null, null, agreed?.history, here.changedAtMillis)
  }

  private suspend fun take(there: RemoteFile, text: String) {
    if (!pass.isReadable(path, text)) return
    if (pass.replace(path, text, there.changedAtMillis)) pass.rememberTaken(path, there, text)
  }

  private suspend fun combineBoth(both: Both) {
    val readable = pass.isReadable(path, both.here.text) && pass.isReadable(path, both.thereText)
    when {
      !readable -> return
      both.here.setAside -> take(both.there, both.thereText)
      kind == SettingsKind.SHOP && joining != null && agreed == null -> chooseShop(both, joining)
      else -> apply(both, combined(both))
    }
  }

  /** On joining, the owner chose one shop profile; the other is kept beside it. */
  private suspend fun chooseShop(both: Both, choice: ShopChoice) {
    val here = kind.parse(both.here.text)
    val there = kind.parse(both.thereText)
    val keepHere = choice == ShopChoice.THIS_DEVICE
    val dropped = if (keepHere) both.thereText else both.here.text
    val differs = shopDifferences(both.here.text, both.thereText).isNotEmpty()
    if (differs && !isUntouchedShop(dropped))
      pass.local.keepBeside("shop-profile.replaced-${pass.device.clock()}.json", dropped)
    apply(both, CombinedFields(if (keepHere) here else there, emptyList()))
  }

  private fun combined(both: Both): CombinedFields {
    val base = agreed?.commonBase(both.there, both.thereText)?.let { kind.parse(it.text) }
    // On joining, the settings already in use elsewhere win.
    val thereAt =
      if (joining != null && agreed == null) Long.MAX_VALUE else both.there.changedAtMillis
    val here = Side(kind.parse(both.here.text), both.here.changedAtMillis)
    val there = Side(kind.parse(both.thereText), thereAt)
    val result = if (kind.listKey == null) fields(base, here, there) else items(base, here, there)
    // An older app writes the file with an older version but without losing the newer fields.
    val version = maxOf(versionOf(here.value), versionOf(there.value))
    return result.copy(
      value = JsonObject(result.value + (VERSION_KEY to JsonPrimitive(version))),
      choices = result.choices.filter { it.path != listOf(VERSION_KEY) },
    )
  }

  private fun fields(base: JsonObject?, here: Side, there: Side) =
    combineFields(base, here, there, kind.tables)

  private fun items(base: JsonObject?, here: Side, there: Side): CombinedFields {
    val result =
      combineItems(
        base?.let { kind.itemsOf(it) }.orEmpty(),
        ItemsSide(kind.itemsOf(here.value), here.changedAtMillis),
        ItemsSide(kind.itemsOf(there.value), there.changedAtMillis),
      )
    val list = mapOf(checkNotNull(kind.listKey) to JsonArray(result.items))
    return CombinedFields(JsonObject(list), result.choices)
  }

  private suspend fun apply(both: Both, result: CombinedFields) {
    val changedAt = maxOf(both.here.changedAtMillis, both.there.changedAtMillis)
    val sameHere = result.value == kind.parse(both.here.text)
    val sameThere = result.value == kind.parse(both.thereText)
    val text =
      when {
        sameThere -> both.thereText
        sameHere -> both.here.text
        else -> WorkspaceJson.json.encodeToString(JsonObject.serializer(), result.value)
      }
    // Checked before writing: a value only a newer app knows must not reach this device's file.
    if (!pass.isReadable(path, text)) return
    val keptHere = text == both.here.text || pass.replace(path, text, changedAt)
    if (!keptHere) return
    if (result.choices.isNotEmpty())
      pass.events += SyncEvent.FieldsChosen(path, result.choices, both.there.device)
    if (sameThere) {
      pass.rememberTaken(path, both.there, text)
    } else {
      val replaced = FileText(path, both.thereText)
      pass.upload(path, FileText(path, text), both.there, replaced, both.there.history, changedAt)
    }
  }
}

/** The file as an object, whatever version wrote it: early lists had no object around them. */
private fun SettingsKind.parse(text: String): JsonObject {
  val root = WorkspaceJson.json.parseToJsonElement(text)
  return if (root is JsonArray) JsonObject(mapOf(checkNotNull(listKey) to root))
  else root.jsonObject
}

private fun SettingsKind.itemsOf(file: JsonObject): List<JsonObject> =
  file[listKey]?.jsonArray.orEmpty().map { it.jsonObject }

private fun versionOf(file: JsonObject): Int = file[VERSION_KEY]?.jsonPrimitive?.int ?: 1
