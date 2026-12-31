package com.gindin.graincraft.app.ui.woods

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.StoredValue
import com.gindin.graincraft.app.data.WorkspaceStore
import com.gindin.graincraft.core.wood.Rating
import com.gindin.graincraft.core.wood.WoodSpecies
import com.gindin.graincraft.core.wood.Woods
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The filter chips above the woods list; several can be on at once. */
enum class WoodFilter {
  /** Only woods rated Recommended for both edge and end grain. */
  RECOMMENDED_ONLY,

  /** Hides woods rated Not suitable for either grain. */
  HIDE_NOT_SUITABLE,

  /** Only the user's own woods. */
  CUSTOM,
}

/**
 * The species the app knows: built-ins plus the user's custom woods, which follow the store and are
 * saved on every change. The editor and the library read [woods] too.
 */
class WoodsViewModel(private val store: WorkspaceStore) : ViewModel() {
  private val stored =
    StoredValue(
      emptyList(),
      viewModelScope,
      store.outsideChanges,
      store.notices,
      "your custom woods",
      store::loadCustomWoods,
      store::saveCustomWoods,
    )
  val woods: StateFlow<Woods> =
    stored.value
      .map { Woods(it) }
      .stateIn(viewModelScope, SharingStarted.Eagerly, Woods(stored.value.value))

  private val queryState = MutableStateFlow("")
  val query: StateFlow<String> = queryState.asStateFlow()

  private val filterState = MutableStateFlow(emptySet<WoodFilter>())
  val filters: StateFlow<Set<WoodFilter>> = filterState.asStateFlow()

  /** [woods] narrowed by the search text and filters. */
  val visible: StateFlow<List<WoodSpecies>> =
    combine(woods, queryState, filterState) { woods, query, filters ->
        woods.all.filter { matches(it, query, filters) }
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, woods.value.all)

  fun setQuery(q: String) {
    queryState.value = q
  }

  fun setFilter(f: WoodFilter, on: Boolean) {
    filterState.value = if (on) filterState.value + f else filterState.value - f
  }

  /** Adds [w], or replaces the custom wood with the same id. */
  fun saveCustom(w: WoodSpecies) {
    val kept = stored.value.value
    val replaced = kept.any { it.id == w.id }
    change(if (replaced) kept.map { if (it.id == w.id) w else it } else kept + w)
  }

  /**
   * Why the custom wood [id] can't be deleted, or null when it can. Pieces still in the rack name
   * it, and the rack keeps only the wood's id, so deleting it would leave them as an unknown wood.
   */
  suspend fun deleteBlockedReason(id: String): String? =
    when (val rack = store.loadRack()) {
      is RackLoad.Ready -> {
        val count = rack.rack.pieces.count { it.woodId == id && it.removed == null }
        when (count) {
          0 -> null
          1 -> "1 piece in your rack is this wood."
          else -> "$count pieces in your rack are this wood."
        }
      }
      else -> "Your rack can't be read, so this wood can't be checked."
    }

  /** Deletes the custom wood [id] unless [deleteBlockedReason] says it can't be. */
  fun deleteCustom(id: String) {
    viewModelScope.launch {
      store.notices.attempt("delete the wood") {
        if (deleteBlockedReason(id) == null) change(stored.value.value.filterNot { it.id == id })
      }
    }
  }

  /** Waits for the last change to be written; the window calls this before it closes. */
  suspend fun flush() = stored.flush()

  private fun change(customs: List<WoodSpecies>) {
    stored.update(customs)
  }
}

private fun matches(wood: WoodSpecies, query: String, filters: Set<WoodFilter>): Boolean {
  val needle = query.trim()
  val ratings = listOf(wood.suitability.edgeGrain.rating, wood.suitability.endGrain.rating)
  return (needle.isEmpty() ||
    wood.name.contains(needle, ignoreCase = true) ||
    wood.botanicalName.contains(needle, ignoreCase = true)) &&
    (WoodFilter.CUSTOM !in filters || wood.custom) &&
    (WoodFilter.RECOMMENDED_ONLY !in filters || ratings.all { it == Rating.RECOMMENDED }) &&
    (WoodFilter.HIDE_NOT_SUITABLE !in filters || ratings.none { it == Rating.NOT_SUITABLE })
}
