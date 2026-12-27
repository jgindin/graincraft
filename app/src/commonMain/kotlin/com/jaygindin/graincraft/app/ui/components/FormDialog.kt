package com.jaygindin.graincraft.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import com.jaygindin.graincraft.app.ui.theme.Spacing
import graincraft.app.generated.resources.Res
import graincraft.app.generated.resources.ic_close
import org.jetbrains.compose.resources.painterResource

/**
 * A form over the screen: a dialog up to [maxWidth] wide, or on a phone a screen of its own, where
 * many fields and a keyboard leave a dialog no room.
 *
 * @param dismissLabel names the button that leaves the form, which on a phone is a cross.
 * @param confirm the buttons that finish the form.
 */
@Composable
internal fun FormDialog(
  title: String,
  maxWidth: Dp,
  dismissLabel: String,
  dismissTag: String,
  onDismiss: () -> Unit,
  confirm: @Composable () -> Unit,
  fields: @Composable () -> Unit,
) {
  if (isNarrow()) {
    ScreenDialog(title, dismissLabel, dismissTag, onDismiss, confirm, fields)
  } else {
    AlertDialog(
      onDismissRequest = onDismiss,
      title = { Text(title) },
      text = fields,
      confirmButton = confirm,
      dismissButton = {
        TextButton(onClick = onDismiss, modifier = Modifier.testTag(dismissTag)) {
          Text(dismissLabel)
        }
      },
      properties = WideDialogProperties,
      modifier = Modifier.wideDialog(maxWidth),
    )
  }
}

/** Material's full-screen dialog, with room for more than one button along the bottom. */
@OptIn(ExperimentalMaterial3Api::class) // TopAppBar is still experimental in Material 3
@Composable
internal fun ScreenDialog(
  title: String,
  dismissLabel: String,
  dismissTag: String,
  onDismiss: () -> Unit,
  buttons: @Composable () -> Unit,
  content: @Composable () -> Unit,
) {
  Dialog(onDismissRequest = onDismiss, properties = WideDialogProperties) {
    SystemBarIcons()
    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text(title) },
          navigationIcon = {
            IconButton(onClick = onDismiss, modifier = Modifier.testTag(dismissTag)) {
              Icon(painterResource(Res.drawable.ic_close), contentDescription = dismissLabel)
            }
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background,
            ),
        )
      },
      bottomBar = { BottomButtons(buttons) },
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      modifier = Modifier.fillMaxSize().testTag("form-screen"),
    ) { padding ->
      Box(
        Modifier.padding(padding)
          .consumeWindowInsets(padding)
          .padding(horizontal = Spacing.lg)
          .fillMaxSize(),
      ) {
        content()
      }
    }
  }
}

/** Clear of an on-screen keyboard, so the buttons stay in reach while typing. */
@Composable
private fun BottomButtons(buttons: @Composable () -> Unit) {
  val sides = WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
    modifier =
      Modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(sides))
        .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
  ) {
    buttons()
  }
}
