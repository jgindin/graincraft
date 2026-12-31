package com.gindin.graincraft.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gindin.graincraft.app.data.AppSettings
import com.gindin.graincraft.app.data.StoredValue
import com.gindin.graincraft.app.data.WindowPlacement
import com.gindin.graincraft.app.data.WorkspaceStore
import kotlinx.coroutines.flow.StateFlow

/** The app-wide settings: they follow the store, and are saved on every change. */
class SettingsViewModel(store: WorkspaceStore) : ViewModel() {
  private val stored =
    StoredValue(
      AppSettings(),
      viewModelScope,
      store.outsideChanges,
      store.notices,
      "your settings",
      store::loadSettings,
      store::saveSettings,
    )
  val settings: StateFlow<AppSettings> = stored.value

  fun update(s: AppSettings) = stored.update(s)

  /**
   * Records where the window is and writes it, returning once it is on disk. It queues behind any
   * other settings write, and waits for the first load so the other settings are not lost.
   */
  suspend fun saveWindow(placement: WindowPlacement) = stored.updateAndWait {
    it.copy(window = placement)
  }
}
