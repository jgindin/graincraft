package com.gindin.graincraft.app.ui.lumber

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.packet.EARLIER_VERSION
import com.gindin.graincraft.core.stock.BoardBuild
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_expand_more
import org.jetbrains.compose.resources.painterResource

/**
 * The heading of what comes from the owner's lumber, when [shown] because something does, with
 * Start board beside it, or once there is a [build] in progress the menu of what can be done with
 * it.
 *
 * @param actions null where the board is only to look at, or the rack can't change.
 */
@Composable
internal fun FromYourLumberHeading(
  shown: Boolean,
  build: BoardBuild?,
  compiled: CompiledDesign,
  actions: BoardLumber?,
) {
  if (!shown && actions == null) return
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.weight(1f)) {
      if (shown) Text("From your lumber", style = MaterialTheme.typography.titleSmall)
    }
    if (actions != null) {
      if (build == null) {
        FilledTonalButton(
          onClick = actions.starting::open,
          modifier = Modifier.testTag("board-start"),
        ) {
          Text("Start board")
        }
      } else {
        InProgressMenu(compiled.design.name, build.id, actions)
      }
    }
  }
}

@Composable
private fun InProgressMenu(name: String, buildId: String, actions: BoardLumber) {
  var open by remember { mutableStateOf(false) }
  var stopping by rememberSaveable { mutableStateOf(false) }
  fun choose(action: () -> Unit) {
    open = false
    action()
  }
  Box {
    OutlinedButton(onClick = { open = true }, modifier = Modifier.testTag("board-menu")) {
      Text("In progress")
      Icon(painterResource(Res.drawable.ic_expand_more), contentDescription = null)
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
      DropdownMenuItem(
        text = { Text("Mark as built") },
        onClick = { choose { actions.finishing.openMarkBuilt(buildId) } },
        modifier = Modifier.testTag("board-mark-built"),
      )
      DropdownMenuItem(
        text = { Text("Plan again") },
        onClick = { choose(actions::planAgain) },
        modifier = Modifier.testTag("board-plan-again"),
      )
      DropdownMenuItem(
        text = { Text("Stop") },
        onClick = { choose { stopping = true } },
        modifier = Modifier.testTag("board-stop"),
      )
    }
  }
  if (stopping) {
    AlertDialog(
      onDismissRequest = { stopping = false },
      title = { Text("Stop $name?") },
      text = { Text("Its lumber is released. Pieces already cut stay cut.") },
      confirmButton = {
        TextButton(
          onClick = {
            stopping = false
            actions.stop()
          },
          modifier = Modifier.testTag("board-stop-confirm"),
        ) {
          Text("Stop")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { stopping = false },
          modifier = Modifier.testTag("board-stop-cancel"),
        ) {
          Text("Cancel")
        }
      },
    )
  }
}

/** What has happened to a board in progress since it was started, and what can be done about it. */
@Composable
internal fun ProgressNotes(lumber: BoardLumberState, actions: BoardLumber?) {
  if (lumber.stale) {
    Note(EARLIER_VERSION, "board-stale") {
      if (actions != null) {
        TextButton(
          onClick = actions::planAgain,
          modifier = Modifier.testTag("board-stale-plan-again"),
        ) {
          Text("Plan again")
        }
      }
    }
  }
  lumber.lost.forEach { Note(lostText(it), "board-lost-${it.pieceId}") }
  val offered = lumber.offer?.pieces.orEmpty()
  offered.forEachIndexed { i, planned ->
    val last = i == offered.lastIndex
    val text = "${planned.piece.label} can give ${stripCount(planned.gives.size)}."
    Note(text, "board-offer-${planned.piece.id}") {
      if (last && actions != null) {
        TextButton(
          onClick = actions::claimOffer,
          modifier = Modifier.testTag("board-offer-use"),
        ) {
          Text(if (offered.size == 1) "Use it" else "Use them")
        }
      }
    }
  }
}

/** The pieces this board would use, but that others hold. */
@Composable
internal fun InUseNotes(lumber: BoardLumberState) {
  if (lumber.inUse.isEmpty()) return
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    lumber.inUse.forEach { (piece, board) ->
      Note("${piece.label} is in use for $board.", "board-in-use-${piece.id}")
    }
  }
}

@Composable
private fun Note(text: String, tag: String, action: @Composable () -> Unit = {}) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(
      text,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f).testTag(tag),
    )
    action()
  }
}
