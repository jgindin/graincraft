package com.jaygindin.graincraft.app.ui.rack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.jaygindin.graincraft.app.ui.theme.Spacing
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_add
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun ReviewButton(count: Int, onClick: () -> Unit) {
  TextButton(
    onClick = onClick,
    enabled = count > 0,
    modifier = Modifier.padding(end = Spacing.sm).testTag("rack-review"),
  ) {
    Text("Review ($count)")
  }
}

@Composable
internal fun RackActions(onCheck: () -> Unit, onAdd: () -> Unit) {
  Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    OutlinedButton(onClick = onCheck, modifier = Modifier.testTag("rack-check")) {
      Text("Check a piece")
    }
    Button(onClick = onAdd, modifier = Modifier.testTag("rack-add")) {
      Icon(painterResource(Res.drawable.ic_add), contentDescription = null)
      Text("Add", modifier = Modifier.padding(start = Spacing.sm))
    }
  }
}

/** Without an outline, which leaves no room for the title on a phone. */
@Composable
internal fun CheckButton(onClick: () -> Unit) {
  TextButton(onClick = onClick, modifier = Modifier.testTag("rack-check")) { Text("Check a piece") }
}

@Composable
internal fun AddFloating(onClick: () -> Unit) {
  FloatingActionButton(onClick = onClick, modifier = Modifier.testTag("rack-add")) {
    Icon(painterResource(Res.drawable.ic_add), contentDescription = "Add")
  }
}
