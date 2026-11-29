package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.jaygindin.graincraft.app.ui.preview.ColorSwatch
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.design.roleWoods
import com.jaygindin.graincraft.core.palette.SUGGESTIONS_PER_PAGE
import com.jaygindin.graincraft.core.palette.Suggestion
import com.jaygindin.graincraft.core.patterns.WoodRole
import com.jaygindin.graincraft.core.wood.Woods

private val DIALOG_WIDTH = 720.dp
private val CARD_WIDTH = 312.dp
private val PREVIEW_HEIGHT = 96.dp
private val SWATCH = 16.dp

/**
 * The "Suggest woods" button and, while it is open, its dialog. Suggestions read the compiled
 * board's roles, so the button is disabled, and the dialog closes, while there is no
 * [suggestionBoard]: when the design does not compile, and right after an edit until it has.
 */
@Composable
internal fun SuggestWoods(state: EditorState, viewModel: EditorViewModel) {
  var open by remember { mutableStateOf(false) }
  val compiled = state.suggestionBoard
  LaunchedEffect(compiled == null) { if (compiled == null) open = false }
  OutlinedButton(
    onClick = { open = true },
    enabled = compiled != null,
    modifier = Modifier.fillMaxWidth().testTag("suggest-woods"),
  ) {
    Text("Suggest woods")
  }
  if (open && compiled != null) {
    SuggestWoodsDialog(
      roles = compiled.build.roles,
      current = state.design.pattern.roleWoods(),
      woods = state.woods,
      suggest = viewModel.woodSuggester::suggest,
      preview = viewModel.woodSuggester::preview,
      onApply = {
        open = false
        viewModel.applyWoods(it)
      },
      onDismiss = { open = false },
    )
  }
}

/**
 * What the dialog is showing: which roles are pinned, whether Caution woods count, the suggestions
 * loaded so far (one more page for each press of More) and the one chosen.
 */
internal class SuggestWoodsState(
  val current: List<String>,
  private val suggest: suspend (Map<Int, String>, Boolean, Int) -> List<Suggestion>,
) {
  var pins by mutableStateOf<Map<Int, String>>(emptyMap())
    private set

  var includeCaution by mutableStateOf(false)
    private set

  var page by mutableIntStateOf(0)
    private set

  var shown by mutableStateOf<List<Suggestion>>(emptyList())
    private set

  var loaded by mutableStateOf(false)
    private set

  var hasMore by mutableStateOf(false)
    private set

  var selected by mutableIntStateOf(0)

  /** What the loaded suggestions were asked for, so a change of it loads again. */
  val key: Any
    get() = Triple(pins, includeCaution, page)

  fun togglePin(role: Int) {
    val wood = current.getOrNull(role) ?: return
    pins = if (role in pins) pins - role else pins + (role to wood)
    restart()
  }

  fun setCaution(on: Boolean) {
    includeCaution = on
    restart()
  }

  fun more() {
    page++
  }

  private fun restart() {
    page = 0
    shown = emptyList()
    selected = 0
    loaded = false
    hasMore = false
  }

  suspend fun load() {
    val found = suggest(pins, includeCaution, page)
    shown = if (page == 0) found else shown + found
    hasMore = found.size == SUGGESTIONS_PER_PAGE
    loaded = true
  }

  val chosen: Suggestion?
    get() = shown.getOrNull(selected)
}

/**
 * Pick woods for the pattern's roles: pin the ones to keep, optionally allow Caution woods, and
 * choose one of the suggested combinations, each previewed on this board. [suggest] and [preview]
 * run off the main thread.
 */
@Composable
internal fun SuggestWoodsDialog(
  roles: List<WoodRole>,
  current: List<String>,
  woods: Woods,
  suggest: suspend (Map<Int, String>, Boolean, Int) -> List<Suggestion>,
  preview: suspend (List<String>) -> PatternThumbnail,
  onApply: (List<String>) -> Unit,
  onDismiss: () -> Unit,
) {
  val model = remember { SuggestWoodsState(current, suggest) }
  LaunchedEffect(model.key) { model.load() }
  AlertDialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
    modifier = Modifier.width(DIALOG_WIDTH).testTag("suggest-dialog"),
    title = { Text("Suggest woods") },
    text = {
      Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
      ) {
        RoleRows(roles, model, woods)
        CautionSwitch(model)
        Suggestions(model, woods, preview)
      }
    },
    confirmButton = {
      Button(
        onClick = { model.chosen?.let { onApply(it.woods) } },
        enabled = model.chosen != null,
        modifier = Modifier.testTag("suggest-apply"),
      ) {
        Text("Apply")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.testTag("suggest-cancel")) {
        Text("Cancel")
      }
    },
  )
}

@Composable
private fun RoleRows(roles: List<WoodRole>, model: SuggestWoodsState, woods: Woods) {
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    roles.forEachIndexed { i, role ->
      val id = model.current.getOrNull(i)
      val wood = id?.let(woods::byId)
      Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          role.label,
          Modifier.width(ROLE_LABEL_WIDTH),
          style = MaterialTheme.typography.labelLarge,
        )
        ColorSwatch(wood?.raw?.base, size = SWATCH)
        Text(
          wood?.name ?: id.orEmpty(),
          Modifier.weight(1f).testTag("suggest-current-$i"),
          style = MaterialTheme.typography.bodyMedium,
        )
        FilterChip(
          selected = i in model.pins,
          onClick = { model.togglePin(i) },
          label = { Text("Pin") },
          modifier = Modifier.testTag("suggest-pin-$i"),
        )
      }
    }
  }
}

private val ROLE_LABEL_WIDTH = 96.dp

@Composable
private fun CautionSwitch(model: SuggestWoodsState) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Switch(
      checked = model.includeCaution,
      onCheckedChange = model::setCaution,
      modifier = Modifier.testTag("suggest-caution"),
    )
    Text("Include Caution woods", style = MaterialTheme.typography.bodyMedium)
  }
}

@OptIn(ExperimentalLayoutApi::class) // FlowRow is still experimental in Compose foundation
@Composable
private fun Suggestions(
  model: SuggestWoodsState,
  woods: Woods,
  preview: suspend (List<String>) -> PatternThumbnail,
) {
  when {
    !model.loaded && model.shown.isEmpty() ->
      Box(Modifier.fillMaxWidth().height(PREVIEW_HEIGHT), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(Spacing.xl).testTag("suggest-loading"))
      }
    model.shown.isEmpty() ->
      Text(
        "No wood fits the woods you pinned — unpin one",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.testTag("suggest-empty"),
      )
    else -> {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
      ) {
        model.shown.forEachIndexed { i, s ->
          SuggestionCard(i, s, i == model.selected, woods, preview) { model.selected = i }
        }
      }
      if (model.hasMore) {
        OutlinedButton(onClick = model::more, modifier = Modifier.testTag("suggest-more")) {
          Text("More")
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class) // SuggestionChip's colour defaults are still marked so
@Composable
private fun SuggestionCard(
  index: Int,
  suggestion: Suggestion,
  isSelected: Boolean,
  woods: Woods,
  preview: suspend (List<String>) -> PatternThumbnail,
  onClick: () -> Unit,
) {
  val board by
    produceState<PatternThumbnail?>(null, suggestion.woods) { value = preview(suggestion.woods) }
  OutlinedCard(
    onClick = onClick,
    border =
      if (isSelected) BorderStroke(Spacing.xs / 2, MaterialTheme.colorScheme.primary)
      else CardDefaults.outlinedCardBorder(),
    modifier =
      Modifier.width(CARD_WIDTH)
        .semantics {
          role = Role.RadioButton
          selected = isSelected
        }
        .testTag("suggest-card-$index"),
  ) {
    Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
      PreviewSlot(index, board, woods)
      suggestion.woods.forEach { id ->
        Row(
          horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ColorSwatch(woods.byId(id)?.raw?.base, size = SWATCH)
          Text(woods.byId(id)?.name ?: id, style = MaterialTheme.typography.bodyMedium)
        }
      }
      Text(
        suggestion.reason,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("suggest-reason-$index"),
      )
      suggestion.agingNote?.let {
        Text(
          it,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("suggest-aging-$index"),
        )
      }
      if (suggestion.lowContrast) {
        SuggestionChip(
          onClick = {},
          label = { Text("Low contrast") },
          colors =
            SuggestionChipDefaults.suggestionChipColors(
              containerColor = MaterialTheme.colorScheme.errorContainer,
              labelColor = MaterialTheme.colorScheme.onErrorContainer,
            ),
          modifier = Modifier.testTag("suggest-low-contrast-$index"),
        )
      }
    }
  }
}

/** The suggestion's board, a spinner until it is compiled, or why it cannot be built. */
@Composable
private fun PreviewSlot(index: Int, board: PatternThumbnail?, woods: Woods) {
  Box(
    Modifier.fillMaxWidth().height(PREVIEW_HEIGHT),
    contentAlignment = Alignment.Center,
  ) {
    when (board) {
      null -> CircularProgressIndicator(Modifier.size(Spacing.xl).testTag("suggest-spinner-$index"))
      is PatternThumbnail.Board ->
        BoardCanvas(board.layout, woods, Modifier.testTag("suggest-preview-$index"))
      is PatternThumbnail.Unavailable ->
        Text(
          board.message,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.testTag("suggest-preview-error-$index"),
        )
    }
  }
}
