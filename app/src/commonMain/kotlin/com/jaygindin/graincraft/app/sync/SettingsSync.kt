package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.core.design.WorkspaceJson
import com.jaygindin.graincraft.core.stock.inRack
import com.jaygindin.graincraft.core.sync.Side
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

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
    apply(both, CombinedFile(if (keepHere) here else there, emptyList()))
  }

  private fun combined(both: Both): CombinedFile {
    val base = agreed?.commonBase(both.there, both.thereText)?.let { kind.parse(it.text) }
    // On joining, the settings already in use elsewhere win. A piece of lumber on both sides is one
    // that this device has synced before, so there the newer change does.
    val joins = joining != null && agreed == null && kind != SettingsKind.RACK
    val thereAt = if (joins) Long.MAX_VALUE else both.there.changedAtMillis
    val here = Side(kind.parse(both.here.text), both.here.changedAtMillis)
    val there = Side(kind.parse(both.thereText), thereAt)
    val inUse = if (kind == SettingsKind.WOODS) woodsInRack(here.value, there.value) else emptySet()
    return kind.combine(base, here, there, inUse)
  }

  /** The custom woods that pieces in the rack are, or all when the rack cannot be read. */
  private fun woodsInRack(here: JsonObject, there: JsonObject): Set<String> {
    if (pass.problems.any { it.path == SyncPaths.RACK }) return kind.idsIn(here) + kind.idsIn(there)
    val rack = pass.agreed(SyncPaths.RACK)?.let { rackOf(SettingsKind.RACK.parse(it.file.text)) }
    return rack?.inRack().orEmpty().map { it.woodId }.toSet()
  }

  /** One side is the newer for the whole file, so any one choice tells which. */
  private fun keptHere(both: Both, result: CombinedFile): Boolean {
    val choice = result.choices.first()
    val here: JsonElement = kind.parse(both.here.text)
    val value =
      choice.path.fold<String, JsonElement?>(here) { at, name ->
        (at as? JsonObject)?.get(name)
      }
    return value == choice.kept
  }

  private suspend fun apply(both: Both, result: CombinedFile) {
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
      pass.events +=
        SyncEvent.FieldsChosen(path, result.choices, both.there.device, keptHere(both, result))
    val toRelabel = result.relabelled.filter { it.removed == null }
    if (toRelabel.isNotEmpty()) pass.events += SyncEvent.Relabelled(toRelabel)
    if (sameThere) {
      pass.rememberTaken(path, both.there, text)
    } else {
      val replaced = FileText(path, both.thereText)
      pass.upload(path, FileText(path, text), both.there, replaced, both.there.history, changedAt)
    }
  }
}
