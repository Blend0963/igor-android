package work.igor.telephone.montre

import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import work.igor.commun.montre.ClientPhotos
import work.igor.commun.montre.EtatFilePhotos
import work.igor.commun.montre.FilePhotos
import work.igor.commun.montre.PhotoTelephone
import work.igor.commun.montre.PhotosSortie
import work.igor.commun.montre.RangementDossier
import work.igor.telephone.Site
import java.io.ByteArrayOutputStream
import java.io.File

/** Une photo réduite, prête pour la file : le JPEG ré-encodé (sans métadonnées), l'heure et la position à part. */
class PhotoReduite(val jpeg: ByteArray, val lat: Double?, val lon: Double?)

/** Coche ou décoche une photo ; au-delà de [place] photos cochées, rien de plus ne se coche. */
internal fun bascule(choisies: Set<Long>, id: Long, place: Int): Set<Long> = when {
    id in choisies -> choisies - id
    choisies.size >= place -> choisies
    else -> choisies + id
}

/**
 * Les photos de la sortie sur le téléphone (conception du 11 décembre 2026, § 1) : la lecture par MediaStore des photos
 * prises pendant la séance, leurs vignettes, la réduction (1 600 px, JPEG 85, ré-encodé par `Bitmap.compress`, donc
 * sans EXIF), et la file d'envoi au site, gardée dans `filesDir/montre/photos/`. Le journal d'Android ne dit jamais une
 * heure, une position ni une taille.
 */
object PhotosMontre {
    private const val JOURNAL = "IgorPhotos"
    private const val LIGNES_MAX = 500

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var file: FilePhotos? = null
    private val _etat = MutableStateFlow(EtatFilePhotos(0, 0, null))
    val etat: StateFlow<EtatFilePhotos> = _etat.asStateFlow()

    @Synchronized fun file(ctx: Context): FilePhotos =
        file ?: FilePhotos(RangementDossier(File(ctx.applicationContext.filesDir, "montre/photos"))).also { file = it; _etat.value = it.etat() }

    /** La lecture des photos est-elle permise (selon la vraie version d'Android, `SDK_INT`) ? */
    fun lecturePermise(ctx: Context): Boolean =
        ctx.checkSelfPermission(PhotosSortie.permissionLecture(Build.VERSION.SDK_INT)) == PackageManager.PERMISSION_GRANTED

    private fun positionPermise(ctx: Context): Boolean = Build.VERSION.SDK_INT < 29 ||
        ctx.checkSelfPermission("android.permission.ACCESS_MEDIA_LOCATION") == PackageManager.PERMISSION_GRANTED

    /** Les photos prises pendant la séance, à 5 min près, dans l'ordre de la prise. Vide sans permission. */
    fun photosDeLaSeance(ctx: Context, debut: Long, dureeS: Int): List<PhotoTelephone> {
        if (!lecturePermise(ctx)) return emptyList()
        val f = PhotosSortie.fenetre(debut, dureeS)
        val prise = MediaStore.Images.Media.DATE_TAKEN
        val ajout = MediaStore.Images.Media.DATE_ADDED
        val selection = "($prise >= ? AND $prise <= ?) OR (($prise IS NULL OR $prise <= 0) AND $ajout >= ? AND $ajout <= ?)"
        val args = arrayOf(f.first.toString(), f.last.toString(), (f.first / 1000).toString(), (f.last / 1000 + 1).toString())
        val l = mutableListOf<PhotoTelephone>()
        runCatching {
            ctx.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media._ID, prise, ajout),
                selection, args, "$prise ASC")?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val iPrise = c.getColumnIndexOrThrow(prise)
                val iAjout = c.getColumnIndexOrThrow(ajout)
                while (c.moveToNext() && l.size < LIGNES_MAX) {
                    val t = PhotosSortie.heure(if (c.isNull(iPrise)) null else c.getLong(iPrise), if (c.isNull(iAjout)) null else c.getLong(iAjout)) ?: continue
                    l += PhotoTelephone(c.getLong(iId), t)
                }
            }
        }.onFailure { Log.w(JOURNAL, "lecture des photos impossible") }
        return PhotosSortie.choisir(l, debut, dureeS)
    }

    private fun uri(id: Long): Uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

    /** Une vignette d'environ [cote] px ; null si la photo ne se lit pas. */
    fun vignette(ctx: Context, id: Long, cote: Int = 240): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 29) ctx.contentResolver.loadThumbnail(uri(id), Size(cote, cote), null)
        else decode(ctx, uri(id), cote)
    }.getOrNull()

    /** Une vignette d'un JPEG reçu du site. */
    fun vignette(jpeg: ByteArray, cote: Int = 240): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, o)
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = PhotosSortie.echantillon(o.outWidth, o.outHeight, cote) })
    }.getOrNull()

    private fun decode(ctx: Context, u: Uri, cote: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        val s = PhotosSortie.echantillon(o.outWidth, o.outHeight, cote)
        return ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }
    }

    /**
     * La photo réduite : 1 600 px de côté au plus, tournée selon son EXIF, ré-encodée en JPEG 85 (aucune métadonnée ne
     * survit). La position vient de l'EXIF d'origine, seulement si Android la donne (Android 10 et plus : permission
     * « position des photos »). Null si elle ne se lit pas ou reste au-dessus de 3 Mo.
     */
    fun reduis(ctx: Context, id: Long): PhotoReduite? = try {
        val u = uri(id)
        val (orientation, pos) = exif(ctx, u)
        val brut = decode(ctx, u, PhotosSortie.COTE_MAX) ?: return null
        val (l, h) = PhotosSortie.taille(brut.width, brut.height) ?: return null
        var b = if (l != brut.width || h != brut.height) Bitmap.createScaledBitmap(brut, l, h, true) else brut
        val r = PhotosSortie.rotation(orientation)
        if (r != 0) b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(r.toFloat()) }, true)
        val jpeg = listOf(PhotosSortie.QUALITE, 70).firstNotNullOfOrNull { q ->
            ByteArrayOutputStream().use { out -> b.compress(Bitmap.CompressFormat.JPEG, q, out); out.toByteArray() }
                .takeIf { it.size <= PhotosSortie.OCTETS_MAX && PhotosSortie.estJpeg(it) }
        }
        jpeg?.let { PhotoReduite(it, pos?.first, pos?.second) }
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    /** L'orientation EXIF et la position (si Android la donne) ; la position cachée par Android vaut (0, 0) : écartée. */
    private fun exif(ctx: Context, u: Uri): Pair<Int, Pair<Double, Double>?> {
        val origine = if (Build.VERSION.SDK_INT >= 29 && positionPermise(ctx)) runCatching { MediaStore.setRequireOriginal(u) }.getOrNull() else null
        val e = (origine?.let { o -> runCatching { ctx.contentResolver.openInputStream(o)?.use { ExifInterface(it) } }.getOrNull() }
            ?: runCatching { ctx.contentResolver.openInputStream(u)?.use { ExifInterface(it) } }.getOrNull()) ?: return 1 to null
        val orientation = e.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        val ll = FloatArray(2)
        @Suppress("DEPRECATION")
        val pos = if ((origine != null || Build.VERSION.SDK_INT < 29) && e.getLatLong(ll)) PhotosSortie.position(ll[0].toDouble(), ll[1].toDouble()) else null
        return orientation to pos
    }

    /** Met une photo réduite dans la file ; faux si elle n'y entre pas. */
    fun ajoute(ctx: Context, seanceId: String, p: PhotoTelephone, r: PhotoReduite): Boolean {
        val pid = PhotosSortie.pid(p.mediaId) ?: return false
        return file(ctx).ajoute(seanceId, pid, p.t, r.lat, r.lon, r.jpeg).also { _etat.value = file(ctx).etat() }
    }

    fun enAttente(ctx: Context, seanceId: String): Int = file(ctx).enAttente(seanceId)

    /** Rejoue la file maintenant (une seule à la fois : la file le garantit) ; rend son état. */
    suspend fun envoieMaintenant(ctx: Context): EtatFilePhotos {
        val f = file(ctx)
        val porte = runCatching { Site.client(ctx.applicationContext)?.porte() }.getOrNull() ?: return f.etat()
        return runCatching { f.envoie(ClientPhotos(porte)::envoie) }.getOrElse { f.etat() }.also { _etat.value = it }
    }

    /** Rejoue la file en arrière-plan (au chargement des pages de la montre, après un ajout). */
    fun envoie(ctx: Context) {
        val c = ctx.applicationContext
        portee.launch { envoieMaintenant(c) }
    }

    /** La séance est effacée : ses photos en attente ne partent plus. */
    fun oublieSeance(ctx: Context, seanceId: String) { file(ctx).oublieSeance(seanceId); _etat.value = file(ctx).etat() }

    /** « Oublier cet appareil », « Tout effacer » : la file s'en va. */
    fun oublie(ctx: Context) { file(ctx).vide(); _etat.value = file(ctx).etat() }
}
