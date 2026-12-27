package com.jaygindin.graincraft

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.jaygindin.graincraft.app.platform.AndroidPacketPrinter
import com.jaygindin.graincraft.app.viewer.ViewerApp
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.init

/** The Android app's only activity; every screen is Compose. */
class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    FileKit.init(this)
    val app = application as GrainCraftApplication
    app.grants.askOver(this)
    val graph = app.graph
    val printer = AndroidPacketPrinter(this)
    setContent { ViewerApp(graph, printer) }
  }
}
