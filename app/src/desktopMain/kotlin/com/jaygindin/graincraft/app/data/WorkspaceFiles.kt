package com.jaygindin.graincraft.app.data

import com.jaygindin.graincraft.app.ui.theme.ThemeChoice
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.stock.RACK_SCHEMA_VERSION
import com.jaygindin.graincraft.core.stock.Rack
import com.jaygindin.graincraft.core.units.FractionPrecision
import com.jaygindin.graincraft.core.units.LengthUnit
import com.jaygindin.graincraft.core.wood.WoodSpecies
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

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
)
