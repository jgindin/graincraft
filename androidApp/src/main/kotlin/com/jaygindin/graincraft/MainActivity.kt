package com.jaygindin.graincraft

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.jaygindin.graincraft.app.viewer.ViewerPlaceholder

/** The Android app's only activity; every screen is Compose. */
class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    setContent { ViewerPlaceholder() }
  }
}
