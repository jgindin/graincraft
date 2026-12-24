package com.jaygindin.graincraft.app.platform

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.jaygindin.graincraft.app.ui.preview.ArgbImageFactory

/** Makes the preview's grain textures; Android's bitmaps take ARGB ints as they are. */
object AndroidArgbImageFactory : ArgbImageFactory {
  override fun create(argb: IntArray, width: Int, height: Int): ImageBitmap =
    Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}
