package work.igor.commun.montre

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.commun.explorer.LieuGarde
import work.igor.connect.contrat.AgendaMontre
import work.igor.connect.contrat.AlarmeMontre
import work.igor.connect.contrat.EnvoiMontreEtat
import work.igor.connect.contrat.EvenementMontre
import work.igor.connect.contrat.FonctionsMontre
import work.igor.connect.contrat.PointMontre
import work.igor.connect.contrat.QuoiEnvoi
import work.igor.connect.contrat.RaisonParcours
import work.igor.connect.contrat.SonAlarme

/*
 * montre-fin § 4, côté application : points sur la montre, alarmes, agenda, position du téléphone, profil. Tout est
 * gardé sur le téléphone (préférences « montre ») ; rien de ceci ne part au site d'Igor. Le profil en particulier
 * (âge, taille, poids, sexe, objectifs) ne quitte jamais le téléphone : son envoi à la montre est éteint
 * (FonctionsMontre.PROFIL_VERS_MONTRE).
 */

/** Le profil, gardé sur le téléphone seulement. Unités : toujours métriques (cm, kg). */
@Serializable
data class ProfilMontre(
    val age: Int? = null,
    val tailleCm: Int? = null,
    val poidsKg: Double? = null,
    /** "femme" ou "homme" ; null : non dit. */
    val sexe: String? = null,
    val objectifPas: Int? = null,
    val objectifEtages: Int? = null,
    /** Minutes d'activité intense par semaine. */
    val objectifMinutesIntenses: Int? = null,
    val objectifSommeilMin: Int? = null,
) {
    companion object {
        val SEXES = setOf("femme", "homme")
        val AGES = 5..120
        val TAILLES = 50..250
        val POIDS = 20.0..300.0
        val PAS = 1_000..50_000
        val ETAGES = 1..200
        val MINUTES_INTENSES = 10..2_000
        val SOMMEIL = 240..720
    }
}

/** Les réglages des fonctions de montre-fin, gardés sur le téléphone. */
@Serializable
data class ReglagesFonctions(
    /** L'agenda d'Igor (7 prochains jours) donné à la montre quand elle le demande. */
    val agenda: Boolean = true,
    /** La dernière position connue du téléphone, donnée à la montre quand elle la demande. Éteinte par défaut. */
    val position: Boolean = false,
    /** La maison parmi les points envoyés. */
    val maison: Boolean = true,
    /** Les lieux gardés choisis (identifiants d'igor-geo). */
    val lieux: List<String> = emptyList(),
    /** Les alarmes telles qu'envoyées la dernière fois (la montre ne les rend pas : c'est la liste gardée ici). */
    val alarmes: List<AlarmeMontre> = emptyList(),
    val profil: ProfilMontre = ProfilMontre(),
)

/** Où en est une fonction pour la montre connue (diagnostic). */
enum class Annonce {
    /** La montre annonce la capacité. */
    OUI,
    /** La montre ne l'annonce pas : rien n'est envoyé. */
    NON,
    /** Pas encore de diagnostic : on ne sait pas. */
    INCONNUE,
}

object FonctionsTelephone {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = false }
    private const val ID_MAX = 200

    fun json(r: ReglagesFonctions): String = json.encodeToString(ReglagesFonctions.serializer(), borne(r))

    /** Relit les réglages gardés ; illisibles : les réglages par défaut. Toujours bornés. */
    fun lis(s: String?): ReglagesFonctions =
        s?.let { runCatching { json.decodeFromString(ReglagesFonctions.serializer(), it) }.getOrNull() }?.let(::borne) ?: ReglagesFonctions()

    fun borne(r: ReglagesFonctions): ReglagesFonctions = r.copy(
        lieux = r.lieux.filter { it.isNotBlank() && it.length <= ID_MAX }.distinct().take(FonctionsMontre.POINTS_MAX),
        alarmes = r.alarmes.filter { it.heure in 0..23 && it.minute in 0..59 }.take(FonctionsMontre.ALARMES_MAX).map {
            it.copy(jours = it.jours and 0x7F, son = if (it.son in SonAlarme.TOUS) it.son else SonAlarme.SONNE_ET_VIBRE)
        },
        profil = borne(r.profil),
    )

    fun borne(p: ProfilMontre): ProfilMontre = ProfilMontre(
        age = p.age?.takeIf { it in ProfilMontre.AGES },
        tailleCm = p.tailleCm?.takeIf { it in ProfilMontre.TAILLES },
        poidsKg = p.poidsKg?.takeIf { it.isFinite() && it in ProfilMontre.POIDS },
        sexe = p.sexe?.takeIf { it in ProfilMontre.SEXES },
        objectifPas = p.objectifPas?.takeIf { it in ProfilMontre.PAS },
        objectifEtages = p.objectifEtages?.takeIf { it in ProfilMontre.ETAGES },
        objectifMinutesIntenses = p.objectifMinutesIntenses?.takeIf { it in ProfilMontre.MINUTES_INTENSES },
        objectifSommeilMin = p.objectifSommeilMin?.takeIf { it in ProfilMontre.SOMMEIL },
    )

    /** La fonction est-elle annoncée par la montre ? [capacites] : celles du dernier diagnostic (null : aucun). */
    fun annonce(capacites: List<String>?, fonction: (Collection<String>) -> Boolean): Annonce = when {
        capacites == null -> Annonce.INCONNUE
        fonction(capacites) -> Annonce.OUI
        else -> Annonce.NON
    }

    /**
     * Faut-il lire l'agenda au site d'Igor pour la montre ? Jamais réglage éteint. Sinon, sur une demande de la montre
     * ([demandee]), ou si son dernier diagnostic annonce `CALENDAR` ; sans diagnostic, non (rien n'est lu pour rien).
     */
    fun lireAgenda(reglage: Boolean, capacites: List<String>?, demandee: Boolean): Boolean =
        reglage && (demandee || annonce(capacites, FonctionsMontre::agenda) == Annonce.OUI)

    /**
     * L'agenda pour la montre : les occurrences qui ne sont pas finies à [maintenant] et commencent dans les
     * [FonctionsMontre.AGENDA_JOURS] jours, dans l'ordre, [FonctionsMontre.AGENDA_MAX] au plus. Ni notes ni calendrier.
     */
    fun agenda(occurrences: List<OccurrenceAgenda>, maintenant: Long): AgendaMontre {
        val limite = maintenant + FonctionsMontre.AGENDA_JOURS * 86_400_000L
        val l = occurrences.asSequence()
            .filter { it.fin >= maintenant && it.debut < limite && it.fin >= it.debut }
            .sortedBy { it.debut }
            .take(FonctionsMontre.AGENDA_MAX)
            .map { EvenementMontre(it.titre.take(FonctionsMontre.TITRE_MAX), it.debut, it.fin, it.journee, it.lieu?.take(FonctionsMontre.LIEU_MAX)) }
            .toList()
        return AgendaMontre(maintenant, l)
    }

    /**
     * Les points pour la montre : la maison d'abord (si voulue), puis les lieux gardés choisis, dans l'ordre du réglage,
     * [FonctionsMontre.POINTS_MAX] au plus. Un lieu choisi qui n'existe plus est laissé de côté.
     */
    fun points(r: ReglagesFonctions, maison: LieuGarde?, lieux: List<LieuGarde>): List<PointMontre> {
        val parId = lieux.associateBy { it.id }
        val l = buildList {
            if (r.maison && maison != null) add(maison.copy(nom = maison.nom.ifBlank { "Maison" }))
            r.lieux.forEach { id -> parId[id]?.takeIf { it.id != maison?.id }?.let(::add) }
        }
        return l.take(FonctionsMontre.POINTS_MAX).map { PointMontre(it.nom.ifBlank { "Point" }, it.position.lat, it.position.lon) }
    }

    /** Ce que l'écran dit d'un envoi à la montre. */
    fun phrase(e: EnvoiMontreEtat): String {
        val quoi = when (e.quoi) { QuoiEnvoi.POINTS -> "Points"; QuoiEnvoi.ALARMES -> "Alarmes"; else -> "Trouver la montre" }
        if (e.reussi) return when (e.quoi) {
            QuoiEnvoi.POINTS -> "Points envoyés à la montre."
            QuoiEnvoi.ALARMES -> "Alarmes envoyées à la montre."
            else -> "La montre a répondu."
        }
        return "$quoi : " + when (e.raison) {
            RaisonParcours.MONTRE_ABSENTE -> "la montre n'est pas connectée."
            RaisonParcours.NON_PRIS -> "la montre ne l'annonce pas."
            RaisonParcours.OCCUPE -> "un autre envoi est en cours, réessayez ensuite."
            RaisonParcours.COUPURE -> "la liaison s'est coupée."
            RaisonParcours.MONTRE_REFUSE -> "la montre a refusé."
            else -> "rien à envoyer, ou fichier refusé."
        }
    }
}
