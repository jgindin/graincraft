package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.MAX_INITIALS
import com.jaygindin.graincraft.core.design.Motif
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.fitMotif
import com.jaygindin.graincraft.core.design.initialsAndHeartMotif
import com.jaygindin.graincraft.core.design.initialsLetters
import com.jaygindin.graincraft.core.design.initialsMotif
import com.jaygindin.graincraft.core.wood.Woods

private const val INITIALS_KEY = "picture-initials"
private const val HEART_KEY = "picture-initials-heart"
private val TYPED_THUMBNAIL_WIDTH = 72.dp

/**
 * The Pictures dialog's typed cards, Initials and Initials and a heart, for its `extraCards` slot:
 * side by side, each half the dialog's width and with its fields beside the thumbnail, so that
 * every field shows without scrolling. Typing in a card selects it with the motif typed so far,
 * which is null until the card has every letter it needs, so the card can be selected while Apply
 * still waits.
 */
@Composable
internal fun InitialsCards(
  grid: PatternSpec.PixelGrid,
  finished: Dimensions,
  woods: Woods,
  finish: Finish,
  selectedKey: String?,
  onSelect: (key: String, motif: Motif?) -> Unit,
) {
  val look = CardLook(grid, finished, woods, finish)
  var initials by remember { mutableStateOf("") }
  var first by remember { mutableStateOf("") }
  var second by remember { mutableStateOf("") }
  // Motifs are compared by identity, so each is rebuilt only when its letters change.
  val typed = remember(initials) { initialsMotif(initials) }
  val heart = remember(first, second) { initialsAndHeartMotif(first, second) }
  Row(
    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
  ) {
    val card = Modifier.weight(1f).fillMaxHeight()
    TypedCard(
      TypedCardSpec(INITIALS_KEY, "Initials", typed, ONE_LETTER),
      selectedKey,
      look,
      onSelect,
      card,
    ) { select ->
      LetterField(initials, "Letters", "picture-initials-text", Modifier.fillMaxWidth()) {
        initials = initialsLetters(it, MAX_INITIALS)
        select(initialsMotif(initials))
      }
    }
    TypedCard(
      TypedCardSpec(HEART_KEY, "Initials and a heart", heart, A_HEART),
      selectedKey,
      look,
      onSelect,
      card,
    ) { select ->
      Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        LetterField(first, "First", "picture-heart-first", Modifier.weight(1f)) {
          first = newestLetter(first, it)
          select(initialsAndHeartMotif(first, second))
        }
        LetterField(second, "Second", "picture-heart-second", Modifier.weight(1f)) {
          second = newestLetter(second, it)
          select(initialsAndHeartMotif(first, second))
        }
      }
    }
  }
}

/**
 * The one letter a one-letter field keeps after [typed] replaces [old]: the letter just typed,
 * wherever the cursor was, so changing a letter needs no delete first.
 */
internal fun newestLetter(old: String, typed: String): String {
  val letters = initialsLetters(typed, typed.length)
  return if (letters.length > 1) letters.replaceFirst(old, "").takeLast(1) else letters
}

// Blank motifs the size of one letter and of letter, heart, letter: an empty card fits one, so its
// thumbnail has the shape its picture will have and doesn't jump at the first keystroke.
private val ONE_LETTER = blank(checkNotNull(initialsMotif("A")))
private val A_HEART = blank(checkNotNull(initialsAndHeartMotif("A", "A")))

private fun blank(motif: Motif) = Motif(motif.rows.map { ".".repeat(it.length) }, tiled = false)

/** A typed card's [key], [title], current [motif] and the [blank] its empty thumbnail fits. */
private class TypedCardSpec(
  val key: String,
  val title: String,
  val motif: Motif?,
  val blank: Motif,
)

/** What every typed card is drawn with: the grid, the board's size and the woods' colours. */
private class CardLook(
  val grid: PatternSpec.PixelGrid,
  val finished: Dimensions,
  val woods: Woods,
  val finish: Finish,
)

/**
 * A card with [spec]'s motif fitted to the board, or the board empty while it is null, on the left,
 * and its title over [fields] on the right. The fields report each change through `select`, and a
 * field taking focus selects the card.
 */
@Composable
private fun TypedCard(
  spec: TypedCardSpec,
  selectedKey: String?,
  look: CardLook,
  onSelect: (String, Motif?) -> Unit,
  modifier: Modifier,
  fields: @Composable (select: (Motif?) -> Unit) -> Unit,
) {
  // Fitting is pure and quick, so a card refits on every keystroke on the main thread.
  val fitted =
    remember(spec.motif, look.grid, look.finished) {
      fitMotif(spec.motif ?: spec.blank, look.finished, look.grid.palette)
    }
  PictureCardFrame(
    spec.key,
    selectedKey == spec.key,
    { onSelect(spec.key, spec.motif) },
    modifier,
  ) {
    Row(Modifier.padding(Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
      MotifThumbnail(
        fitted,
        look.woods,
        look.finish,
        Modifier.width(TYPED_THUMBNAIL_WIDTH).height(THUMBNAIL_HEIGHT),
      )
      // Clicking into a field selects the card, as clicking anywhere else on it does.
      Column(
        Modifier.onFocusChanged { if (it.hasFocus) onSelect(spec.key, spec.motif) },
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
      ) {
        Text(spec.title, style = MaterialTheme.typography.titleSmall)
        fields { onSelect(spec.key, it) }
      }
    }
  }
}

/** A single-line letters field; [onChange] gets the raw text, to keep only the letters it wants. */
@Composable
private fun LetterField(
  value: String,
  label: String,
  tag: String,
  modifier: Modifier,
  onChange: (String) -> Unit,
) {
  OutlinedTextField(
    value = value,
    onValueChange = onChange,
    singleLine = true,
    label = { Text(label) },
    modifier = modifier.testTag(tag),
  )
}
