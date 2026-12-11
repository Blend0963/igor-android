package work.igor.telephone.montre

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.connect.contrat.AgpsEtat
import work.igor.connect.contrat.CheminAgps
import work.igor.connect.contrat.DonneesAgps
import work.igor.connect.contrat.EffacerAgps
import work.igor.connect.contrat.ResultatAgps

/*
 * Les données satellites (AGPS) dans l'application (conception : atelier, architecture/2026-12-11-montre-complete.md).
 * Comme Gadgetbridge : la montre demande un chemin, Igor Connect le note, l'utilisateur choisit ici un fichier qu'il a
 * lui-même téléchargé, et Connect le sert à la montre. Igor ne connaît aucune adresse de téléchargement et ne
 * télécharge rien.
 */

enum class EtatAgps { Aucun, AJour, ARemplacer, Refuse }

/** Une ligne de l'écran : un chemin demandé par la montre et le fichier en place. */
data class LigneAgps(
    val chemin: String,
    val etat: EtatAgps,
    /** L'âge des données en place (« il y a 2 jours »), null sans fichier. */
    val age: String?,
    /** La taille du fichier en place (« 60 Ko »), null sans fichier. */
    val taille: String?,
    /** Ce qu'il faut savoir : aucun fichier, à remplacer, ou pourquoi le dernier fichier a été refusé. */
    val phrase: String?,
    /** Ce que la montre a reçu à sa dernière demande, s'il y a lieu. */
    val resultat: String?,
    /** Quand la montre l'a demandé pour la dernière fois. */
    val demande: String?,
)

/** La logique pure de l'écran (essayée sur la JVM). */
object AgpsRegles {
    /** Au-delà, les données sont « à remplacer » (comme la limite des fichiers RxNetworks de Gadgetbridge). */
    const val VIEUX_MS = 7 * 24 * 3_600_000L
    const val AUCUN_CHEMIN = "La montre n'en a pas encore demandé."

    /** Les chemins valides, du plus récemment demandé au plus ancien, [AgpsEtat.MAX] au plus. */
    fun lignes(e: AgpsEtat?, maintenant: Long): List<LigneAgps> = (e?.chemins ?: emptyList())
        .filter { DonneesAgps.cheminValide(it.chemin) }
        .sortedByDescending { it.demande ?: 0L }
        .distinctBy { it.chemin }
        .take(AgpsEtat.MAX)
        .map { ligne(it, maintenant) }

    fun ligne(c: CheminAgps, maintenant: Long): LigneAgps {
        val etat = etat(c, maintenant)
        return LigneAgps(
            chemin = c.chemin,
            etat = etat,
            age = c.taille?.let { dateDe(c)?.let { d -> age(d, maintenant) } },
            taille = c.taille?.let(::taille),
            phrase = when (etat) {
                EtatAgps.Aucun -> "Aucun fichier en place."
                EtatAgps.ARemplacer -> "À remplacer : il a plus de 7 jours."
                EtatAgps.Refuse -> refus(c.refus)
                EtatAgps.AJour -> null
            },
            resultat = resultat(c, maintenant),
            demande = c.demande?.let { "demandé ${age(it, maintenant)}" },
        )
    }

    /** Un refus du dernier fichier envoyé l'emporte ; sinon l'âge du fichier en place. */
    fun etat(c: CheminAgps, maintenant: Long): EtatAgps = when {
        c.refus != null -> EtatAgps.Refuse
        c.taille == null -> EtatAgps.Aucun
        (dateDe(c)?.let { maintenant - it } ?: 0L) > VIEUX_MS -> EtatAgps.ARemplacer
        else -> EtatAgps.AJour
    }

    /** La date des données : celle que Connect a lue ou reçue, sinon sa réception. */
    private fun dateDe(c: CheminAgps): Long? = c.date ?: c.recu

    fun age(t: Long, maintenant: Long): String {
        val ms = (maintenant - t).coerceAtLeast(0)
        val heures = ms / 3_600_000L
        val jours = ms / (24 * 3_600_000L)
        return when {
            heures < 1 -> "il y a moins d'une heure"
            jours < 1 -> "il y a $heures h"
            jours == 1L -> "il y a 1 jour"
            else -> "il y a $jours jours"
        }
    }

    fun taille(o: Long): String = when {
        o < 1024 -> "$o octets"
        o < 1024 * 1024 -> "${(o + 512) / 1024} Ko"
        else -> "1 Mo"
    }

    fun refus(r: String?): String = when (r) {
        ResultatAgps.TROP_GROS -> "Fichier refusé : plus de 1 Mo."
        ResultatAgps.TROP_VIEUX -> "Fichier refusé : il a plus de 7 jours."
        ResultatAgps.DATE_FUTURE -> "Fichier refusé : il est daté dans le futur. Vérifiez l'heure du téléphone."
        ResultatAgps.FORMAT -> "Fichier refusé : ce n'est pas le format attendu pour ce chemin."
        ResultatAgps.INCONNU -> "Fichier refusé : la montre n'a pas demandé ce chemin."
        else -> "Fichier refusé."
    }

    /** Ce que la montre a reçu à sa dernière demande ; null s'il n'y a rien à en dire (pas de fichier, rien demandé). */
    fun resultat(c: CheminAgps, maintenant: Long): String? = when (c.resultat) {
        ResultatAgps.SERVI -> "Envoyé à la montre" + (c.servi?.let { " ${age(it, maintenant)}" } ?: "") + "."
        ResultatAgps.INCHANGE -> "La montre l'a déjà."
        ResultatAgps.TROP_VIEUX -> "Refusé à la montre : il avait plus de 7 jours."
        ResultatAgps.DATE_FUTURE -> "Refusé à la montre : daté dans le futur."
        ResultatAgps.FORMAT -> "Refusé à la montre : pas le format demandé."
        ResultatAgps.TROP_GROS -> "Refusé à la montre : plus de 1 Mo."
        ResultatAgps.INCONNU -> "Refusé à la montre : format inconnu pour ce chemin."
        else -> null
    }

    /** Avant tout envoi : un fichier vide ou de plus de 1 Mo ne part pas. */
    fun controleTaille(n: Long): String? = when {
        n <= 0 -> "Ce fichier est vide."
        n > DonneesAgps.TAILLE_MAX -> "Ce fichier dépasse 1 Mo : ce n'est pas un fichier de données satellites."
        else -> null
    }
}

/** L'état des données satellites tel que Connect le dit, et l'envoi d'un fichier choisi. */
object AgpsMontre {
    private val _etat = MutableStateFlow<AgpsEtat?>(null)
    val etat: StateFlow<AgpsEtat?> = _etat.asStateFlow()

    fun recu(e: AgpsEtat) { _etat.value = e }

    /** « Oublier la montre » : Connect a tout effacé. */
    fun oublie() { _etat.value = null }

    /**
     * Le fichier choisi par l'utilisateur ([uri], lecture seule) pour [chemin] : lu (1 Mo au plus), puis envoyé à
     * Connect, qui le vérifie et répond par un nouvel état. Rend null s'il est parti, sinon la phrase à montrer.
     */
    fun choisir(ctx: Context, chemin: String, uri: Uri): String? {
        if (!DonneesAgps.cheminValide(chemin)) return "Ce chemin n'est pas un chemin de données satellites."
        val octets = try {
            ctx.contentResolver.openInputStream(uri)?.use { lirePlafonne(it, DonneesAgps.TAILLE_MAX + 1) }
        } catch (_: Exception) {
            null
        } ?: return "Le fichier n'a pas pu être lu."
        AgpsRegles.controleTaille(octets.size.toLong())?.let { return it }
        val modifie = runCatching {
            ctx.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0).takeIf { it > 0 } else null
            }
        }.getOrNull()
        val parti = Montre.envoieAgps(DonneesAgps(chemin, octets.size.toLong(), modifie), octets)
        return if (parti) null else "Igor Connect ne répond pas : ouvrez-la une fois, puis recommencez."
    }

    /** Au plus [max] octets (readNBytes n'existe qu'à partir d'Android 13). */
    private fun lirePlafonne(entree: java.io.InputStream, max: Int): ByteArray {
        val tampon = ByteArray(max)
        var lu = 0
        while (lu < max) {
            val n = entree.read(tampon, lu, max - lu)
            if (n < 0) break
            lu += n
        }
        return tampon.copyOf(lu)
    }

    /** « Retirer » : Connect efface le fichier de ce chemin. */
    fun retirer(chemin: String) = Montre.ordre(EffacerAgps(chemin))
}
