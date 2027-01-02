package com.gindin.graincraft.app.data

import com.gindin.graincraft.app.sync.SettingsKind
import com.gindin.graincraft.app.sync.combine
import com.gindin.graincraft.app.sync.parse
import com.gindin.graincraft.app.ui.theme.ThemeChoice
import com.gindin.graincraft.core.design.WorkspaceJson
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.RACK_SCHEMA_VERSION
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.sync.Side
import com.gindin.graincraft.core.units.FractionPrecision
import com.gindin.graincraft.core.units.LengthUnit
import com.gindin.graincraft.core.wood.WoodSpecies
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject

// Version 2 added the saw's tilt and depth limits and the minimum panel length.
internal val SHOP_PROFILE =
  SettingsFile("shop-profile", "shop profile", ShopProfile.serializer(), version = 2) {
    ShopProfile()
  }
internal val CUSTOM_WOODS =
  SettingsFile(
    "custom-woods",
    "custom woods",
    ListSerializer(WoodSpecies.serializer()),
    listKey = "woods",
  ) {
    emptyList()
  }
internal val SETTINGS =
  SettingsFile("settings", "settings", SharedSettings.serializer()) { SharedSettings() }
internal val DEVICE =
  SettingsFile("device", "device settings", DeviceSettings.serializer()) { DeviceSettings() }

// The settings file as versions without a device file wrote it, with the theme and window in it.
internal val COMBINED_SETTINGS =
  SettingsFile("settings", "settings", AppSettings.serializer()) { AppSettings() }
internal val RACK =
  SettingsFile("rack", "rack", Rack.serializer(), version = RACK_SCHEMA_VERSION) { Rack() }

/** The app settings that are the same on all of the owner's devices. */
@Serializable
internal data class SharedSettings(
  val units: LengthUnit = AppSettings().units,
  val precision: FractionPrecision = AppSettings().precision,
)

/** The app settings that belong to this device alone. */
@Serializable
internal data class DeviceSettings(
  val theme: ThemeChoice = AppSettings().theme,
  val window: WindowPlacement? = null,
  val account: String? = null,
  val deviceName: String? = null,
)

/**
 * The file with [value], which was changed from [basedOn], and the change that [current] has made
 * since. Null when there is nothing to combine.
 */
internal fun <T> SettingsFile<T>.combine(value: T, basedOn: T, current: String?): String? {
  val kind = SettingsKind.entries.firstOrNull { it.path == fileName }
  val changed = current?.let(::decode)
  if (kind == null || changed == null || changed == basedOn) return null
  // The edit being saved is the newest change there is.
  val mine = Side(kind.parse(encode(value)), changedAtMillis = 1)
  val theirs = Side(kind.parse(current), changedAtMillis = 0)
  val result = kind.combine(kind.parse(encode(basedOn)), mine, theirs).value
  return WorkspaceJson.json.encodeToString(JsonObject.serializer(), result)
}

/** The rack, or why it can't be used, without touching a file that is newer or can't be read. */
internal fun Disk.readRack(): RackLoad {
  val file = root.resolve(RACK.fileName)
  if (!Files.exists(file)) return RackLoad.Ready(Rack())
  val text = readOrNull(file)
  return when {
    text != null && RACK.isNewer(text) -> RackLoad.Newer
    else ->
      text?.let { RACK.decode(it) }?.let { RackLoad.Ready(it) }
        ?: RackLoad.Unreadable(RACK.fileName)
  }
}

/**
 * Copies the rack in [file] beside itself before [text], of a newer schema, replaces it: an older
 * version of the app refuses the new file, so the copy is the way back to that version. The first
 * copy of a schema stays, whatever comes later. What was agreed with an account after [file] no
 * longer counts for the rack then ([forgetNewerThan]).
 */
internal fun Disk.keepOlderRack(file: Path, text: String) {
  val before = if (Files.exists(file)) Files.readAllBytes(file) else return
  val new = RACK.versionIn(text) ?: 0
  // One that can't be read is no way back to anything.
  val old = RACK.versionIn(before.decodeToString()) ?: new
  if (old >= new) return
  val copy = file.resolveSibling("${RACK.stem}.schema-$old.json")
  if (!Files.exists(copy)) write(copy, before, Files.getLastModifiedTime(file).toMillis())
  forgetNewerThan(before.decodeToString())
}
