package com.jaygindin.graincraft.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.jaygindin.graincraft.app.ui.LocalUnitFormatter
import com.jaygindin.graincraft.app.ui.components.LengthField
import com.jaygindin.graincraft.app.ui.theme.Spacing
import com.jaygindin.graincraft.core.compile.message
import com.jaygindin.graincraft.core.design.GrainMode
import com.jaygindin.graincraft.core.design.PatternSpec
import com.jaygindin.graincraft.core.fabrication.CompileError
import com.jaygindin.graincraft.core.wood.Woods

/**
 * A tumbling cubes board's three woods, each with its swatch (the cubes' tops, then their left and
 * right faces), Suggest woods and the cube edge. An edge the compiler refuses shows why under the
 * field.
 */
@Composable
internal fun CubesParams(
  pattern: PatternSpec.TumblingCubes,
  grainMode: GrainMode,
  woods: Woods,
  errors: List<CompileError>,
  suggest: @Composable () -> Unit,
  update: PartUpdate<PatternSpec.TumblingCubes>,
) {
  val formatter = LocalUnitFormatter.current
  Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    SpeciesDropdown("Top", woods, pattern.top, grainMode, "cubes-top") { id ->
      update { it.copy(top = id) }
    }
    SpeciesDropdown("Left face", woods, pattern.left, grainMode, "cubes-left") { id ->
      update { it.copy(left = id) }
    }
    SpeciesDropdown("Right face", woods, pattern.right, grainMode, "cubes-right") { id ->
      update { it.copy(right = id) }
    }
    suggest()
    LengthField(
      label = "Cube edge",
      value = pattern.targetEdge,
      onValueChange = { l -> update.update("cubes-edge") { it.copy(targetEdge = l) } },
      testTag = "cubes-edge",
      supportingText =
        errors
          .firstOrNull { it is CompileError.OutOfRange && it.field == "targetEdge" }
          ?.message(formatter) ?: "Cubes are adjusted slightly to fit the board",
      allowZero = false,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}
