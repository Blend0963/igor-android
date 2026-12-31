package work.igor.telephone.coeur

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import work.igor.commun.coeur.ImageJointe
import java.io.ByteArrayOutputStream
import java.io.File

/*
 * Les images jointes (trombone, photo, « Partager vers Igor ») : lues, réduites à 1 600 px au plus de côté et
 * recompressées en JPEG (comme le panneau d'origine), avant de vérifier les limites de K3 (4 images, 8 Mo en tout).
 * Rien n'est gardé sur le téléphone : la photo prise passe par un fichier du cache, effacé aussitôt lue.
 * Écrit d'après la documentation d'Android ; la rotation des photos est celle d'ImageDecoder (Android 9 et plus) ;
 * sur Android 8, une photo peut arriver couchée.
 */
object Photos {
    const val COTE_MAX = 1600
    /** Une image source au-delà : refusée sans la lire (un fichier fou ne remplit pas la mémoire). */
    private const val SOURCE_MAX = 40L * 1024 * 1024

    /** Lit [uri] et rend une image prête à partir, ou null si elle est illisible. */
    suspend fun prepare(ctx: Context, uri: Uri): ImageJointe? = withContext(Dispatchers.IO) {
        runCatching {
            val taille = ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            if (taille > SOURCE_MAX) return@runCatching null
            val bmp = decode(ctx, uri) ?: return@runCatching null
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
            bmp.recycle()
            ImageJointe("image/jpeg", out.toByteArray())
        }.getOrNull()
    }

    private fun decode(ctx: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val src = ImageDecoder.createSource(ctx.contentResolver, uri)
            return ImageDecoder.decodeBitmap(src) { dec, info, _ ->
                val (w, h) = info.size.width to info.size.height
                val f = COTE_MAX.toFloat() / maxOf(w, h)
                if (f < 1f) dec.setTargetSize((w * f).toInt().coerceAtLeast(1), (h * f).toInt().coerceAtLeast(1))
                dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bornes = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bornes) }
        var echantillon = 1
        while (maxOf(bornes.outWidth, bornes.outHeight) / (echantillon * 2) >= COTE_MAX) echantillon *= 2
        val b = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = echantillon }) } ?: return null
        val f = COTE_MAX.toFloat() / maxOf(b.width, b.height)
        if (f >= 1f) return b
        return Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true).also { if (it !== b) b.recycle() }
    }

    fun vide(ctx: Context) { File(ctx.cacheDir, "photos").listFiles()?.forEach { it.delete() } }

    /** Un fichier vide du cache où l'appareil photo écrit, et son adresse pour lui (FileProvider). */
    fun nouvellePhoto(ctx: Context): Pair<File, Uri> {
        val dossier = File(ctx.cacheDir, "photos").apply { mkdirs() }
        dossier.listFiles()?.forEach { it.delete() }
        val f = File(dossier, "photo-${System.currentTimeMillis()}.jpg")
        return f to FileProvider.getUriForFile(ctx, "${ctx.packageName}.photos", f)
    }

    /** Lit un fichier quelconque (trombone « tout type ») : nom, type déclaré, octets lus en mémoire. */
    suspend fun fichier(ctx: Context, uri: Uri): work.igor.commun.coeur.FichierJoint? = withContext(Dispatchers.IO) {
        runCatching {
            val nom = uri.lastPathSegment?.substringAfterLast('/')?.take(200)?.ifBlank { "fichier" } ?: "fichier"
            val type = ctx.contentResolver.getType(uri)?.take(100) ?: "application/octet-stream"
            if (type !in work.igor.commun.coeur.Fichiers.TYPES) return@runCatching null
            val taille = ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            if (taille > work.igor.commun.coeur.Fichiers.MAX_OCTETS.toLong()) return@runCatching null
            val octets = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
            work.igor.commun.coeur.FichierJoint(nom, type, octets)
        }.getOrNull()
    }
}
