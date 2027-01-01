package com.gindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.gindin.graincraft.app.ui.lumber.BoardLumber
import com.gindin.graincraft.app.ui.lumber.BoardLumberState
import com.gindin.graincraft.app.ui.lumber.CheckingLumber
import com.gindin.graincraft.app.ui.lumber.CheckingRow
import com.gindin.graincraft.app.ui.lumber.LumberOfBoard
import com.gindin.graincraft.app.ui.lumber.OpenPieces
import com.gindin.graincraft.app.ui.lumber.beside
import com.gindin.graincraft.app.ui.theme.Spacing
import com.gindin.graincraft.core.audit.Severity
import com.gindin.graincraft.core.compile.CompileResult
import com.gindin.graincraft.core.compile.CompiledDesign
import com.gindin.graincraft.core.fabrication.CompileError
import com.gindin.graincraft.core.wood.Woods

@Composable
internal fun ResultTabs(
  tabs: List<EditorTab>,
  selected: EditorTab,
  issues: IssueSummary,
  onSelect: (EditorTab) -> Unit,
) {
  PrimaryTabRow(
    selectedTabIndex = tabs.indexOf(selected).coerceAtLeast(0),
    containerColor = MaterialTheme.colorScheme.background,
  ) {
    tabs.forEach { tab ->
      Tab(
        selected = tab == selected,
        onClick = { onSelect(tab) },
        text = { TabLabel(tab, issues) },
        modifier = Modifier.testTag(tab.tag),
      )
    }
  }
}

/**
 * The Issues label carries a count badge, so an issue is seen while another tab is open. A badge
 * for a warning or an error uses the error colours; one for notes alone is quiet, so a note does
 * not look like a danger.
 */
@Composable
private fun TabLabel(tab: EditorTab, issues: IssueSummary) {
  if (tab == EditorTab.ISSUES && issues.count > 0) {
    val colors = MaterialTheme.colorScheme
    val (container, content) =
      if (issues.urgent) colors.error to colors.onError
      else colors.secondaryContainer to colors.onSecondaryContainer
    BadgedBox(
      badge = {
        Badge(
          Modifier.testTag("tab-issues-badge").semantics {
            stateDescription = if (issues.urgent) "warning" else "note"
          },
          containerColor = container,
          contentColor = content,
        ) {
          Text(issues.count.toString())
        }
      },
    ) {
      // The badge hangs off the label's end corner; the padding keeps it off the last letter.
      Text(tab.label, Modifier.padding(end = Spacing.md))
    }
  } else {
    Text(tab.label)
  }
}

/** What the Issues tab flags: how many cards it lists, and whether any is more than a note. */
internal data class IssueSummary(val count: Int, val urgent: Boolean)

/**
 * The compile to read results from: null while errors stand, and before the first compile has
 * arrived. A pending compile leaves the previous result shown.
 */
internal fun shownCompile(
  compile: CompileResult?,
  compiled: CompiledDesign?,
  errors: List<CompileError>,
): CompiledDesign? = compiled.takeIf { errors.isEmpty() && compile != null }

/**
 * The cards the Issues tab lists, exactly those: the errors while any stand, else the current
 * compile's issues of every severity and the notes on how the pattern was fitted, which are things
 * to review too. An error, warning or avoid issue makes the summary urgent.
 */
internal fun issueSummary(
  compile: CompileResult?,
  compiled: CompiledDesign?,
  errors: List<CompileError>,
): IssueSummary {
  val current = shownCompile(compile, compiled, errors)
  val issues = current?.issues.orEmpty()
  val notes = current?.build?.notes.orEmpty()
  return IssueSummary(
    count = errors.size + issues.size + notes.size,
    urgent = errors.isNotEmpty() || issues.any { it.severity != Severity.INFO },
  )
}

/**
 * The Build, Lumber or Issues tab. Issues always shows, listing the compile errors when there are
 * any; Build and Lumber wait for a design that compiles, rather than show a stale plan.
 *
 * @param lumber how the board comes from the owner's lumber. The guide names its pieces only when
 *   it is the finished plan of the very compile shown; the Lumber tab checks the same.
 * @param openPieces the pieces whose cuts that tab shows.
 * @param board what that tab can do with the board, or null where it is only to look at.
 */
@Composable
internal fun ResultContent(
  tab: EditorTab,
  compile: CompileResult?,
  woods: Woods,
  compiled: CompiledDesign?,
  errors: List<CompileError>,
  lumber: LumberOfBoard?,
  openPieces: OpenPieces,
  board: BoardLumber?,
  modifier: Modifier,
) {
  val current = shownCompile(compile, compiled, errors)
  Box(modifier.fillMaxWidth()) {
    when {
      tab == EditorTab.ISSUES -> IssuesTab(current, errors, Modifier.fillMaxSize())
      current == null && errors.isNotEmpty() ->
        Waiting("Fix the errors in the design to see its ${tab.label.lowercase()}.")
      current == null -> Waiting("Working it out…")
      tab == EditorTab.BUILD -> GuideWithLumber(current, lumber.beside(current))
      else -> LumberTab(current, woods, lumber, openPieces, board, Modifier.fillMaxSize())
    }
  }
}

/** The guide names no pieces while the board is being planned, and says that it is. */
@Composable
private fun GuideWithLumber(compiled: CompiledDesign, lumber: LumberOfBoard?) {
  Column(Modifier.fillMaxSize()) {
    if (lumber is CheckingLumber) {
      CheckingRow(
        lumber.trying,
        Modifier.padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg),
      )
    }
    BuildTab((lumber as? BoardLumberState)?.guide ?: compiled, Modifier.weight(1f))
  }
}

@Composable
private fun Waiting(text: String) {
  Box(Modifier.fillMaxSize().padding(Spacing.xl), contentAlignment = Alignment.Center) {
    Text(
      text,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}
