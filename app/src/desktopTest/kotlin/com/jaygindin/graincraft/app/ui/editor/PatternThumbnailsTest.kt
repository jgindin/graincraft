package com.jaygindin.graincraft.app.ui.editor

import com.jaygindin.graincraft.app.ui.preview.PreviewExamples
import com.jaygindin.graincraft.app.ui.preview.PreviewExamples.inch
import com.jaygindin.graincraft.core.design.PatternKind
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.shop.ShopProfile
import com.jaygindin.graincraft.core.wood.Woods
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** A checkerboard of 3-1/2" cells: the checkerboard builds, but stripes and brick cut too deep. */
internal val UNEVEN_DESIGN =
  PreviewExamples.a.copy(
    pattern = PatternSpec.Checkerboard("black-walnut", "hard-maple", inch(3, 1, 2)),
  )

/** The first error of a kind that cannot be built from [UNEVEN_DESIGN], as shown on its card. */
internal fun deepCutMessage(depth: String) =
  """Step "crosscutting panel 1A into slices" is $depth deep, but your saw cuts only 3"; """ +
    "change the design or raise the cut depth in Shop."

class PatternThumbnailsTest {
  @Test
  fun kindsThatFailShowTheirMessageAndTheRestShowBoards() {
    val result = runBlocking {
      PatternThumbnails(Dispatchers.Default)
        .thumbnails(UNEVEN_DESIGN, Woods(emptyList()), ShopProfile(), inchFormatter)
    }
    assertEquals(
      PatternThumbnail.Unavailable(deepCutMessage("3-5/8\"")),
      result[PatternKind.STRIPES],
    )
    assertEquals(PatternThumbnail.Unavailable(deepCutMessage("3-3/8\"")), result[PatternKind.BRICK])
    assertTrue(result[PatternKind.CHECKERBOARD] is PatternThumbnail.Board)
  }
}
