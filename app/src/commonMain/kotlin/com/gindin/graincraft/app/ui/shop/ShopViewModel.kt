package com.gindin.graincraft.app.ui.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gindin.graincraft.app.data.StoredValue
import com.gindin.graincraft.app.data.WorkspaceStore
import com.gindin.graincraft.core.shop.ShopProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow

/** The shop profile: it follows the store, and is saved on every change. */
class ShopViewModel(store: WorkspaceStore) : ViewModel() {
  private val stored =
    StoredValue(
      ShopProfile(),
      viewModelScope,
      store.outsideChanges,
      store.notices,
      "your shop setup",
      store::loadShopProfile,
      store::saveShopProfile,
    )
  val profile: StateFlow<ShopProfile> = stored.value

  private var lastSave: Job? = null

  /**
   * Applies [change] to the profile as it is now, which can be newer than the one on screen: a
   * click on one control first commits the length still being typed in another.
   */
  fun update(change: (ShopProfile) -> ShopProfile) {
    lastSave = stored.update(change(stored.value.value))
  }

  fun resetToDefaults() = update { ShopProfile() }

  /**
   * Waits for the last change to be written, and tries again if it could not be; the window calls
   * this before it closes.
   */
  suspend fun flush() {
    lastSave?.join()
    stored.flush()
  }
}
