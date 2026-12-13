package work.igor.telephone.coeur.pieces

import work.igor.commun.coeur.BoutonPiece
import work.igor.commun.coeur.ClientPieces
import work.igor.commun.coeur.Composition
import work.igor.commun.coeur.ContenuPiece
import work.igor.commun.coeur.GenreBouton
import work.igor.commun.coeur.PieceIgor
import work.igor.commun.coeur.PiecesIgor
import work.igor.commun.coeur.ResultatAgir

/**
 * Ce que l'écran sait faire des boutons d'une composition (le téléphone, la tablette, l'autoradio) ; tout est
 * facultatif : sans [agir], un ⚡ dit « Pas d'action possible ici. ».
 */
class ActionsPieces(
    /** ✦ et les réponses (question, formulaire) : le texte part comme le message suivant de la personne. */
    val envoyer: ((String) -> Unit)? = null,
    /** ⚡ : `POST /pieces/agir {jeton, confirme?}`. */
    val agir: (suspend (String, Boolean) -> ResultatAgir)? = null,
    /** La météo d'un autre lieu, ou « Réessayer » : le corps de `GET /pieces/meteo`. */
    val meteo: (suspend (String) -> String?)? = null,
    /** « ouvrir » : une vue de l'application (`cible.ecran`) ; faux si elle n'existe pas ici. */
    val ouvrir: ((Map<String, String>, PieceIgor?) -> Boolean)? = null,
    val maintenant: () -> Long = System::currentTimeMillis,
)

/** Ce qu'un toucher de bouton doit faire. */
sealed interface GestePiece {
    data class Agir(val jeton: String) : GestePiece
    data class Envoyer(val texte: String) : GestePiece
    data class Local(val cible: Map<String, String>) : GestePiece
    data class Ouvrir(val cible: Map<String, String>) : GestePiece
    data class Refus(val texte: String) : GestePiece
}

/** Un mot sous une rangée de boutons (« … », « C'est allumé. », un refus). */
data class MotPiece(val texte: String, val erreur: Boolean = false)

/** Une action lourde qui attend « Confirmer » : le même jeton repartira avec `confirme: true`. */
data class Confirmation(val cle: String, val jeton: String, val question: String)

object GestesPieces {
    const val SUITE = "suite"
    const val DERNIERE = "Seule la dernière réponse d'Igor y répond."
    const val SANS_ACTION = "Pas d'action possible ici."

    /**
     * Le geste d'un bouton. [actif] : la réponse est la dernière (les ✦ et les questions n'y répondent que là, comme les
     * sondages du fil). Un ⚡ d'une pièce périmée (`vit_jusqua`) ne part pas.
     */
    fun geste(b: BoutonPiece, piece: PieceIgor?, actif: Boolean, maintenant: Long): GestePiece = when (b.genre) {
        GenreBouton.ACTION -> when {
            piece != null && !piece.vivante(maintenant) -> GestePiece.Refus(ClientPieces.PERIME)
            b.jeton == null -> GestePiece.Refus(ClientPieces.PERIME)
            else -> GestePiece.Agir(b.jeton!!)
        }
        GenreBouton.DEMANDE -> if (!actif) GestePiece.Refus(DERNIERE) else b.texte?.let(GestePiece::Envoyer) ?: GestePiece.Refus(DERNIERE)
        GenreBouton.LOCAL -> GestePiece.Local(b.cible)
        GenreBouton.OUVRIR -> GestePiece.Ouvrir(b.cible)
    }

    /** Le petit signe devant un libellé : ⚡ agit, ✦ demande à Igor ; les autres n'en ont pas. */
    fun signe(b: BoutonPiece): String? = when (b.genre) { GenreBouton.ACTION -> "⚡"; GenreBouton.DEMANDE -> "✦"; else -> null }

    /** L'étiquette d'une pièce : « native », « composée », « question ». */
    fun etiquette(p: PieceIgor): String = when (p.sorte) {
        work.igor.commun.coeur.Sorte.NATIVE -> "native"
        work.igor.commun.coeur.Sorte.COMPOSEE -> "composée"
        work.igor.commun.coeur.Sorte.QUESTION -> "question"
    }

    /** L'état d'un appareil en mots. */
    fun etat(etat: String): String = when (etat) {
        "on" -> "allumé"; "off" -> "éteint"; "open" -> "ouvert"; "closed" -> "fermé"; "opening" -> "s'ouvre"; "closing" -> "se ferme"
        "locked" -> "verrouillé"; "unlocked" -> "déverrouillé"; "playing" -> "en lecture"; "paused" -> "en pause"; "idle" -> "au repos"
        "unavailable" -> "indisponible"; "unknown" -> "inconnu"; "heat" -> "chauffe"; "cool" -> "refroidit"
        "armed_away", "armed_home", "armed_night" -> "armée"; "disarmed" -> "désarmée"
        else -> etat
    }

    /** Un appareil qu'on bascule d'un toucher (son ⚡ « basculer », le jeton porté par l'appareil). */
    fun allume(etat: String) = etat == "on" || etat == "open" || etat == "playing" || etat == "unlocked"
}

/**
 * L'état d'une composition à l'écran : les pièces (mises à jour après un ⚡ ou une autre météo), les mots sous les
 * boutons, la confirmation en attente, les choix d'une question et ce qui a déjà été répondu (figé). Pur.
 */
data class EtatComposition(
    val composition: Composition,
    val pieces: List<PieceIgor> = composition.pieces,
    val mots: Map<String, MotPiece> = emptyMap(),
    val aConfirmer: Confirmation? = null,
    val choix: Map<String, Set<Int>> = emptyMap(),
    val valeurs: Map<String, Map<String, String>> = emptyMap(),
    val repondu: Set<String> = emptySet(),
) {
    fun enCours(cle: String) = copy(mots = mots + (cle to MotPiece("…")), aConfirmer = null)

    fun mot(cle: String, texte: String, erreur: Boolean = true) = copy(mots = mots + (cle to MotPiece(texte, erreur)))

    /** Après un ⚡ : fait (les états relus sont posés sur les appareils), à confirmer, ou refusé. */
    fun apres(cle: String, jeton: String, r: ResultatAgir): EtatComposition = when (r) {
        is ResultatAgir.Fait -> copy(
            pieces = pieces.map { PiecesIgor.avecEtats(it, r.etats) },
            mots = mots + (cle to MotPiece(r.message ?: "Fait.")), aConfirmer = null,
        )
        is ResultatAgir.AConfirmer -> copy(mots = mots - cle, aConfirmer = Confirmation(cle, jeton, r.question))
        is ResultatAgir.Refus -> copy(mots = mots + (cle to MotPiece(r.texte, erreur = true)), aConfirmer = null)
    }

    fun annuleConfirmation() = aConfirmer?.let { copy(aConfirmer = null, mots = mots + (it.cle to MotPiece("Rien n'a été fait."))) } ?: this

    /** Une pièce remplacée (une autre météo). */
    fun remplace(p: PieceIgor) = copy(pieces = pieces.map { if (it.id == p.id) p else it }, mots = mots - p.id)

    /** Toucher un choix : unique, il remplace ; multiple, il bascule. */
    fun choisit(id: String, i: Int, multiple: Boolean): EtatComposition {
        val avant = choix[id].orEmpty()
        val apres = if (!multiple) setOf(i) else if (i in avant) avant - i else avant + i
        return copy(choix = choix + (id to apres))
    }

    fun valeur(id: String, champ: String, v: String) = copy(valeurs = valeurs + (id to (valeurs[id].orEmpty() + (champ to v))))

    /**
     * La réponse d'une question (unique : dès le toucher ; multiple : « Envoyer ») : le texte qui part, et la pièce figée.
     * null : rien de choisi, ou déjà répondu.
     */
    fun reponseQuestion(id: String): Pair<EtatComposition, String>? {
        if (id in repondu) return null
        val q = pieces.firstOrNull { it.id == id }?.contenu as? ContenuPiece.Question ?: return null
        val t = PiecesIgor.reponse(q, choix[id].orEmpty()) ?: return null
        return copy(repondu = repondu + id) to t
    }

    fun reponseFormulaire(id: String): Pair<EtatComposition, String>? {
        if (id in repondu) return null
        val f = pieces.firstOrNull { it.id == id }?.contenu as? ContenuPiece.Formulaire ?: return null
        return copy(repondu = repondu + id) to PiecesIgor.reponse(f, valeurs[id].orEmpty())
    }
}
