package work.igor.explorer

import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asImageBitmap
import com.mapbox.maps.MapView
import work.igor.commun.theme.Flou
import work.igor.explorer.ecrans.carte.RefletCarte
import work.igor.explorer.ecrans.carte.Reflets

/**
 * Le reflet de la carte Mapbox (croquis 175 : le flou derrière le verre posé sur la carte). La carte est dessinée par
 * Mapbox dans une SurfaceView, que les flous d'Android ne voient pas : on en prend une COPIE RÉDUITE (1/8 dans chaque
 * sens) par PixelCopy, on la floute en Kotlin (Flou) sur un fil à part, et les écrans la redessinent derrière chaque
 * panneau (RefletCarte). Valable dès Android 8, donc sur l'autoradio.
 *
 * - Une copie ne part que lorsque Mapbox vient de dessiner une image ([imageDessinee]) : carte immobile, rien ne tourne.
 * - Au plus une copie toutes les [INTERVALLE_MS] pendant que la carte bouge, et une dernière à l'arrêt.
 * - Rien n'est alloué par copie : deux images réduites servent à tour de rôle (celle montrée, celle qu'on remplit).
 * - Écran caché, surface absente ou copie refusée : pas de reflet (le verre se dessine sans flou), rien ne casse.
 *
 * Tout se pilote du fil principal ; seuls la copie et le flou tournent sur le fil du reflet.
 * Écrit sans pouvoir être construit ici (comme CarteMapbox) : à essayer sur l'appareil.
 */
internal class RefletMapbox(private val vue: MapView, private val densite: Float) {
    private val etat = mutableStateOf<RefletCarte?>(null)
    val reflet: State<RefletCarte?> get() = etat

    private val principal = Handler(Looper.getMainLooper())
    private var fil: HandlerThread? = null
    private var travail: Handler? = null

    /** Les deux images et leurs reflets, à tour de rôle ; [montree] : celle que les écrans dessinent. */
    private var images: Array<Bitmap>? = null
    private var reflets: Array<RefletCarte>? = null
    private var montree = 0
    private var pixels = IntArray(0)
    private var flou: Flou? = null
    /** Change à chaque nouvelle taille : une copie partie avant n'est pas publiée. */
    private var generation = 0

    private var derniere = 0L
    private var enCours = false
    private var redemandee = false
    private var programmee = false
    private var fermee = false
    /** Moins de copies (l'écran déporté) ; fil principal. */
    var econome = false
    private val plusTard = Runnable { programmee = false; imageDessinee() }

    /** Mapbox vient de dessiner une image de la carte (fil principal) : une copie part, ou attend son tour. */
    fun imageDessinee() {
        if (fermee) return
        // Une copie dont la réponse ne vient jamais (surface perdue en route) ne bloque pas les suivantes au-delà de 2 s.
        if (enCours && SystemClock.uptimeMillis() - derniere < ATTENTE_MAX_MS) { redemandee = true; return }
        val reste = derniere + (if (econome) INTERVALLE_ECONOME_MS else INTERVALLE_MS) - SystemClock.uptimeMillis()
        if (reste > 0) {
            if (!programmee) { programmee = true; principal.postDelayed(plusTard, reste) }
            return
        }
        copie()
    }

    private fun copie() {
        val l = vue.width; val h = vue.height
        // Écran caché ou pas encore mesuré : rien (le dernier reflet reste, il sera refait à la prochaine image).
        if (!vue.isShown || l <= 0 || h <= 0) return
        val pl = (l / Reflets.REDUCTION).coerceAtLeast(1); val ph = (h / Reflets.REDUCTION).coerceAtLeast(1)
        var deux = images
        if (deux == null || deux[0].width != pl || deux[0].height != ph || reflets?.get(0)?.largeurPx != l || reflets?.get(0)?.hauteurPx != h) {
            // La taille a changé (rotation, pliage) : de nouvelles images ; les anciennes partent seules (elles peuvent
            // encore être dessinées par une image en cours, on ne les recycle pas).
            deux = try {
                arrayOf(Bitmap.createBitmap(pl, ph, Bitmap.Config.ARGB_8888), Bitmap.createBitmap(pl, ph, Bitmap.Config.ARGB_8888))
            } catch (e: OutOfMemoryError) { echec(); return }
            images = deux
            reflets = arrayOf(RefletCarte(deux[0].asImageBitmap(), l, h), RefletCarte(deux[1].asImageBitmap(), l, h))
            pixels = IntArray(pl * ph); flou = Flou(pl, ph); montree = 0; generation++
            etat.value = null
        }
        val cible = 1 - montree
        val image = deux[cible]
        val tampon = pixels; val f = flou ?: return; val gen = generation
        val rayon = Reflets.rayon(densite)
        val t = travail ?: HandlerThread("igor-reflet").also { it.start(); fil = it }.let { Handler(it.looper).also { hd -> travail = hd } }
        enCours = true; derniere = SystemClock.uptimeMillis()
        // Sur le fil du reflet : le flou, puis la publication sur le fil principal.
        val suite = { ok: Boolean ->
            if (ok) runCatching { Reflets.floute(image, tampon, f, rayon) }.onFailure { principal.post { finie(gen, cible, false) } }
                .onSuccess { principal.post { finie(gen, cible, true) } }
            else principal.post { finie(gen, cible, false) }
            Unit
        }
        try {
            val texture = cherche(vue, TextureView::class.java)
            val surface = if (texture == null) cherche(vue, SurfaceView::class.java) else null
            when {
                // Mode TextureView : l'image se lit sur le fil principal, déjà réduite à la taille de la cible.
                texture != null -> { val lue = texture.isAvailable && texture.getBitmap(image) != null; t.post { suite(lue) } }
                surface != null && surface.holder.surface.isValid ->
                    PixelCopy.request(surface, image, { r -> suite(r == PixelCopy.SUCCESS) }, t)
                else -> { enCours = false; echec() }
            }
        } catch (e: RuntimeException) {
            // PixelCopy refuse une surface détruite entre-temps (IllegalArgumentException) : pas de reflet cette fois.
            enCours = false; echec()
        }
    }

    /** Une copie est finie (fil principal) : elle devient l'image montrée ; ratée, plus de reflet (pas de flou). */
    private fun finie(gen: Int, cible: Int, ok: Boolean) {
        enCours = false
        if (fermee) return
        if (gen == generation) {
            if (ok) { montree = cible; etat.value = reflets?.get(cible) } else echec()
        }
        if (redemandee) { redemandee = false; imageDessinee() }
    }

    private fun echec() { etat.value = null }

    /** La carte quitte l'écran : plus de copie, le fil s'arrête. */
    fun ferme() {
        fermee = true
        principal.removeCallbacks(plusTard)
        fil?.quitSafely(); fil = null; travail = null
        etat.value = null
    }

    /** La vue de dessin de la carte (une SurfaceView, ou une TextureView), cherchée parmi les enfants de la MapView. */
    private fun <T : View> cherche(v: View, sorte: Class<T>): T? {
        if (sorte.isInstance(v)) return sorte.cast(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) cherche(v.getChildAt(i), sorte)?.let { return it }
        return null
    }

    private companion object {
        /** Au plus une copie toutes les 120 ms (8 par seconde) pendant que la carte bouge. */
        const val INTERVALLE_MS = 120L
        /** Sur l'écran déporté, presque aucun verre sur la carte : une copie toutes les 2 s suffit. */
        const val INTERVALLE_ECONOME_MS = 2_000L
        const val ATTENTE_MAX_MS = 2_000L
    }
}
