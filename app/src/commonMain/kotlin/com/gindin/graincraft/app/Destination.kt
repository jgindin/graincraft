package com.gindin.graincraft.app

import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_carpenter
import graincraft.app.generated.resources.ic_forest
import graincraft.app.generated.resources.ic_grid_view
import graincraft.app.generated.resources.ic_settings
import graincraft.app.generated.resources.ic_shelves
import org.jetbrains.compose.resources.DrawableResource

/** The five places the rail switches between, top to bottom. */
enum class Destination(val label: String) {
  DESIGNS("Designs"),
  LUMBER("Lumber"),
  SHOP("Shop"),
  WOODS("Woods"),
  SETTINGS("Settings"),
}

/** `designs`, `woods`, ...: the suffix of the rail item's and the screen's test tags. */
internal val Destination.tagName: String
  get() = name.lowercase()

internal val Destination.icon: DrawableResource
  get() =
    when (this) {
      Destination.DESIGNS -> Res.drawable.ic_grid_view
      Destination.LUMBER -> Res.drawable.ic_shelves
      Destination.SHOP -> Res.drawable.ic_carpenter
      Destination.WOODS -> Res.drawable.ic_forest
      Destination.SETTINGS -> Res.drawable.ic_settings
    }
