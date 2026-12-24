package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.modes
import com.jaygindin.graincraft.core.wood.Woods

private val DIALOG_WIDTH = 720.dp
private val OPTION_WIDTH = 216.dp
private val OPTION_THUMBNAIL_HEIGHT = 108.dp
private const val HELD_BACK_ALPHA = 0.6f

/**
 * Lists the patterns, each with a thumbnail of the design built in it, grouped by the grains that
 * can make them: any grain, face grain only and end grain only. [thumbnails] compiles the cards off
 * the main thread; a card shows a spinner until it returns. A pattern the board's grain can't make
 * is dimmed with the reason, and can still be picked: the editor then asks to switch the board to
 * the grain it needs.
 *
 * @param designKey changes when the design does, so the cards are compiled again.
 */
@Composable
internal fun PatternPickerDialog(
  current: PatternKind,
  grainMode: GrainMode,
  woods: Woods,
  designKey: Any,
  thumbnails: suspend () -> Map<PatternKind, PatternThumbnail>,
  onChoose: (PatternKind) -> Unit,
  onDismiss: () -> Unit,
) {
  var selected by remember { mutableStateOf(current) }
  val ready by
    produceState<Map<PatternKind, PatternThumbnail>?>(null, designKey) { value = thumbnails() }
  AlertDialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
    modifier = Modifier.width(DIALOG_WIDTH).testTag("pattern-dialog"),
    title = { Text("Choose a pattern") },
    text = {
      Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
      ) {
        PICKER_GROUPS.forEach { group ->
          PatternGroup(group, selected, grainMode, woods, ready) { selected = it }
        }
      }
    },
    confirmButton = {
      Button(onClick = { onChoose(selected) }, modifier = Modifier.testTag("pattern-choose")) {
        Text("Choose")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.testTag("pattern-cancel")) {
        Text("Cancel")
      }
    },
  )
}

/**
 * A heading in the picker and the grains its patterns allow. Every kind belongs to exactly one
 * group (a test checks it), so none is left out of the picker.
 */
internal class PickerGroup(val heading: String, val tag: String, val modes: Set<GrainMode>) {
  fun holds(kind: PatternKind): Boolean = kind.modes == modes
}

internal val PICKER_GROUPS =
  listOf(
    PickerGroup("Any grain", "any", GrainMode.entries.toSet()),
    PickerGroup("Face grain only", "face", setOf(GrainMode.FACE_GRAIN)),
    PickerGroup("End grain only", "end", setOf(GrainMode.END_GRAIN)),
  )

@OptIn(ExperimentalLayoutApi::class) // FlowRow is still experimental in Compose foundation
@Composable
private fun PatternGroup(
  group: PickerGroup,
  selected: PatternKind,
  grainMode: GrainMode,
  woods: Woods,
  thumbnails: Map<PatternKind, PatternThumbnail>?,
  onSelect: (PatternKind) -> Unit,
) {
  val kinds = PatternKind.entries.filter(group::holds)
  if (kinds.isEmpty()) return
  Column(
    Modifier.testTag("pattern-group-${group.tag}"),
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
  ) {
    Text(group.heading, style = MaterialTheme.typography.titleSmall)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(Spacing.md),
      verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
      kinds.forEach { kind ->
        PatternOption(
          kind = kind,
          isSelected = kind == selected,
          heldBack = if (grainMode in kind.modes) null else kind.heldBackReason(grainMode),
          thumbnail = thumbnails?.get(kind),
          woods = woods,
          onClick = { onSelect(kind) },
        )
      }
    }
  }
}

@Composable
private fun PatternOption(
  kind: PatternKind,
  isSelected: Boolean,
  heldBack: String?,
  thumbnail: PatternThumbnail?,
  woods: Woods,
  onClick: () -> Unit,
) {
  OutlinedCard(
    onClick = onClick,
    border =
      if (isSelected) BorderStroke(Spacing.xs / 2, MaterialTheme.colorScheme.primary)
      else CardDefaults.outlinedCardBorder(),
    modifier =
      Modifier.width(OPTION_WIDTH)
        .semantics {
          role = Role.RadioButton
          this.selected = isSelected
        }
        .testTag("pattern-option-${kind.tagName}"),
  ) {
    Column(
      Modifier.padding(Spacing.md).alpha(if (heldBack != null) HELD_BACK_ALPHA else 1f),
      verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
      ThumbnailSlot(
        kind,
        thumbnail,
        woods,
        Modifier.fillMaxWidth().height(OPTION_THUMBNAIL_HEIGHT),
      )
      Text(kind.title, style = MaterialTheme.typography.titleSmall)
      Text(
        kind.description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (heldBack != null) {
        Text(
          heldBack,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}
