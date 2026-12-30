package work.igor.telephone.musique

import android.content.Context
import android.media.AudioManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.io.File
import kotlin.math.roundToInt
import work.igor.telephone.House
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.reprend
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ClientPartout
import work.igor.voiture.musique.EnceinteVue
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.ImagesGardees
import work.igor.voiture.musique.LectureVue
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.VuePartout

/** La musique de la maison au téléphone : ce qui joue, la bibliothèque et les enceintes, par le site d'Igor. */
class MusiqueTelephone(val etat: EtatMusique = EtatMusique(), val client: ClientMusique?, /** Null, ou [EtatPartout.ancien] : la page d'avant. */ val partout: EtatPartout? = null) {
    /** Igor ne donne pas la musique à cet appareil (droit, réglage) ou ne la connaît pas encore : la page d'avant sert. */
    val absente: Boolean get() = etat.lecture == null && etat.enceinte == null && etat.refus in setOf(403, 404, 503)

    /** Le volume de chaque enceinte de la feuille Enceintes ; celui de l'enceinte commandée est dans [EtatMusique.lecture]. */
    val volumes = mutableStateMapOf<String, Int>()

    suspend fun litVolumes(c: ClientMusique) {
        for (x in etat.lecture?.lecteurs.orEmpty()) if (x.etat != EtatLecture.Indisponible) (c.lecture(x.lecteur) as? ReponseMusique.Ok)?.valeur?.volume?.let { volumes[x.lecteur] = it }
    }

    /** Les volumes que donne la musique partout ; un volume qu'on vient de poser n'est pas défait par une lecture partie avant. */
    fun noteVolumes(v: VuePartout) { if (System.currentTimeMillis() - poseA > 4_000) v.enceintes.forEach { x -> val id = x.lecteur; val n = x.volume; if (id != null && n != null) volumes[id] = n } }
    private var poseA = 0L

    suspend fun volume(c: ClientMusique, id: String, v: Int) {
        poseA = System.currentTimeMillis()
        if (id == etat.lecture?.lecteur) { volumes[id] = v; etat.volume(c, v); return }
        val avant = volumes[id]; volumes[id] = v
        (c.commande("volume", v.toDouble(), id) as? ReponseMusique.Refus)?.let { if (avant == null) volumes.remove(id) else volumes[id] = avant; etat.avis = it.phrase }
    }

    /** Ajoute [id] à ce qui joue, ou l'en retire. */
    suspend fun groupe(c: ClientMusique, id: String, joindre: Boolean) {
        val chef = etat.lecture?.let(ReglesEnceintes::chef) ?: return
        (c.groupe(chef, id, joindre) as? ReponseMusique.Refus)?.let { etat.avis = it.phrase }
    }

    /** Ce que montre l'accueil, partie par partie ; chacune dit si elle a pu être lue. */
    fun accueil(): List<suspend () -> Boolean> {
        val c = client ?: return emptyList(); val p = partout?.takeIf { !it.ancien }
        return listOfNotNull({ etat.litRecents(c) }, { etat.litStations(c) }, p?.let { { it.litSelections() } }, p?.let { { it.litRadios(etat) } })
    }

    companion object {
        /** Une par page Musique ouverte (celle d'Igor, l'application « Musique ») : l'une se ferme sans éteindre l'autre. */
        private fun enceinteDuTelephone() = object : EnceinteDuTelephone {
            override val possible get() = EnceinteTelephone.possible
            override fun allume(prendre: Boolean) = EnceinteTelephone.allume(this, prendre)
            override fun pageFermee() = EnceinteTelephone.pageFermee(this)
            override fun lecture() = EnceinteTelephone.lecture()
            override fun pause() = EnceinteTelephone.pause()
            override fun position() = EnceinteTelephone.vue.value.takeIf { it.enMain }?.position()
        }

        /** Un geste part toujours vers l'enceinte affichée, même si celle par défaut change entre-temps. */
        fun duSite(context: Context): MusiqueTelephone {
            val ctx = context.applicationContext; val etat = EtatMusique()
            val client = ClientMusique(ImagesGardees(File(ctx.cacheDir, "pochettes")), { etat.enceinte ?: etat.lecture?.lecteur }) { House.client(ctx)?.porte() }
            return MusiqueTelephone(etat, client, EtatPartout(ClientPartout { House.client(ctx)?.porte() }, client, enceinteDuTelephone(), VolumeAndroid(ctx)))
        }
    }
}

/** Lit ces parties à chaque retour à l'écran, et reprend celles qui ont échoué tant qu'il y est. */
internal suspend fun Lifecycle.relit(parties: List<suspend () -> Boolean>) = repeatOnLifecycle(Lifecycle.State.STARTED) { reprend(parties) }

/** Le volume multimédia de ce téléphone. */
private class VolumeAndroid(ctx: Context) : VolumeTelephone {
    private val son = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val max = son.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    override var volume by mutableIntStateOf(0)
        private set
    init { lis() }
    /** Entre deux crans d'Android, la place choisie reste montrée. */
    override fun lis() { val cran = son.getStreamVolume(AudioManager.STREAM_MUSIC); if (cran != cran(volume)) volume = (cran * 100f / max).roundToInt() }
    override fun pose(v: Int) { volume = v; runCatching { son.setStreamVolume(AudioManager.STREAM_MUSIC, cran(v), 0) }; lis() }
    private fun cran(v: Int) = (v * max / 100f).roundToInt()
}

object ReglesEnceintes {
    /** Celle qui mène le groupe : la première, selon Music Assistant. */
    fun chef(l: LectureVue): String = l.enceinte?.groupe?.firstOrNull() ?: l.lecteur

    /** Celles qui jouent ensemble (la commandée toujours comprise), puis les autres ; l'ordre de la maison est gardé. */
    fun partage(l: LectureVue): Pair<List<EnceinteVue>, List<EnceinteVue>> { val g = l.enceinte?.groupe.orEmpty() + l.lecteur; return l.lecteurs.partition { it.lecteur in g } }

    /** « Séjour », ou « Séjour + 2 ». */
    fun nom(l: LectureVue): String { val n = partage(l).first.size - 1; return (l.enceinte?.nom ?: "Enceinte") + if (n > 0) " + $n" else "" }
}
