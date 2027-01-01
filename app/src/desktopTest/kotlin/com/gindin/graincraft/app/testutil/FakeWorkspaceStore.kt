package com.gindin.graincraft.app.testutil

import com.gindin.graincraft.app.data.AppSettings
import com.gindin.graincraft.app.data.RackLoad
import com.gindin.graincraft.app.data.StoreNotices
import com.gindin.graincraft.app.data.StoredDesign
import com.gindin.graincraft.app.data.WorkspaceStore
import com.gindin.graincraft.app.sync.conflictCopyId
import com.gindin.graincraft.core.design.BoardDesign
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.Rack
import com.gindin.graincraft.core.sync.sameBoard
import com.gindin.graincraft.core.wood.WoodSpecies
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

private const val TRASH_MILLIS = 30L * 24 * 60 * 60 * 1000

/**
 * An in-memory [WorkspaceStore] that keeps every value it is given and records every save, so tests
 * can both script what is "on disk" and check what the app wrote.
 */
class FakeWorkspaceStore(
  var settings: AppSettings = AppSettings(),
  var shopProfile: ShopProfile = ShopProfile(),
  var customWoods: List<WoodSpecies> = emptyList(),
  var rack: RackLoad = RackLoad.Ready(Rack()),
  private val clock: () -> Long = { 0L },
  override val rootDescription: String = "/home/maker/.local/share/graincraft-studio",
) : WorkspaceStore {
  override val notices = StoreNotices()
  override val outsideChanges = MutableStateFlow(0)

  /** Runs once, just before the next design save, as a sync ending at that moment would. */
  var beforeSave: (() -> Unit)? = null

  /** Changes what is stored as a sync would, and announces it. */
  fun changeOutside(change: FakeWorkspaceStore.() -> Unit) {
    change()
    outsideChanges.value++
  }

  /** Designs by id. */
  val designs = linkedMapOf<String, BoardDesign>()

  /** Trashed designs by id, with the time they were trashed. */
  val trash = linkedMapOf<String, Pair<BoardDesign, Long>>()

  /** Files that cannot be opened, listed after the readable designs. */
  val unreadable = mutableListOf<StoredDesign.Unreadable>()

  /** When set, every design write (save, trash, restore) throws it, as a full disk would. */
  var writeFailure: Exception? = null

  val savedSettings = mutableListOf<AppSettings>()
  val savedDesigns = mutableListOf<BoardDesign>()
  val savedShopProfiles = mutableListOf<ShopProfile>()
  val savedCustomWoods = mutableListOf<List<WoodSpecies>>()
  val savedRacks = mutableListOf<Rack>()

  /** When set, a design save waits for it, as on a slow disk. */
  var designSaveGate: CompletableDeferred<Unit>? = null

  /** When set, a rack save waits for it, as on a slow disk. */
  var rackSaveGate: CompletableDeferred<Unit>? = null

  /** How many times the designs were listed, once for each library refresh. */
  var listCount = 0
    private set

  override suspend fun listDesigns(): List<StoredDesign> =
    also { listCount++ }
      .designs
      .values
      .sortedByDescending { it.updatedAtMillis }
      .map { StoredDesign.Readable("${it.id}.graincraft.json", it) } +
      unreadable.sortedBy { it.fileName }

  override suspend fun saveDesign(design: BoardDesign, basedOn: BoardDesign?): Boolean {
    designSaveGate?.await()
    writeFailure?.let { throw it }
    beforeSave?.also { beforeSave = null }?.invoke()
    val current = designs[design.id]
    if (basedOn != null && current != null && !current.sameBoard(basedOn)) return false
    savedDesigns += design
    designs[design.id] = design
    return true
  }

  override suspend fun trashDesign(id: String) {
    writeFailure?.let { throw it }
    val design = designs.remove(id) ?: return
    trash[id]?.let { (older, at) ->
      if (!older.sameBoard(design))
        conflictCopyId(older).let { trash[it] = older.copy(id = it) to at }
    }
    trash[id] = design to clock()
  }

  override suspend fun restoreDesign(id: String) {
    writeFailure?.let { throw it }
    val (design, _) = trash[id] ?: return
    check(id !in designs) { "A design $id already exists" }
    trash.remove(id)
    designs[id] = design
  }

  override suspend fun purgeTrash(nowMillis: Long) {
    trash.entries.removeAll { (_, entry) -> nowMillis - entry.second > TRASH_MILLIS }
  }

  override suspend fun loadShopProfile(): ShopProfile = shopProfile

  override suspend fun saveShopProfile(p: ShopProfile, basedOn: ShopProfile?): ShopProfile {
    savedShopProfiles += p
    shopProfile = p
    return p
  }

  override suspend fun loadCustomWoods(): List<WoodSpecies> = customWoods

  override suspend fun saveCustomWoods(
    w: List<WoodSpecies>,
    basedOn: List<WoodSpecies>?,
  ): List<WoodSpecies> {
    savedCustomWoods += w
    customWoods = w
    return w
  }

  override suspend fun loadSettings(): AppSettings = settings

  override suspend fun saveSettings(s: AppSettings, basedOn: AppSettings?): AppSettings {
    savedSettings += s
    settings = s
    return s
  }

  override suspend fun loadRack(): RackLoad = rack

  override suspend fun saveRack(rack: Rack, basedOn: Rack?): Rack {
    rackSaveGate?.await()
    check(this.rack is RackLoad.Ready) { "rack.json can't be read and is not overwritten" }
    savedRacks += rack
    this.rack = RackLoad.Ready(rack)
    return rack
  }

  override suspend fun startNewRack(): String {
    check(rack is RackLoad.Unreadable) { "rack.json is not unreadable" }
    rack = RackLoad.Ready(Rack())
    return "rack.unreadable-${clock()}.json"
  }
}
