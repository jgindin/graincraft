package com.gindin.graincraft.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextReplacement
import com.gindin.graincraft.app.data.StoredDesign
import com.gindin.graincraft.app.ui.editor.allText
import com.gindin.graincraft.app.ui.editor.awaitTag
import com.gindin.graincraft.app.viewer.tap
import kotlin.test.Test
import kotlin.test.assertFalse

/** Returning to a design that a sync changed or deleted while another page showed. */
@OptIn(ExperimentalTestApi::class)
class DesignChangedAwayTest {
  @Test
  fun aDesignDeletedMeanwhileShowsTheList() = inApp { platform ->
    tap("rail-woods")
    platform.store.changeOutside { designs.remove("a") }
    tap("rail-designs")
    awaitTag("screen-designs")
    awaitTag("design-card-oak")
    onNodeWithTag("design-card-a").assertDoesNotExist()
    assertFalse("Couldn't" in allText())
    // It is not a place to go back to either.
    mouse(BACK)
    awaitTag("screen-woods")
    mouse(BACK)
    awaitTag("screen-designs")
    onNodeWithTag("screen-editor").assertDoesNotExist()
  }

  @Test
  fun aDesignThatCanNoLongerBeReadShowsTheList() = inApp { platform ->
    tap("rail-woods")
    platform.store.changeOutside {
      designs.remove("a")
      unreadable += StoredDesign.Unreadable("a.graincraft.json", "damaged")
    }
    tap("rail-designs")
    awaitTag("screen-designs")
    awaitTag("design-card-oak")
    assertFalse("Couldn't" in allText())
  }

  @Test
  fun aDesignChangedMeanwhileShowsAsItIsNow() = inApp { platform ->
    onNodeWithTag("dim-width").performTextReplacement("14")
    tap("rail-woods")
    platform.store.changeOutside {
      designs["a"] = designs.getValue("a").let { it.copy(name = "Theirs", revision = 9) }
    }
    tap("rail-designs")
    awaitEditorOf("Theirs")
    // Undoing an edit made before the change would take the change back too.
    onNodeWithTag("editor-undo").assertIsNotEnabled()
  }

  /** A sync took the file while there was an edit to write, which became a board of its own. */
  @Test
  fun theCopyASyncMadeOfTheBoardIsTheOneReturnedTo() = inApp { platform ->
    onNodeWithTag("dim-width").performTextReplacement("14")
    platform.store.beforeSave = {
      val designs = platform.store.designs
      designs["a"] = designs.getValue("a").copy(name = "Theirs")
    }
    tap("rail-woods")
    awaitTag("screen-woods")
    tap("rail-designs")
    awaitTag("dim-width")
    onNodeWithTag("dim-width").assertTextContains("14\"")
  }

  @Test
  fun placesWhoseDesignIsGoneAreSkipped() = inApp { platform ->
    tap("rail-woods")
    tap("rail-designs")
    awaitTag("editor-name")
    tap("editor-back")
    open("oak")
    platform.store.changeOutside { designs.remove("a") }
    mouse(BACK)
    awaitTag("screen-designs")
    mouse(BACK)
    awaitTag("screen-woods")
    mouse(FORWARD)
    awaitTag("screen-designs")
    mouse(FORWARD)
    awaitEditorOf("Oak stripes")
  }
}
