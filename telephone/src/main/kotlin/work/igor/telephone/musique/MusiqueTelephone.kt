package work.igor.telephone.musique

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import java.io.File
import work.igor.telephone.House
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.EnceinteVue
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.ImagesGardees
import work.igor.voiture.musique.LectureVue
import work.igor.voiture.musique.ReponseMusique

/** La musique de la maison au téléphone : ce qui joue, la bibliothèque et les enceintes, par le site d'Igor. */
class MusiqueTelephone(val etat: EtatMusique = EtatMusique(), val client: ClientMusique?) {
    /** Igor ne donne pas la musique à cet appareil (droit, réglage) ou ne la connaît pas encore : la page d'avant sert. */
    val absente: Boolean get() = etat.lecture == null && etat.enceinte == null && etat.refus in setOf(403, 404, 503)

    /** Le volume de chaque enceinte de la feuille Enceintes ; celui de l'enceinte commandée est dans [EtatMusique.lecture]. */
    val volumes = mutableStateMapOf<String, Int>()

    suspend fun litVolumes(c: ClientMusique) {
        for (x in etat.lecture?.lecteurs.orEmpty()) if (x.etat != EtatLecture.Indisponible) (c.lecture(x.lecteur) as? ReponseMusique.Ok)?.valeur?.volume?.let { volumes[x.lecteur] = it }
    }

    suspend fun volume(c: ClientMusique, id: String, v: Int) {
        if (id == etat.lecture?.lecteur) { volumes[id] = v; etat.volume(c, v); return }
        val avant = volumes[id]; volumes[id] = v
        (c.commande("volume", v.toDouble(), id) as? ReponseMusique.Refus)?.let { if (avant == null) volumes.remove(id) else volumes[id] = avant; etat.avis = it.phrase }
    }

    /** Ajoute [id] à ce qui joue, ou l'en retire. */
    suspend fun groupe(c: ClientMusique, id: String, joindre: Boolean) {
        val chef = etat.lecture?.let(ReglesEnceintes::chef) ?: return
        (c.groupe(chef, id, joindre) as? ReponseMusique.Refus)?.let { etat.avis = it.phrase }
    }

    companion object {
        /** Un geste part toujours vers l'enceinte affichée, même si celle par défaut change entre-temps. */
        fun duSite(context: Context): MusiqueTelephone {
            val ctx = context.applicationContext; val etat = EtatMusique()
            return MusiqueTelephone(etat, ClientMusique(ImagesGardees(File(ctx.cacheDir, "pochettes")), { etat.enceinte ?: etat.lecture?.lecteur }) { House.client(ctx)?.porte() })
        }
    }
}

object ReglesEnceintes {
    /** Celle qui mène le groupe : la première, selon Music Assistant. */
    fun chef(l: LectureVue): String = l.enceinte?.groupe?.firstOrNull() ?: l.lecteur

    /** Celles qui jouent ensemble (la commandée toujours comprise), puis les autres ; l'ordre de la maison est gardé. */
    fun partage(l: LectureVue): Pair<List<EnceinteVue>, List<EnceinteVue>> { val g = l.enceinte?.groupe.orEmpty() + l.lecteur; return l.lecteurs.partition { it.lecteur in g } }

    /** « Séjour », ou « Séjour + 2 ». */
    fun nom(l: LectureVue): String { val n = partage(l).first.size - 1; return (l.enceinte?.nom ?: "Enceinte") + if (n > 0) " + $n" else "" }
}
