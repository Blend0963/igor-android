package work.igor.voiture.ecrans.musique

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Une pochette décodée hors du fil de l'écran, à la taille voulue : jamais une grande image en mémoire. */
suspend fun imageMusique(o: ByteArray, cote: Int): ImageBitmap? = withContext(Dispatchers.Default) {
    runCatching {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(o, 0, o.size, b)
        val plus = minOf(b.outWidth, b.outHeight)
        if (plus <= 0) return@runCatching null
        var n = 1
        while (plus / (n * 2) >= cote) n *= 2
        val lue = BitmapFactory.decodeByteArray(o, 0, o.size, BitmapFactory.Options().apply { inSampleSize = n }) ?: return@runCatching null
        val k = cote.toFloat() / minOf(lue.width, lue.height)
        (if (k < 1f) Bitmap.createScaledBitmap(lue, (lue.width * k).toInt().coerceAtLeast(1), (lue.height * k).toInt().coerceAtLeast(1), true) else lue).asImageBitmap()
    }.getOrNull()
}
