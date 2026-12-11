package work.igor.connect.contrat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Ce que l'audit de compatibilité a laissé (atelier, architecture/2026-12-11-montre-fin.md, § 4) : points sur la montre,
 * trouver la montre, alarmes, profil, agenda à la demande, position du téléphone. Des messages facultatifs, ajoutés au
 * contrat sans rien renuméroter : une version d'avant les ignore (type inconnu → null).
 *
 * Les faits du protocole viennent de Gadgetbridge (lecture du code, commit 00d8747) : aucun code n'en est copié ici.
 * Rien n'a été essayé sur la vraie montre : chaque fonction attend la capacité que la montre annonce ([FonctionsMontre]).
 */

/** Ce qu'une fonction attend de la montre : les noms des capacités annoncées (`Diagnostic.capacites`). */
object FonctionsMontre {
    /** Les points (fichier FIT Locations) : 50 au plus par envoi. */
    const val POINTS_MAX = 50
    /** Le nom d'un point : 32 octets UTF-8 au plus (la limite que Gadgetbridge impose). */
    const val NOM_POINT_OCTETS = 32
    /** Les alarmes : 10 au plus (le nombre que Gadgetbridge donne aux montres Garmin sans réglages en direct). */
    const val ALARMES_MAX = 10
    /** L'agenda donné à la montre : les 7 prochains jours (choix de la conception). */
    const val AGENDA_JOURS = 7
    const val AGENDA_MAX = 100
    const val TITRE_MAX = 100
    const val LIEU_MAX = 100

    /**
     * L'envoi du profil (âge, taille, poids, sexe, unités) à la montre : éteint. Gadgetbridge n'envoie le profil
     * (`user_profile` dans un fichier de réglages) qu'à titre d'essai, et seulement les heures de coucher et de lever :
     * rien ne dit que la montre prend le reste. Le profil reste sur le téléphone tant qu'un essai ne l'a pas montré.
     */
    const val PROFIL_VERS_MONTRE = false

    /** Gadgetbridge : `WAYPOINT_TRANSFER` ou `EXPLORE_SYNC` (supportsSendWaypoint). */
    fun points(c: Collection<String>): Boolean = "WAYPOINT_TRANSFER" in c || "EXPLORE_SYNC" in c

    /** Gadgetbridge : `FIND_MY_WATCH` (supportsFindDevice). */
    fun trouver(c: Collection<String>): Boolean = "FIND_MY_WATCH" in c

    /** La capacité `CALENDAR` (Gadgetbridge répond à la demande sans la regarder ; Igor l'attend). */
    fun agenda(c: Collection<String>): Boolean = "CALENDAR" in c

    /** Les capacités `LOCATION_UPDATE` ou `LOCATION_UPDATE_PROVIDER` (Gadgetbridge répond sans les regarder ; Igor les attend). */
    fun position(c: Collection<String>): Boolean = "LOCATION_UPDATE" in c || "LOCATION_UPDATE_PROVIDER" in c

    /**
     * Gadgetbridge : 10 alarmes par un fichier de réglages, seulement si la montre n'annonce pas `REALTIME_SETTINGS`
     * (une montre qui l'annonce règle ses alarmes autrement : 0 alarme). Sans capacités connues : non.
     */
    fun alarmes(c: Collection<String>): Boolean = c.isNotEmpty() && "REALTIME_SETTINGS" !in c
}

// ---------- D'Igor vers Connect ----------

/** Un point pour la montre : [nom] court, position en degrés, [alt] en mètres (facultative). */
@Serializable
data class PointMontre(val nom: String, val lat: Double, val lon: Double, val alt: Double? = null)

/**
 * Mettre ces points sur la montre (la maison et les lieux choisis, [FonctionsMontre.POINTS_MAX] au plus), en un fichier
 * FIT Locations. [id] : un uuid, que reprend l'[EnvoiMontreEtat] de la réponse ([QuoiEnvoi.POINTS]).
 */
@Serializable @SerialName("pointsMontre")
data class EnvoyerPoints(val id: String, val points: List<PointMontre>) : VersConnect

/** Faire sonner (et vibrer) la montre, ou l'arrêter. Réponse : [EnvoiMontreEtat] ([QuoiEnvoi.TROUVER]). */
@Serializable @SerialName("trouverMontre")
data class ChercherMontre(val id: String, val actif: Boolean) : VersConnect

/** Le signal d'une alarme : une de [SonAlarme.TOUS]. */
object SonAlarme {
    const val SONNE = "sonne"
    const val VIBRE = "vibre"
    const val SONNE_ET_VIBRE = "sonne_et_vibre"
    val TOUS = setOf(SONNE, VIBRE, SONNE_ET_VIBRE)
}

/**
 * Une alarme : [heure] 0 à 23, [minute] 0 à 59, [jours] : lundi = 1, mardi = 2… dimanche = 64 (0 : une seule fois),
 * [son] : une de [SonAlarme].
 */
@Serializable
data class AlarmeMontre(
    val heure: Int,
    val minute: Int,
    val active: Boolean = true,
    val jours: Int = 0,
    val son: String = SonAlarme.SONNE_ET_VIBRE,
)

/**
 * Régler les alarmes de la montre (toutes à la fois : la liste envoyée remplace celle de la montre, comme chez
 * Gadgetbridge), [FonctionsMontre.ALARMES_MAX] au plus, une au moins. Réponse : [EnvoiMontreEtat] ([QuoiEnvoi.ALARMES]).
 */
@Serializable @SerialName("alarmesMontre")
data class EnvoyerAlarmes(val id: String, val alarmes: List<AlarmeMontre>) : VersConnect

/** Un événement de l'agenda d'Igor : heures en ms ; une [journee] va de minuit à minuit (heure du téléphone). */
@Serializable
data class EvenementMontre(val titre: String, val debut: Long, val fin: Long, val journee: Boolean = false, val lieu: String? = null)

/**
 * L'agenda d'Igor pour la montre (les [FonctionsMontre.AGENDA_JOURS] prochains jours), lu par l'application sur le site
 * (`/site/app/agenda/evenements`). Connect le garde en mémoire seulement et répond lui-même aux demandes de la montre.
 * Une liste vide : rien à montrer (réglage éteint). [t] : l'heure de la lecture (ms).
 */
@Serializable @SerialName("agendaMontre")
data class AgendaMontre(val t: Long, val evenements: List<EvenementMontre> = emptyList()) : VersConnect

/**
 * La dernière position connue du téléphone, donnée quand la montre la demande (et que le réglage le permet). Gardée en
 * mémoire par Connect, jamais écrite ni notée. [t] : l'heure de la position (ms), [alt] en m, [precision] en m.
 */
@Serializable @SerialName("positionTelephone")
data class PositionTelephone(val t: Long, val lat: Double, val lon: Double, val alt: Double? = null, val precision: Double? = null) : VersConnect

/** Oublier la position gardée (réglage éteint) : la montre n'en reçoit plus. */
@Serializable @SerialName("oublierPosition")
data object OublierPosition : VersConnect

// ---------- De Connect vers Igor ----------

/** Ce qu'un [EnvoiMontreEtat] concerne. */
object QuoiEnvoi {
    const val POINTS = "points"
    const val ALARMES = "alarmes"
    const val TROUVER = "trouver"
    val TOUS = setOf(POINTS, ALARMES, TROUVER)
}

/** La fin d'un envoi à la montre : [reussi], sinon une [raison] de [RaisonParcours] (« non_pris_en_charge »…). */
@Serializable @SerialName("envoiMontre")
data class EnvoiMontreEtat(val id: String, val quoi: String, val reussi: Boolean, val raison: String? = null) : DeConnect

/** Les bornes des messages de ce fichier (appelées par [Wire]). */
internal object BornesMontreFin {
    private val UUID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
    private val INVISIBLES = Regex("[\\p{Cc}\\p{Cf}\\u2028\\u2029]")
    /** Une heure plausible (jusqu'en 2100), en ms. */
    private const val T_MAX = 4_102_444_800_000L

    fun positionValide(lat: Double, lon: Double) = lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0

    /** Un texte d'une ligne, sans invisible, [max] caractères au plus ; null s'il est vide. */
    fun texte(s: String?, max: Int): String? {
        if (s == null) return null
        val n = s.replace(INVISIBLES, " ").replace(Regex("\\s+"), " ").trim()
        val cp = n.codePoints().limit(max.toLong()).toArray()
        return String(cp, 0, cp.size).trim().ifEmpty { null }
    }

    /** Le nom d'un point : une ligne, [FonctionsMontre.NOM_POINT_OCTETS] octets UTF-8 au plus, sans couper un caractère. */
    fun nomPoint(s: String): String {
        var n = texte(s, FonctionsMontre.NOM_POINT_OCTETS) ?: "Point"
        while (n.toByteArray(Charsets.UTF_8).size > FonctionsMontre.NOM_POINT_OCTETS) {
            val cp = n.codePoints().toArray()
            n = String(cp, 0, cp.size - 1)
        }
        return n.trim().ifEmpty { "Point" }
    }

    fun borne(m: VersConnect): VersConnect? = when (m) {
        is EnvoyerPoints -> if (!UUID.matches(m.id)) null else m.copy(
            points = m.points.filter { positionValide(it.lat, it.lon) }.take(FonctionsMontre.POINTS_MAX).map {
                it.copy(nom = nomPoint(it.nom), alt = it.alt?.takeIf { a -> a.isFinite() }?.coerceIn(-500.0, 9_000.0))
            },
        )
        is ChercherMontre -> if (!UUID.matches(m.id)) null else m
        is EnvoyerAlarmes -> if (!UUID.matches(m.id)) null else m.copy(
            alarmes = m.alarmes.filter { it.heure in 0..23 && it.minute in 0..59 }.take(FonctionsMontre.ALARMES_MAX).map {
                it.copy(jours = it.jours and 0x7F, son = if (it.son in SonAlarme.TOUS) it.son else SonAlarme.SONNE_ET_VIBRE)
            },
        )
        is AgendaMontre -> m.copy(
            t = m.t.coerceIn(0L, T_MAX),
            evenements = m.evenements.filter { it.debut in 0L..T_MAX && it.fin in it.debut..T_MAX }.take(FonctionsMontre.AGENDA_MAX).mapNotNull { e ->
                texte(e.titre, FonctionsMontre.TITRE_MAX)?.let { e.copy(titre = it, lieu = texte(e.lieu, FonctionsMontre.LIEU_MAX)) }
            },
        )
        is PositionTelephone -> if (!positionValide(m.lat, m.lon) || m.t !in 0L..T_MAX) null else m.copy(
            alt = m.alt?.takeIf { it.isFinite() }?.coerceIn(-500.0, 9_000.0),
            precision = m.precision?.takeIf { it.isFinite() && it >= 0 },
        )
        else -> m
    }

    fun borneDe(m: DeConnect): DeConnect? = when (m) {
        is EnvoiMontreEtat -> if (!UUID.matches(m.id) || m.quoi !in QuoiEnvoi.TOUS) null
            else m.copy(raison = m.raison?.let { if (it in RaisonParcours.TOUTES) it else RaisonParcours.INVALIDE })
        else -> m
    }
}
