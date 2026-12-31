package work.igor.telephone.voiture

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import work.igor.commun.voiture.DossierGarage
import work.igor.commun.voiture.PagesDossier
import work.igor.commun.voiture.TableurGarage
import work.igor.commun.voiture.TracePdf
import work.igor.telephone.R

/** Le dessin des pages du dossier (la mise en page est dans [PagesDossier]). Un point du PDF vaut un pixel de la toile. */
internal class PdfGarage(ctx: Context) {
    private fun police(ctx: Context, id: Int, repli: Typeface) = runCatching { ResourcesCompat.getFont(ctx, id) }.getOrNull() ?: repli
    private val normal = police(ctx, R.font.barlow_regular, Typeface.DEFAULT)
    private val gras = police(ctx, R.font.barlow_medium, Typeface.DEFAULT_BOLD)
    private val lettre = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { hinting = Paint.HINTING_OFF }
    private val trait = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }

    fun pages(d: DossierGarage): List<List<TracePdf>> = PagesDossier.compose(d) { t, taille, g -> pose(taille, g).measureText(t) }
    private fun pose(taille: Float, g: Boolean) = lettre.apply { textSize = taille; typeface = if (g) gras else normal }

    fun dessine(c: Canvas, page: List<TracePdf>) {
        c.drawColor(Color.WHITE)
        for (e in page) when (e) {
            is TracePdf.Texte -> pose(e.taille, e.gras).let { it.color = e.couleur; it.textAlign = if (e.aDroite) Paint.Align.RIGHT else Paint.Align.LEFT; c.drawText(e.t, e.x, e.y, it) }
            is TracePdf.Trait -> c.drawPath(Path().apply { moveTo(e.x1, e.y1); lineTo(e.x2, e.y2) }, trait.apply { color = e.couleur; strokeWidth = e.epaisseur; strokeCap = Paint.Cap.BUTT; pathEffect = if (e.pointille) DashPathEffect(floatArrayOf(3f, 3f), 0f) else null })
            is TracePdf.Courbe -> c.drawPath(Path().apply { e.points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) } }, trait.apply { color = e.couleur; strokeWidth = e.epaisseur; strokeCap = Paint.Cap.ROUND; pathEffect = null })
        }
    }

    fun ecrit(d: DossierGarage, sortie: OutputStream) {
        val pdf = PdfDocument()
        try {
            pages(d).forEachIndexed { i, l ->
                val p = pdf.startPage(PdfDocument.PageInfo.Builder(PagesDossier.LARGEUR.toInt(), PagesDossier.HAUTEUR.toInt(), i + 1).create())
                dessine(p.canvas, l); pdf.finishPage(p)
            }
            pdf.writeTo(sortie)
        } finally { pdf.close() }
    }
}

internal enum class SortieDossier(val extension: String, val type: String) {
    PDF("pdf", "application/pdf"), EXCEL("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"), CSV("csv", "text/csv")
}

/** L'export : un seul fichier à la fois, dans le cache de l'application, prêté à l'application choisie. Rien ne part tout seul. */
internal object PartageDossier {
    /** Le même chemin que `res/xml/photos.xml`. */
    const val DOSSIER = "dossier-garage"

    /** Au démarrage de l'application : l'export de plus d'une heure a été lu ou abandonné. */
    fun menage(cache: File, maintenant: Long = System.currentTimeMillis()) {
        val d = File(cache, DOSSIER)
        if (d.listFiles().orEmpty().none { maintenant - it.lastModified() < 3_600_000 }) d.deleteRecursively()
    }

    /** Le dossier vidé de l'export d'avant, puis le nouveau. */
    fun ecrit(cache: File, d: DossierGarage, sortie: SortieDossier, pdf: (OutputStream) -> Unit): File {
        val dossier = File(cache, DOSSIER).apply { deleteRecursively(); mkdirs() }
        val f = File(dossier, DossierGarage.fichier(d.a, d.zone, sortie.extension))
        f.outputStream().buffered().use { o ->
            when (sortie) { SortieDossier.PDF -> pdf(o); SortieDossier.EXCEL -> TableurGarage.excel(d, o); SortieDossier.CSV -> TableurGarage.csv(d, o) }
        }
        return f
    }

    /** null : la feuille de partage est ouverte ; sinon ce qui a manqué. */
    suspend fun partage(ctx: Context, d: DossierGarage, sortie: SortieDossier): String? {
        val f = try { withContext(Dispatchers.IO) { ecrit(ctx.cacheDir, d, sortie) { PdfGarage(ctx).ecrit(d, it) } } }
        catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { return "Le fichier n'a pas pu être créé" }
        return try {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.photos", f)
            val i = Intent(Intent.ACTION_SEND).setType(sortie.type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            i.clipData = ClipData.newRawUri(f.name, uri)
            ctx.startActivity(Intent.createChooser(i, null)); null
        } catch (_: ActivityNotFoundException) { "Aucune application pour ce fichier" }
    }
}
