package com.jaygindin.graincraft.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jaygindin.graincraft.app.data.AppSettings
import com.jaygindin.graincraft.app.data.StoredValue
import com.jaygindin.graincraft.app.data.WindowPlacement
import com.jaygindin.graincraft.app.data.WorkspaceStore
import kotlinx.coroutines.flow.StateFlow

/** The app-wide settings: they follow the store, and are saved on every change. */
class SettingsViewModel(store: WorkspaceStore) : ViewModel() {
  private val stored =
    StoredValue(
      AppSettings(),
      viewModelScope,
      store.outsideChanges,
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
