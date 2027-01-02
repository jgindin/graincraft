package com.gindin.graincraft.app.testutil

import com.gindin.graincraft.app.AppGraph
import com.gindin.graincraft.app.platform.ExternalBrowser
import com.gindin.graincraft.app.platform.FileDialogs
import com.gindin.graincraft.app.platform.SaveResult
import com.gindin.graincraft.app.platform.SkiaArgbImageFactory
import com.gindin.graincraft.app.sync.Storage
import com.gindin.graincraft.app.ui.lumber.LumberPlanner
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** File dialogs that return scripted answers and record what they were asked. */
class FakeFileDialogs : FileDialogs {
  data class Save(val suggestedName: String, val extension: String, val contents: String)

  /** What the next "open" returns: the file's text, or null for a cancelled dialog. */
  var openResult: String? = null

  /** What every "save" returns. */
  var saveResult: SaveResult = SaveResult.Saved("/home/maker/Documents/saved")

  /** When set, the next "open" throws it, as reading an unreadable file would. */
  var openFailure: Exception? = null

  var openCount = 0
    private set

  val saves = mutableListOf<Save>()

  override suspend fun openDesignFile(): String? {
    openCount++
    openFailure?.let { throw it }
    return openResult
  }

  override suspend fun saveFile(
    suggestedName: String,
    extension: String,
    contents: String,
  ): SaveResult {
    saves += Save(suggestedName, extension, contents)
    return saveResult
  }
}

/** Records every file and folder the app asks to show. */
class FakeExternalBrowser : ExternalBrowser {
  val openedFiles = mutableListOf<String>()
  val openedFolders = mutableListOf<String>()
  val openedPages = mutableListOf<String>()

  override fun openFile(path: String) {
    openedFiles += path
  }

  override fun openFolder(path: String) {
    openedFolders += path
  }

  override fun openPage(url: String) {
    openedPages += url
  }
}

/** The platform fakes together, and an [AppGraph] built from them. */
class FakePlatform(
  val store: FakeWorkspaceStore = FakeWorkspaceStore(),
  var nowMillis: Long = 1_700_000_000_000L,
  registered: Boolean = true,
  compute: CoroutineDispatcher = Dispatchers.Unconfined,
  planner: LumberPlanner = LumberPlanner(),
) {
  val dialogs = FakeFileDialogs()
  val browser = FakeExternalBrowser()
  private var nextId = 0

  val storageHost = FakeStorageHost(registered)
  val storage =
    Storage(
      storageHost,
      clock = { nowMillis },
      newId = { "write-${++nextId}".padEnd(8, '0') },
      CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
    )

  /** Ids `id-1`, `id-2`, ... in order. */
  val graph: AppGraph =
    AppGraph(
      store,
      dialogs,
      browser,
      clock = { nowMillis },
      newId = { "id-${++nextId}" },
      images = SkiaArgbImageFactory,
      storage = storage,
      compute = compute,
      lumberPlanner = planner,
    )
}
