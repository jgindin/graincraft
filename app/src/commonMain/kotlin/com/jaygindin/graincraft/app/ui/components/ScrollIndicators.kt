package com.jaygindin.graincraft.app.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.jaygindin.graincraft.app.ui.theme.Spacing

/** A scrollbar for [state] along the side of a column that scrolls up and down. */
@Composable
internal expect fun VerticalScrollIndicator(state: ScrollState, modifier: Modifier = Modifier)

/** A scrollbar for [state] along the side of a lazy list. */
@Composable
internal expect fun VerticalScrollIndicator(state: LazyListState, modifier: Modifier = Modifier)

/** A scrollbar for [state] along the side of a lazy grid. */
@Composable
internal expect fun VerticalScrollIndicator(state: LazyGridState, modifier: Modifier = Modifier)

/**
 * A column that scrolls when it is taller than its room, with a scrollbar beside it so that it is
 * plain there is more to see. The content leaves room on the right for the bar, or is inset by
 * [contentPadding] inside the scrolling area, so a screen's bar sits at its edge.
 */
@Composable
internal fun ScrollingColumn(
  scrollbarTag: String,
  modifier: Modifier = Modifier,
  verticalArrangement: Arrangement.Vertical = Arrangement.Top,
  contentPadding: PaddingValues = PaddingValues(end = Spacing.md),
  content: @Composable ColumnScope.() -> Unit,
) {
  val scroll = rememberScrollState()
  Box(modifier) {
    Column(
      verticalArrangement = verticalArrangement,
      modifier = Modifier.verticalScroll(scroll).padding(contentPadding),
      content = content,
    )
    // Sized to the column, so the bar never makes a dialog taller than its fields.
    VerticalScrollIndicator(
      scroll,
      Modifier.matchParentSize().wrapContentWidth(Alignment.End).testTag(scrollbarTag),
    )
  }
}
