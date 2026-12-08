package com.navpatr.app.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import com.navpatr.core.model.Patr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Hands the finished poster to Android's share sheet as a PNG.
 * Only the one image is readable by the app the person picks.
 *
 * @return false when the image could not be shared
 */
suspend fun sharePoster(
    context: Context,
    patr: Patr,
): Boolean {
    val file =
        withContext(Dispatchers.IO) {
            try {
                val folder = File(context.cacheDir, "posters").apply { mkdirs() }
                // One poster at a time is enough; older exports are removed.
                folder.listFiles()?.forEach { it.delete() }
                val target = File(folder, "patr-drop.png")
                val bitmap = PosterArt.image(patr)
                val written = target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
                target.takeIf { written }
            } catch (_: IOException) {
                null
            }
        } ?: return false
    val uri = FileProvider.getUriForFile(context, context.packageName + ".share", file)
    val send =
        Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(patr.title, uri)
    return runCatching { context.startActivity(Intent.createChooser(send, null)) }.isSuccess
}
