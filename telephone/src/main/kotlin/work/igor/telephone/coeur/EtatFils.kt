package work.igor.telephone.coeur

import work.igor.commun.coeur.Etape
import work.igor.commun.coeur.EvenementFil
import work.igor.commun.coeur.FichierJoint
import work.igor.commun.coeur.Fichiers
import work.igor.commun.coeur.Fil
import work.igor.commun.coeur.FilResume
import work.igor.commun.coeur.ImageJointe
import work.igor.commun.coeur.Images
import work.igor.commun.coeur.MemoireFil
import work.igor.commun.coeur.MessageFil
import work.igor.commun.coeur.ModeFil
import work.igor.commun.coeur.Piece
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/*
 * Les fils dans l'application (croquis 70, écrans 10 à 17, version téléphone) : l'état pur de la liste et d'un fil
 * ouvert, lu par les écrans et les essais. Rien d'Android ici.
 */

enum class FiltreFils { TOUS, CODE }

sealed interface FeuilleFils {
    /** Créer : nom (facultatif), mémoire (« fil seul » par défaut), Igor Code (propriétaire seulement). */
    data class Creer(val titre: String, val memoire: MemoireFil, val code: Boolean) : FeuilleFils
    data class Menu(val id: String) : FeuilleFils
    /** « Me le rappeler » (croquis 205) : quand reprendre ce fil. */
    data class Rappel(val id: String) : FeuilleFils
    data class Renommer(val id: String, val texte: String) : FeuilleFils
    data class Supprimer(val id: String) : FeuilleFils
}

data class FilsEtat(
    val fils: List<FilResume>? = null,
    val probleme: String? = null,
    val recherche: String = "",
    val filtre: FiltreFils = FiltreFils.TOUS,
    val feuille: FeuilleFils? = null,
    val dit: String? = null,
    val occupe: Boolean = false,
) {
    fun creer() = copy(feuille = FeuilleFils.Creer("", MemoireFil.SEULE, false), dit = null)
    fun fil(id: String) = fils?.firstOrNull { it.id == id }

    /** Aujourd'hui, Cette semaine (7 jours), Plus anciens ; les plus récents d'abord. */
    fun groupes(maintenant: Long, zone: ZoneId): List<Pair<String, List<FilResume>>> {
        val l = (fils ?: emptyList()).filter { filtre == FiltreFils.TOUS || it.mode == ModeFil.CODE }.sortedByDescending { it.maj }
        val jour = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val g = l.groupBy {
            val d = Instant.ofEpochMilli(it.maj).atZone(zone).toLocalDate()
            when {
                !d.isBefore(jour) -> "Aujourd'hui"
                ChronoUnit.DAYS.between(d, jour) < 7 -> "Cette semaine"
                else -> "Plus anciens"
            }
        }
        return listOf("Aujourd'hui", "Cette semaine", "Plus anciens").mapNotNull { t -> g[t]?.let { t to it } }
    }
}

/** Ce qui part : le texte, les images et les pièces jointes (jamais gardées après l'envoi). */
class EnvoiFil(val texte: String, val images: List<ImageJointe>, val fichiers: List<FichierJoint> = emptyList(), val voix: Boolean = false) {
    override fun toString() = "EnvoiFil(${texte.length} caractères, ${images.size} images, ${fichiers.size} fichiers, voix=$voix)"
}

data class FilEtat(
    val id: String,
    val fil: Fil? = null,
    val probleme: String? = null,
    val saisie: String = "",
    val images: List<ImageJointe> = emptyList(),
    val fichiers: List<FichierJoint> = emptyList(),
    /** Le dernier envoi était une dictée vocale (transcription). */
    val voix: Boolean = false,
    val enCours: Boolean = false,
    /** Une dictée est écoutée ou transcrite (le bandeau de la dictée) ; Igor, lui, ne travaille pas. */
    val dicteeEnCours: Boolean = false,
    /** Les messages posés pendant qu'Igor répond ; envoyés l'un après l'autre, dès qu'il a fini. */
    val file: List<EnvoiFil> = emptyList(),
    val etapes: List<Etape> = emptyList(),
    val partiel: String = "",
    /** Ce qu'Igor fait en ce moment (« Je cherche… »), tant qu'il répond. */
    val etat: String? = null,
    /** Le dernier refus ou la panne, dit sous la conversation. */
    val erreur: String? = null,
    /** La réponse a été coupée : son texte est gardé, « Reprendre » est proposé. */
    val coupe: Boolean = false,
    val dit: String? = null,
    /** Augmente quand la saisie doit prendre la main (« Autre… » d'un sondage) : le champ demande le clavier. */
    val saisieDemandee: Int = 0,
    /** Le dernier texte envoyé, rendu à la saisie s'il n'est pas parti. */
    private val envoye: String = "",
) {
    fun tape(t: String) = copy(saisie = t.take(Images.TEXTE_MAX))

    fun ajoute(img: ImageJointe): FilEtat {
        val pb = Images.probleme(images + img)
        return if (pb != null) copy(dit = pb) else copy(images = images + img, dit = null)
    }

    fun retire(index: Int) = copy(images = images.filterIndexed { i, _ -> i != index })

    fun ajouteFichier(f: FichierJoint): FilEtat {
        val pb = Fichiers.probleme(fichiers + f)
        return if (pb != null) copy(dit = pb) else copy(fichiers = fichiers + f, dit = null)
    }

    fun retireFichier(index: Int) = copy(fichiers = fichiers.filterIndexed { i, _ -> i != index })

    /**
     * « Envoyer » : le message s'affiche tout de suite, la saisie se vide ; rien ne part s'il n'y a rien.
     * Pendant qu'Igor répond, le message part en file (montré en jeton, pas dans la conversation) ;
     * il sera posté et envoyé par `suivant` à la fin du tour — sauf après une panne : on ne tire pas
     * sur la file sans réseau, elle reste en place.
     */
    fun envoi(maintenant: Long): Pair<FilEtat, EnvoiFil?> {
        val q = Images.question(saisie, images, fichiers) ?: return this to null
        val envoi = EnvoiFil(q, images, fichiers, voix)
        val vide = copy(saisie = "", images = emptyList(), fichiers = emptyList(), voix = false, dit = null)
        if (enCours) return vide.copy(file = file + envoi) to null
        val f = fil ?: return this to null
        val pieces = images.mapIndexed { i, im -> Piece("image ${i + 1}", im.type) } + fichiers.map { Piece(it.nom, it.type) }
        val moi = MessageFil(true, q, maintenant, pieces = pieces, dictee = voix)
        return vide.copy(
            fil = f.copy(messages = f.messages + moi), enCours = true, envoye = saisie,
            etapes = emptyList(), etat = null, partiel = "", erreur = null, coupe = false,
        ) to envoi
    }

    /** Le tour est fini (ou Igor a été arrêté) : le premier message de la file s'affiche et part. */
    fun suivant(maintenant: Long): Pair<FilEtat, EnvoiFil?> {
        val prochain = file.firstOrNull() ?: return this to null
        val f = fil ?: return this to null
        val pieces = prochain.images.mapIndexed { i, im -> Piece("image ${i + 1}", im.type) } + prochain.fichiers.map { Piece(it.nom, it.type) }
        val moi = MessageFil(true, prochain.texte, maintenant, pieces = pieces, dictee = prochain.voix)
        return copy(
            fil = f.copy(messages = f.messages + moi), file = file.drop(1), enCours = true,
            etapes = emptyList(), etat = null, partiel = "", erreur = null, coupe = false, dit = null,
        ) to prochain
    }

    /** Retire un message de la file avant son tour. */
    fun retireFile(index: Int) = copy(file = file.filterIndexed { i, _ -> i != index })

    /**
     * La réponse à un sondage (croquis 77) : un message ordinaire de la personne, envoyé tout de suite, sans images ;
     * ce qui était en cours d'écriture reste dans la saisie.
     */
    fun repond(texte: String, maintenant: Long): Pair<FilEtat, EnvoiFil?> {
        val (suite, quoi) = copy(saisie = texte, images = emptyList(), fichiers = emptyList()).envoi(maintenant)
        quoi ?: return this to null
        return suite.copy(saisie = saisie, images = images) to quoi
    }

    /**
     * La dictée est finie (demande 13) : le texte s'ajoute à ce qui est déjà écrit, après une espace ; il n'est jamais
     * envoyé tout seul. Rien entendu : la saisie ne change pas.
     */
    fun dicte(texte: String): FilEtat {
        val t = texte.trim()
        if (t.isEmpty()) return copy(dicteeEnCours = false)
        val tout = if (saisie.isBlank()) t else saisie.trimEnd() + " " + t
        return copy(saisie = tout.take(Images.TEXTE_MAX), voix = true, dicteeEnCours = false)
    }

    /** « Autre… » d'un sondage : « question : » dans la saisie, rien ne part. */
    fun preRemplit(texte: String) = copy(saisie = texte.take(Images.TEXTE_MAX), saisieDemandee = saisieDemandee + 1)

    fun recoit(e: EvenementFil, maintenant: Long = 0): FilEtat = when (e) {
        is EvenementFil.Etape -> copy(etapes = (etapes + Etape(e.outil, e.resume)).takeLast(30))
        is EvenementFil.Texte -> copy(partiel = (partiel + e.morceau).take(200_000))
        is EvenementFil.Fin -> termine(e.texte.ifEmpty { partiel }, maintenant, e.composition).copy(coupe = false)
        is EvenementFil.Erreur -> panne(e.message, maintenant)
        is EvenementFil.Titre -> copy(fil = fil?.copy(titre = e.titre))
        is EvenementFil.Etat -> copy(etat = e.texte)
    }

    /** Le réseau est tombé, ou le site a refusé : rien n'est perdu. */
    fun panne(message: String, maintenant: Long = 0): FilEtat {
        if (partiel.isNotEmpty()) return termine(partiel, maintenant).copy(erreur = message, coupe = true)
        val f = fil
        // Rien d'écrit : le message n'est pas parti ; il revient dans la saisie.
        val sans = if (f != null && f.messages.lastOrNull()?.deMoi == true) f.copy(messages = f.messages.dropLast(1)) else f
        return copy(fil = sans, enCours = false, etapes = emptyList(), etat = null, erreur = message, saisie = envoye.ifEmpty { saisie })
    }

    /** « Arrêter » : ce qui est écrit reste. */
    fun arrete(maintenant: Long) = if (partiel.isNotEmpty()) termine(partiel, maintenant).copy(coupe = true) else copy(enCours = false, etapes = emptyList(), etat = null)

    private fun termine(texte: String, maintenant: Long, composition: work.igor.commun.coeur.Composition? = null): FilEtat {
        val f = fil ?: return copy(enCours = false)
        val m = MessageFil(false, texte, maintenant, etapes, composition = composition)
        return copy(fil = f.copy(messages = f.messages + m), enCours = false, partiel = "", etapes = emptyList(), etat = null, envoye = "")
    }

    override fun toString() = "FilEtat($id, ${fil?.messages?.size ?: 0} messages, saisie=${saisie.length}, images=${images.size}, fichiers=${fichiers.size}, enCours=$enCours)"
}
