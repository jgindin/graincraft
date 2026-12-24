package com.jaygindin.graincraft.app.sync

import com.jaygindin.graincraft.core.design.DesignDecode
import com.jaygindin.graincraft.core.design.DesignJson
import com.jaygindin.graincraft.core.sync.DesignOutcome
import com.jaygindin.graincraft.core.sync.DesignState
import com.jaygindin.graincraft.core.sync.combineDesign
import com.jaygindin.graincraft.core.sync.copyName
import com.jaygindin.graincraft.core.sync.design
import com.jaygindin.graincraft.core.sync.sameAs

/** One side of a design: the file it is in, if any, and what that says. */
private class DesignSide<F>(val file: F?, val text: FileText?, val state: DesignState)

/** Syncs one design, which is in the library, in the trash or nowhere on each side. */
internal class DesignSync(private val pass: SyncPass, private val id: String) {
  private val livePath = SyncPaths.design(id)
  private val trashPath = SyncPaths.trashed(id)
  private val agreed = pass.agreed(id)

  suspend fun run() {
    // A board in the library wins over one of the same id in the trash, left by a half-done move.
    val here =
      pass.here[livePath]?.let { livePath to it } ?: pass.here[trashPath]?.let { trashPath to it }
    val there = pass.there[livePath] ?: pass.there[trashPath]
    if (agreed != null && isUnchanged(agreed, here, there)) {
      pass.remember(id, agreed.settled(pass.device.clock()))
      return
    }
    val hereText = here?.let { (path, file) -> FileText(path, file.text) }
    val thereText = there?.let { FileText(it.path, pass.read(it, agreed)) }
    if (listOfNotNull(hereText, thereText).any { !pass.isReadable(it.path, it.text) }) return
    val local = DesignSide(here?.second, hereText, stateOf(hereText))
    val remote = DesignSide(there, thereText, stateOf(thereText))
    val base = agreed?.commonBase(there, thereText?.text)?.let(::stateOf)
    when (val outcome = combineDesign(base, local.state, remote.state)) {
      is DesignOutcome.Settled -> settle(outcome.state, local, remote)
      is DesignOutcome.KeepBoth ->
        if (keepCopy(outcome.copy, local, remote)) settle(outcome.kept, local, remote)
    }
  }

  private fun isUnchanged(agreed: Agreed, here: Pair<String, LocalFile>?, there: RemoteFile?) =
    here?.first == agreed.file.path &&
      here.second.text == agreed.file.text &&
      there?.path == agreed.file.path &&
      there.version == agreed.version

  private fun stateOf(file: FileText?): DesignState {
    val design = file?.let { DesignJson.decode(it.text) as? DesignDecode.Ok }?.design
    return when {
      design == null -> DesignState.Gone
      file.path == livePath -> DesignState.Live(design)
      else -> DesignState.Trashed(design)
    }
  }

  private fun fileOf(state: DesignState, sides: List<DesignSide<*>>): FileText? {
    val design = state.design ?: return null
    // The text a side already has is kept as it is, so nothing is rewritten for its formatting.
    return sides.firstOrNull { it.state sameAs state }?.text
      ?: FileText(
        if (state is DesignState.Live) livePath else trashPath,
        DesignJson.encode(design),
      )
  }

  private suspend fun settle(
    state: DesignState,
    local: DesignSide<LocalFile>,
    remote: DesignSide<RemoteFile>,
  ) {
    val file = fileOf(state, listOf(remote, local))
    val changedAt =
      (if (state sameAs remote.state) remote.file?.changedAtMillis else null)
        ?: (if (state sameAs local.state) local.file?.changedAtMillis else null)
        ?: pass.device.clock()
    if (!(state sameAs local.state) && !moveLocal(file, changedAt)) return
    when {
      remote.file == null || remote.text == null || !(state sameAs remote.state) ->
        if (file == null) forget() else moveRemote(file, remote, changedAt)
      else -> pass.rememberTaken(id, remote.file, remote.text.text)
    }
  }

  /** The design is gone from this device, and so from the provider. */
  private suspend fun forget() {
    if (deleteRemote(keep = null)) pass.remember(id, null)
  }

  /** Puts [file] in place on this device and clears the design's other place. */
  private suspend fun moveLocal(file: FileText?, changedAtMillis: Long): Boolean {
    if (file != null && !pass.replace(file.path, file.text, changedAtMillis)) return false
    val other = listOf(livePath, trashPath).filter { it != file?.path && it in pass.here }
    return other.all { pass.replace(it, null, changedAtMillis) }
  }

  private suspend fun moveRemote(
    file: FileText,
    remote: DesignSide<RemoteFile>,
    changedAtMillis: Long,
  ) {
    val uploaded =
      pass.upload(
        id,
        file,
        over = pass.there[file.path],
        replaced = remote.text,
        parents = remote.file?.history ?: agreed?.history,
        changedAtMillis,
      )
    if (uploaded) deleteRemote(keep = file.path)
  }

  private suspend fun deleteRemote(keep: String?): Boolean =
    listOf(livePath, trashPath)
      .filter { it != keep }
      .mapNotNull { pass.there[it] }
      .all { pass.delete(it) }

  /** Saves [state] on this device under an id of its own; the next pass uploads it. */
  private suspend fun keepCopy(
    state: DesignState,
    local: DesignSide<LocalFile>,
    remote: DesignSide<RemoteFile>,
  ): Boolean {
    val design = checkNotNull(state.design)
    // The id comes from the contents, so a sync that was interrupted finds its copy, which the
    // owner may have edited since.
    val copyId = contentId(DesignJson.encode(design))
    if (SyncPaths.design(copyId) in pass.here || SyncPaths.trashed(copyId) in pass.here) return true
    val live = state is DesignState.Live
    val name = if (live) copyName(design.name, pass.device.deviceName) else design.name
    val changedAt =
      if (state === local.state) local.file?.changedAtMillis else remote.file?.changedAtMillis
    val kept =
      pass.replace(
        if (live) SyncPaths.design(copyId) else SyncPaths.trashed(copyId),
        DesignJson.encode(design.copy(id = copyId, name = name)),
        changedAt ?: pass.device.clock(),
      )
    if (kept) pass.again = true
    if (kept && live) pass.events += SyncEvent.CopyKept(id, copyId, name)
    return kept
  }
}
