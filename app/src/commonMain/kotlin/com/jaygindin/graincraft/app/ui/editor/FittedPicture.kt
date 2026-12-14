package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.jaygindin.graincraft.core.design.Dimensions
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.design.PixelPicture
import com.jaygindin.graincraft.core.design.fitMotif
import com.jaygindin.graincraft.core.design.motifFits

/**
 * [picture] fitted to a board of [finished] size in [palette]: its [grid] and its [finer] motif's,
 * each null where that motif doesn't fit (see [motifFits]), so the card can say so.
 */
internal class FittedPicture(
  val picture: PixelPicture,
  val grid: PatternSpec.PixelGrid?,
  val finer: PatternSpec.PixelGrid?,
)

internal fun fitPicture(
  picture: PixelPicture,
  finished: Dimensions,
  palette: List<String>,
): FittedPicture {
  val finer = picture.finer?.takeIf { motifFits(it, finished) }
  return FittedPicture(
    picture,
    picture.motif.takeIf { motifFits(it, finished) }?.let { fitMotif(it, finished, palette) },
    finer?.let { fitMotif(it, finished, palette) },
  )
}

private const val TOO_FINE = "Too fine for this board: its cells would be under 1/4\""

/** Why a card, or its finer motif, can't be chosen: quarter-inch cells are the smallest cut. */
@Composable
internal fun TooFineLine(tag: String) {
  Text(
    TOO_FINE,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.testTag(tag),
  )
}

/**
 * The Finer switch of the card tagged [key], with a warning of the [pieces] to glue up while it is
 * [checked]. Null [pieces] means the finer motif doesn't fit, so the switch is disabled and the
 * card says why.
 */
@Composable
internal fun FinerControls(
  key: String,
  pieces: Int?,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text("Finer", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      enabled = pieces != null,
      modifier = Modifier.testTag("$key-finer"),
    )
  }
  when {
    pieces == null -> TooFineLine("$key-finer-reason")
    checked ->
      Text(
        piecesToGlueUp(pieces),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.testTag("$key-warning"),
      )
  }
}

// Counts from a thousand are rounded to the nearest hundred, smaller ones to the nearest ten.
private const val THOUSAND = 1000
private const val HUNDRED = 100
private const val TEN = 10
private const val GROUP = 3

/** "About 1,800 pieces to glue up" for [count] pieces, rounded as a warning needs no more. */
internal fun piecesToGlueUp(count: Int): String {
  val step = if (count >= THOUSAND) HUNDRED else TEN
  val rounded = (count + step / 2) / step * step
  val grouped = rounded.toString().reversed().chunked(GROUP).joinToString(",").reversed()
  return "About $grouped pieces to glue up"
}
