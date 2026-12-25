package com.jaygindin.graincraft.app.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Opens web pages. The app's own files are private to it, so no other app can be handed one. */
internal class AndroidExternalBrowser(private val context: Context) : ExternalBrowser {
  override fun openFile(path: String) = Unit

  override fun openFolder(path: String) = Unit

  override fun openPage(url: String) {
    val view = Intent(Intent.ACTION_VIEW, url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
      context.startActivity(view)
    } catch (_: ActivityNotFoundException) {
      // No browser on this device; the link's own text says what it was for.
    }
  }
}
