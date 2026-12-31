package work.igor.commun.voiture

import java.time.ZoneId

/** Ce que la personne met dans le dossier ; le numéro de série est éteint tant qu'on ne l'allume pas. */
data class OptionsDossier(
    val codes: Boolean = true, val moments: Boolean = true, val courbes: Boolean = true,
    val sante: Boolean = true, val entretiens: Boolean = true, val serie: Boolean = false,
)

data class MesureLue(val mesure: MesureObd, val valeur: Double)

/** Un code et ce qui l'entourait. [source] dit d'où viennent les [mesures] ; [autour] : trente secondes avant et après. */
data class CodeDossier(val code: String, val description: String, val etat: String, val a: Long, val mesures: List<MesureLue>, val source: String?, val autour: ReleveVoiture?)

/** Les mesures d'un trajet : son heure, et rien du lieu. */
data class TrajetDossier(val debut: Long, val fin: Long, val parts: List<ReleveVoiture>)

/**
 * Le dossier pour le garage (croquis 245, C), avant toute mise en page : seulement ce qui y figurera. Un trajet n'y entre
 * que par ses heures et ses mesures : ni adresse, ni position, ni nom de lieu ou de personne ne passe par ici.
 */
data class DossierGarage(
    val vehicule: String?, val km: Double?, val a: Long, val zone: ZoneId, val serie: String?,
    /** null : l'option est éteinte. */
    val codes: List<CodeDossier>?, val voyant: Boolean?, val moments: List<MomentVoiture>,
    val controles: List<ControleAntipollution>, val luLe: Long?, val effacement: String?,
    /** Les trajets dessinés dans le PDF. */
    val courbes: List<TrajetDossier>,
    /** Les trajets des feuilles de mesures : les mêmes, et ceux où un code est apparu. */
    val mesures: List<TrajetDossier>,
    val tendances: List<Tendance>, val echeances: List<EcheanceVoiture>,
) {
    companion object {
        const val TRAJETS = 3
        /** Au-delà, un code reste dans la table, sans ses mesures. */
        const val CODES_DETAILLES = 5
        private const val PRES_MS = 60_000L

        /** Les trajets où sont apparus les derniers codes : leurs relevés sont à lire pour montrer la minute autour. */
        fun trajetsDesCodes(s: SanteVoiture): List<String> = s.codes.distinctBy { it.vu.code }.take(CODES_DETAILLES).mapNotNull { it.trajet }.distinct()

        /** [derniers] : les identifiants des trajets relevés, du plus récent ; [releves] : tout ce qui a été lu. */
        fun prepare(s: SanteVoiture, derniers: List<String>, releves: Map<String, ReleveTrajet>, o: OptionsDossier, maintenant: Long, zone: ZoneId): DossierGarage {
            fun trajet(id: String) = releves[id]?.takeIf { it.parts.isNotEmpty() }?.let { TrajetDossier(it.debut, it.fin, it.parts.map { p -> p.copy(codes = emptyList(), serie = null) }) }
            val courbes = if (o.courbes) derniers.mapNotNull(::trajet).sortedByDescending { it.debut }.take(TRAJETS) else emptyList()
            val desCodes = if (o.codes) trajetsDesCodes(s).mapNotNull(::trajet) else emptyList()
            return DossierGarage(
                s.vehicule, s.km, maintenant, zone, s.serie.takeIf { o.serie },
                if (o.codes) codes(s, releves, zone) else null, s.diag?.voyant.takeIf { o.codes }, if (o.moments) s.moments else emptyList(),
                s.diag?.controles.orEmpty(), s.diag?.a, MotsSante.effacement(s, zone),
                courbes, (courbes + desCodes).distinctBy { it.debut }.sortedByDescending { it.debut },
                if (o.sante) s.tendances else emptyList(), if (o.entretiens) s.echeances else emptyList(),
            )
        }

        private fun codes(s: SanteVoiture, releves: Map<String, ReleveTrajet>, zone: ZoneId): List<CodeDossier> {
            val vus = s.codes.distinctBy { it.vu.code }
            val presents = s.diag?.codes.orEmpty()
            val l = vus.mapIndexed { i, c ->
                val ici = presents.firstOrNull { it.code == c.vu.code }
                val etat = when {
                    ici != null -> etat(ici.attente)
                    s.diag != null && s.diag.a > c.vu.a -> "plus présent"
                    else -> etat(c.vu.attente)
                }
                val parts = if (i < CODES_DETAILLES) c.trajet?.let { releves[it] }?.parts.orEmpty() else emptyList()
                val part = parts.firstOrNull { c.vu.a in it.debut - PRES_MS..it.debut + it.n * ReleveVoiture.PAS_MS + PRES_MS }
                val figee = c.vu.figee.mapNotNull { (p, v) -> MesuresObd.de(p)?.let { MesureLue(it, v) } }.sortedBy { MesuresObd.TOUTES.indexOf(it.mesure) }
                val (mesures, source) = if (figee.isNotEmpty()) figee to "Trame figée du calculateur" else part?.let { pres(it, c.vu.a, zone) } ?: (emptyList<MesureLue>() to null)
                CodeDossier(c.vu.code, c.vu.description, etat, c.vu.a, mesures, source, part?.tranche(c.vu.a, 30_000)?.copy(codes = emptyList(), serie = null)?.takeIf { it.n > 1 })
            }
            // Un code lu mais dont l'apparition n'a pas été vue : daté de la lecture.
            return presents.filter { p -> vus.none { it.vu.code == p.code } }.map { CodeDossier(it.code, it.description, etat(it.attente), s.diag!!.a, emptyList(), null, null) } + l
        }
        private fun etat(attente: Boolean) = if (attente) "en attente" else "enregistré"

        /** La ligne du relevé la plus proche de [a] ; une mesure lente y prend sa dernière lecture, à dix secondes près. */
        private fun pres(p: ReleveVoiture, a: Long, zone: ZoneId): Pair<List<MesureLue>, String>? {
            val i = Math.round((a - p.debut).toDouble() / ReleveVoiture.PAS_MS).coerceIn(0, p.n - 1L).toInt()
            val l = MesuresObd.TOUTES.mapNotNull { m ->
                val c = p.colonnes[m.pid] ?: return@mapNotNull null
                (0..10).firstNotNullOfOrNull { d -> c.getOrNull(i - d) ?: c.getOrNull(i + d) }?.let { MesureLue(m, it) }
            }
            if (l.isEmpty()) return null
            val h = java.time.Instant.ofEpochMilli(p.debut + i * ReleveVoiture.PAS_MS).atZone(zone).toLocalTime().withNano(0)
            return l to "Relevé de l'autoradio, au plus proche de %02d:%02d:%02d".format(h.hour, h.minute, h.second)
        }

        /** « dossier-garage-2026-12-31.pdf » : la date, rien d'autre. */
        fun fichier(a: Long, zone: ZoneId, extension: String): String = "${if (extension == "pdf") "dossier-garage" else "mesures-voiture"}-${java.time.Instant.ofEpochMilli(a).atZone(zone).toLocalDate()}.$extension"
    }
}
