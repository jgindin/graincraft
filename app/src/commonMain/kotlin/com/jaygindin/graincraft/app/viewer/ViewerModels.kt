package com.jaygindin.graincraft.app.viewer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jaygindin.graincraft.app.AppGraph
import com.jaygindin.graincraft.app.data.AppSettings
import com.jaygindin.graincraft.app.ui.library.LibraryViewModel
import com.jaygindin.graincraft.app.ui.settings.SettingsViewModel
import com.jaygindin.graincraft.app.ui.shop.ShopViewModel
import com.jaygindin.graincraft.app.ui.woods.WoodsViewModel
import com.jaygindin.graincraft.core.units.UnitFormatter
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** The view models every screen of the viewer shares, so all see the same woods and profile. */
internal class ViewerModels(
  val settings: SettingsViewModel,
  val woods: WoodsViewModel,
  val shop: ShopViewModel,
  val library: LibraryViewModel,
  val units: UnitsViewModel,
)

/**
 * The formatter the settings ask for. It is a view model because Android builds the screens afresh
 * when the device is turned while keeping the view models, and those need a formatter that goes on
 * following the settings.
 */
internal class UnitsViewModel(settings: StateFlow<AppSettings>) : ViewModel() {
  val formatter: StateFlow<UnitFormatter> =
    settings
      .map(::formatterOf)
      .stateIn(viewModelScope, SharingStarted.Eagerly, formatterOf(settings.value))

  private fun formatterOf(settings: AppSettings) = UnitFormatter(settings.units, settings.precision)
}

@Composable
internal fun rememberViewerModels(graph: AppGraph): ViewerModels {
  val settings = viewModel { SettingsViewModel(graph.store) }
  val woods = viewModel { WoodsViewModel(graph.store) }
  val shop = viewModel { ShopViewModel(graph.store) }
  val units = viewModel { UnitsViewModel(settings.settings) }
  val library = viewModel {
    LibraryViewModel(
      graph,
      { woods.woods.value },
      { shop.profile.value },
      { units.formatter.value },
    )
  }
  val formatterNow by units.formatter.collectAsState()
  val woodsNow by woods.woods.collectAsState()
  val profileNow by shop.profile.collectAsState()
  // Thumbnails are compiled from these, so they are rebuilt when any of them changes.
  LaunchedEffect(formatterNow, woodsNow, profileNow) { library.inputsChanged() }
  return ViewerModels(settings, woods, shop, library, units)
}
