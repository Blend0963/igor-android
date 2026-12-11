package work.igor.telephone.voiture

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import work.igor.commun.musique.EcouteMusique
import work.igor.commun.musique.PhraseMusique
import work.igor.commun.musique.ReponseMusique
import work.igor.voiture.ecrans.MusiqueVue
import work.igor.voiture.ecrans.parler.EtatParler

/** L'extrait écouté : [audio] null quand l'enregistrement est vide ; [niveauMax] : l'amplitude la plus haute relevée. */
class Extrait(val audio: ByteArray?, val niveauMax: Int)

/** Ce que le déroulé demande à l'écran « Parler » (le focus, la relance, le micro, le site, la voix). */
interface PiecesMusique {
    fun montre(e: EtatParler)
    /** Rend le focus audio (`FocusMusique.aucun`). */
    fun rend()
    /** Relit ce qui joue et le relance si besoin ([RepriseMusique]) ; rend la main une fois fait. */
    suspend fun relance()
    /** [EcouteMusique.EXTRAIT_MS] d'écoute, sans tenir le focus ; null : pas de micro (refusé, ou aucun ne répond). */
    suspend fun ecoute(): Extrait?
    suspend fun envoie(audio: ByteArray): ReponseMusique
    /** La musique baissée (`FocusMusique.parole`), la phrase dite ; rend la main quand elle est dite. */
    suspend fun dit(phrase: String)
}

/**
 * « C'est quoi cette chanson ? » sur l'autoradio (conception du 6 décembre 2026, § 4). [avant] : ce qui était montré à
 * l'appui sur « Parler », relevé avant la pause. S'il jouait avec un titre et un artiste (et pas le nom d'une station),
 * la phrase est faite sur place. Sinon : le focus rendu, la lecture relancée, 1 s de stabilisation, 10 s d'écoute sans
 * focus, l'envoi au site. Dans tous les cas : la phrase dite musique baissée, puis le focus rendu et la lecture relancée.
 * Sans Android : les pièces sont données par l'écran (MusiqueAutoradioTest). Lancé par la liste fixe
 * (`DemandeMusique`) ou par Igor quand il a compris qu'il faut écouter (la puce `musique`, `MusiqueParIgor`).
 * Rend le numéro Deezer du morceau reconnu (« Ouvrir dans Deezer »), ou null.
 */
class MusiqueAutoradio(private val p: PiecesMusique) {
    suspend fun deroule(avant: MusiqueVue?): String? {
        val r = avant?.let { PhraseMusique.deCeQuiJoue(it.source, it.titre, it.artiste, it.joue) }?.let { ReponseMusique(true, it) } ?: ecoute()
        // Rangé dans les musiques reconnues par le site (conception du 11 décembre 2026) : la puce, rien à toucher.
        p.montre(EtatParler.Repond(r.phrase, deezer = r.deezer, enregistree = r.reconnue != null))
        p.dit(r.phrase)
        p.rend()
        p.relance()
        return r.deezer
    }

    private suspend fun ecoute(): ReponseMusique {
        // Croquis 83 : le disque tourne pendant l'écoute (l'égaliseur, posé par les pièces), puis la recherche.
        p.montre(EtatParler.Musique())
        return try {
            p.rend()
            p.relance()
            delay(STABILISATION_MS)
            val x = p.ecoute() ?: return ReponseMusique(false, EcouteMusique.PAS_DE_MICRO)
            val audio = x.audio?.takeIf { EcouteMusique.entendue(x.niveauMax, autoradio = true) } ?: return ReponseMusique(false, EcouteMusique.PAS_DE_MUSIQUE)
            p.montre(EtatParler.Musique(cherche = true))
            p.envoie(audio)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ReponseMusique(false, PANNE)
        }
    }

    companion object {
        /** Le temps que la musique reprenne pour de bon avant d'écouter. */
        const val STABILISATION_MS = 1_000L
        const val PANNE = "Je n'ai pas pu écouter la musique."
        /** Le temps que l'écran reste après la phrase dite, avant de se retirer. */
        const val FIN_MS = 2_500L
        /** Avec « Ouvrir dans Deezer » : le temps de le toucher. */
        const val FIN_DEEZER_MS = 10_000L

        fun attenteFin(deezer: String?): Long = if (deezer != null) FIN_DEEZER_MS else FIN_MS
    }
}
