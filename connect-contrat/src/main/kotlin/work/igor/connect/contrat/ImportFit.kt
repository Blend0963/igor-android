package work.igor.connect.contrat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Locale

/*
 * Importer l'historique de Gadgetbridge (conception : atelier, architecture/2026-12-10-import-gadgetbridge.md).
 * Igor rejoue, un à un, les fichiers FIT bruts d'un export de Gadgetbridge : Connect les range comme des fichiers reçus
 * de la montre, et la suite est inchangée (lecture FIT, Disponible, relève, site).
 */

/**
 * Un fichier FIT à ranger comme s'il venait de la montre. Voyage en `QUOI_FICHIER` (voir [Canal]) : ce message en
 * en-tête, et les [taille] octets du fichier dans le descripteur ; Connect n'en lit jamais plus de [TAILLE_MAX].
 * [id] : un uuid, repris par l'[ImportEtat] de la réponse. [nom] : voir [nomDe]. [typeFit] : le type FIT annoncé par le
 * dossier de l'export (un de [TYPES]). Igor attend la réponse avant d'envoyer le fichier suivant.
 */
@Serializable @SerialName("importerFit")
data class ImporterFit(val id: String, val nom: String, val typeFit: Int, val taille: Long) : VersConnect {
    companion object {
        const val TYPE_ACTIVITE = 4
        const val TYPE_SUIVI = 32
        const val TYPE_SOMMEIL = 49
        val TYPES = setOf(TYPE_ACTIVITE, TYPE_SUIVI, TYPE_SOMMEIL)
        const val TAILLE_MAX = 10L * 1024 * 1024
        const val NOM_MAX = 64
        private const val PREFIXE = "gb-"
        private val NOM = Regex("gb-[a-z0-9][a-z0-9-]{0,${NOM_MAX - 4}}")

        /**
         * Le nom d'un fichier importé, tiré du seul dernier segment de son chemin : sans l'extension `.fit`, en
         * minuscules, tout ce qui n'est ni lettre ASCII ni chiffre devient un tiret, préfixé de `gb-` (jamais pris pour
         * une clé de la montre), [NOM_MAX] caractères au plus.
         */
        fun nomDe(segment: String): String {
            val sans = if (segment.lowercase(Locale.ROOT).endsWith(".fit")) segment.dropLast(4) else segment
            val propre = sans.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-')
                .take(NOM_MAX - PREFIXE.length).trimEnd('-')
            return PREFIXE + propre.ifEmpty { "fichier" }
        }

        /** Un nom que [nomDe] aurait pu donner : Connect refuse les autres. */
        fun nomValide(nom: String): Boolean = NOM.matches(nom)
    }
}

/** La réponse de Connect à un [ImporterFit] : rangé ([ok]), ou refusé pour une [raison] de [RaisonImport]. */
@Serializable @SerialName("importEtat")
data class ImportEtat(val id: String, val ok: Boolean, val raison: String? = null) : DeConnect

/** Les raisons d'un refus, liste fermée (une autre est lue comme [INVALIDE]). Aucune ne dit rien du contenu. */
object RaisonImport {
    const val NOM = "nom_refuse"
    const val TYPE = "type_refuse"
    const val TROP_GROS = "trop_gros"
    const val INVALIDE = "fichier_invalide"
    const val STOCKAGE = "stockage"
    /** Aucune montre appairée à Connect (jamais, ou plus depuis « Oublier la montre ») : rien n'est rangé. */
    const val NON_APPAIREE = "montre_non_appairee"
    val TOUTES = setOf(NOM, TYPE, TROP_GROS, INVALIDE, STOCKAGE, NON_APPAIREE)
}
