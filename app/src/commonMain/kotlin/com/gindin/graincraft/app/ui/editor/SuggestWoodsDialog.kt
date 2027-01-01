package com.gindin.graincraft.app.ui.editor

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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.gindin.graincraft.app.ui.components.ScrollingColumn
import com.gindin.graincraft.app.ui.preview.ColorSwatch
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.design.roleWoods
import com.gindin.graincraft.core.palette.SUGGESTIONS_PER_PAGE
import com.gindin.graincraft.core.palette.Suggestion
import com.gindin.graincraft.core.patterns.WoodRole
import com.gindin.graincraft.core.shop.ShopProfile
import com.gindin.graincraft.core.stock.StockPiece
import com.gindin.graincraft.core.wood.Woods

private val DIALOG_WIDTH = 720.dp
private val CARD_WIDTH = 312.dp
private val PREVIEW_HEIGHT = 96.dp
private val SWATCH = 16.dp

/**
 * What the suggestions are for. The cards' previews are made again when any of it changes.
 *
 * @property pieces the owner's lumber; empty while the rack is loading or locked.
 */
internal data class SuggestInputs(
  val board: CompiledDesign,
  val profile: ShopProfile,
  val pieces: List<StockPiece>,
) {
  /** The woods there is a piece of, of any size. */
  val owned: Set<String> = pieces.map { it.woodId }.toSet()
}

/**
 * The "Suggest woods" button and, while it is open, its dialog. Suggestions read the compiled
 * board's roles, so the button is disabled, and the dialog closes, while there is no
 * [suggestionBoard]: when the design does not compile, and right after an edit until it has.
 */
@Composable
internal fun SuggestWoods(
  state: EditorState,
  viewModel: EditorViewModel,
  pieces: List<StockPiece>,
) {
  var open by remember { mutableStateOf(false) }
  val compiled = state.suggestionBoard
  val profile by viewModel.shopProfile.collectAsState()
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
      inputs = SuggestInputs(compiled, profile, pieces),
      current = state.design.pattern.roleWoods(),
      woods = state.woods,
      suggest = viewModel.woodSuggester::suggest,
      preview = { viewModel.woodSuggester.preview(it, pieces) },
      onApply = {
        open = false
        viewModel.applyWoods(it)
      },
      onDismiss = { open = false },
    )
  }
}

/**
 * What the dialog is showing: which roles are pinned, whether Caution woods count, whether only
 * woods the owner has do, the suggestions loaded so far (one more page for each press of More) and
 * the one chosen.
 *
 * @param owned the woods the owner has now; see [updateOwned].
 */
internal class SuggestWoodsState(
  val current: List<String>,
  owned: Set<String>,
  private val suggest: suspend (Map<Int, String>, Boolean, Int, Set<String>?) -> List<Suggestion>,
) {
  var pins by mutableStateOf<Map<Int, String>>(emptyMap())
    private set

  var includeCaution by mutableStateOf(false)
    private set

  var ownedOnly by mutableStateOf(false)
    private set

  private var owned by mutableStateOf(owned)

  // With no lumber the switch is hidden, and a limit nobody can see or lift would be a puzzle.
  private val only: Set<String>?
    get() = owned.takeIf { ownedOnly && it.isNotEmpty() }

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
    get() = listOf(pins, includeCaution, page, only)

  fun togglePin(role: Int) {
    val wood = current.getOrNull(role) ?: return
    pins = if (role in pins) pins - role else pins + (role to wood)
    restart()
  }

  fun setCaution(on: Boolean) {
    includeCaution = on
    restart()
  }

  fun limitToOwned(on: Boolean) {
    ownedOnly = on
    restart()
  }

  /** The rack changed: suggestions made for other woods go, but only when they were limited. */
  fun updateOwned(now: Set<String>) {
    val before = only
    owned = now
    if (only != before) restart()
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
    val asked = key
    val found = suggest(pins, includeCaution, page, only)
    // The question changed while this one was being answered, and the next load answers it.
    if (key != asked) return
    shown = if (page == 0) found else shown + found
    hasMore = found.size == SUGGESTIONS_PER_PAGE
    loaded = true
  }

  /** Why there is nothing to choose, naming only the choices that could change that. */
  val emptyMessage: String
    get() =
      when {
        only == null -> "No wood fits the woods you pinned — unpin one"
        pins.isEmpty() -> "Your woods don't make a board here. Turn off Only woods I have."
        else -> "Your woods don't make a board here. Turn off Only woods I have, or unpin a wood."
      }

  val chosen: Suggestion?
    get() = shown.getOrNull(selected)
}

/**
 * Pick woods for the pattern's roles: pin the ones to keep, optionally allow Caution woods or keep
 * to the woods in the rack, and choose one of the suggested combinations, each previewed on this
 * board. [suggest] and [preview] run off the main thread.
 */
@Composable
internal fun SuggestWoodsDialog(
  inputs: SuggestInputs,
  current: List<String>,
  woods: Woods,
  suggest: suspend (Map<Int, String>, Boolean, Int, Set<String>?) -> List<Suggestion>,
  preview: suspend (List<String>) -> SuggestionPreview,
  onApply: (List<String>) -> Unit,
  onDismiss: () -> Unit,
) {
  val model = remember { SuggestWoodsState(current, inputs.owned, suggest) }
  LaunchedEffect(inputs.owned) { model.updateOwned(inputs.owned) }
  LaunchedEffect(model.key) { model.load() }
  AlertDialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
    modifier = Modifier.width(DIALOG_WIDTH).testTag("suggest-dialog"),
    title = { Text("Suggest woods") },
    text = {
      ScrollingColumn("suggest-scrollbar", verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        RoleRows(inputs.board.build.roles, model, woods)
        LimitSwitch(
          "Include Caution woods",
          model.includeCaution,
          model::setCaution,
          Modifier.testTag("suggest-caution"),
        )
        if (inputs.pieces.isNotEmpty()) {
          LimitSwitch(
            "Only woods I have",
            model.ownedOnly,
            model::limitToOwned,
            Modifier.testTag("suggest-owned"),
          )
        }
        Suggestions(model, inputs, woods, preview)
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
private fun LimitSwitch(
  label: String,
  checked: Boolean,
  onChange: (Boolean) -> Unit,
  modifier: Modifier,
) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Switch(checked = checked, onCheckedChange = onChange, modifier = modifier)
    Text(label, style = MaterialTheme.typography.bodyMedium)
  }
}

@OptIn(ExperimentalLayoutApi::class) // FlowRow is still experimental in Compose foundation
@Composable
private fun Suggestions(
  model: SuggestWoodsState,
  inputs: SuggestInputs,
  woods: Woods,
  preview: suspend (List<String>) -> SuggestionPreview,
) {
  when {
    !model.loaded && model.shown.isEmpty() ->
      Box(Modifier.fillMaxWidth().height(PREVIEW_HEIGHT), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(Spacing.xl).testTag("suggest-loading"))
      }
    model.shown.isEmpty() ->
      Text(
        model.emptyMessage,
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
          SuggestionCard(i, s, i == model.selected, inputs, woods, preview) { model.selected = i }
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
  inputs: SuggestInputs,
  woods: Woods,
  preview: suspend (List<String>) -> SuggestionPreview,
  onClick: () -> Unit,
) {
  // What was made from other woods or other lumber goes at once, so no mark is ever out of date.
  var made by remember(suggestion.woods, inputs) { mutableStateOf<SuggestionPreview?>(null) }
  LaunchedEffect(suggestion.woods, inputs) { made = preview(suggestion.woods) }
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
      PreviewSlot(index, made?.board, woods)
      WoodNames(suggestion.woods, woods)
      if (made?.haveLumber == true) {
        Text(
          "You have the lumber",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag("suggest-have-lumber-$index"),
        )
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

@Composable
private fun WoodNames(ids: List<String>, woods: Woods) {
  ids.forEach { id ->
    Row(
      horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ColorSwatch(woods.byId(id)?.raw?.base, size = SWATCH)
      Text(woods.byId(id)?.name ?: id, style = MaterialTheme.typography.bodyMedium)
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
