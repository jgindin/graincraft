package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.preview.drawFlatBoard
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.layout.BoardLayout
import com.jaygindin.graincraft.core.wood.Woods

private val CARD_THUMBNAIL_WIDTH = 96.dp
private val CARD_THUMBNAIL_HEIGHT = 64.dp

/**
 * The patterns the pickers offer, in order. A bookmatch is face grain only, and the pickers do not
 * offer face grain yet, so they leave it out.
 */
internal val offeredPatterns: List<PatternKind> = PatternKind.entries - PatternKind.BOOKMATCH

/** What the picker calls the pattern. */
internal val PatternKind.title: String
  get() =
    when (this) {
      PatternKind.STRIPES -> "Stripes"
      PatternKind.CHECKERBOARD -> "Checkerboard"
      PatternKind.BRICK -> "Brick"
      PatternKind.BASKETWEAVE -> "Basketweave"
      PatternKind.PIXEL_GRID -> "Pixel grid"
      PatternKind.CHAOTIC -> "Chaotic"
      PatternKind.CHEVRON -> "Chevron"
      PatternKind.TUMBLING_CUBES -> "Tumbling cubes"
      PatternKind.BOOKMATCH -> "Bookmatch"
    }

/** One line on what the pattern looks like. */
internal val PatternKind.description: String
  get() =
    when (this) {
      PatternKind.STRIPES -> "Parallel strips along the board"
      PatternKind.CHECKERBOARD -> "Alternating squares"
      PatternKind.BRICK -> "Offset bricks with mortar lines"
      PatternKind.BASKETWEAVE -> "Square cells of strips woven along and across"
      PatternKind.PIXEL_GRID -> "Square cells painted one by one"
      PatternKind.CHAOTIC -> "Random strips, rows turned and shifted"
      PatternKind.CHEVRON -> "Diagonal stripes meeting in V's"
      PatternKind.TUMBLING_CUBES -> "Three woods that read as stacked cubes"
      PatternKind.BOOKMATCH -> "One board opened like a book"
    }

/** The tag suffix of a kind, as in `pattern-option-checkerboard`. */
internal val PatternKind.tagName: String
  get() = name.lowercase()

/**
 * The design pane's pattern: a thumbnail of the board as it is now, its name and a button that
 * opens the picker. [layout] is null until the first compile finishes.
 */
@Composable
internal fun PatternCard(
  kind: PatternKind,
  layout: BoardLayout?,
  woods: Woods,
  onChange: () -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(modifier.testTag("pattern-card")) {
    Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(Modifier.size(CARD_THUMBNAIL_WIDTH, CARD_THUMBNAIL_HEIGHT).clip(THUMBNAIL_SHAPE)) {
          if (layout != null) BoardCanvas(layout, woods, Modifier.testTag("pattern-card-board"))
        }
        Column(Modifier.weight(1f)) {
          Text(
            kind.title,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.testTag("pattern-card-name"),
          )
          Text(
            kind.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      OutlinedButton(
        onClick = onChange,
        modifier = Modifier.fillMaxWidth().testTag("pattern-change"),
      ) {
        Text("Change")
      }
    }
  }
}

private val THUMBNAIL_SHAPE = RoundedCornerShape(4.dp)

/** The board seen from above, scaled to fill the space it is given. */
@Composable
internal fun BoardCanvas(layout: BoardLayout, woods: Woods, modifier: Modifier = Modifier) {
  Canvas(modifier.fillMaxSize()) { drawFlatBoard(layout, woods) }
}

/** A thumbnail slot: the board, a spinner while it compiles, or the reason it cannot be built. */
@Composable
internal fun ThumbnailSlot(
  kind: PatternKind,
  thumbnail: PatternThumbnail?,
  woods: Woods,
  modifier: Modifier = Modifier,
) {
  Box(modifier.clip(THUMBNAIL_SHAPE), contentAlignment = Alignment.Center) {
    when (thumbnail) {
      null -> CircularProgressIndicator(Modifier.size(Spacing.xl))
      is PatternThumbnail.Board ->
        BoardCanvas(thumbnail.layout, woods, Modifier.testTag("pattern-thumbnail-${kind.tagName}"))
      is PatternThumbnail.Unavailable ->
        Text(
          thumbnail.message,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.padding(Spacing.sm).testTag("pattern-error-${kind.tagName}"),
        )
    }
  }
}
