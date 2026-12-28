package work.igor.commun

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * « Retrouver mon téléphone » (Igor sur le PC, lot 1) : ce que le téléphone décide sans Android. La durée de la
 * sonnerie selon l'appareil et qui cherche, le mode de sonnerie dit au site, « Ne pas déranger » levé puis remis,
 * la recherche d'une position fraîche et sa réponse, les conditions montrées dans les réglages.
 */

/** Qui fait sonner : Igor (l'ordre « sonner » du site) ou la montre (« Trouver le téléphone »). */
enum class CauseSonnerie { IGOR, MONTRE }

/** Une seule sonnerie pour les deux : sa durée, son écran et ses mots. */
object SonnerieRegles {
    /** La tablette et l'autoradio : comme avant. */
    const val COURTE_MS = 20_000L
    /** Le téléphone qu'on cherche (la même durée que pour la montre, [work.igor.commun.montre.TrouverRegles.DUREE_MS]). */
    const val LONGUE_MS = 120_000L

    /** Un téléphone, par son rôle et sans vues imposées (un mur) : lui seul sonne longtemps et montre « Je l'ai ». */
    private fun telephone(role: String?, vues: Boolean): Boolean = role == DeviceRules.PHONE && !vues

    fun dureeMs(cause: CauseSonnerie, role: String?, vues: Boolean): Long = when (cause) {
        CauseSonnerie.MONTRE -> LONGUE_MS
        CauseSonnerie.IGOR -> if (telephone(role, vues)) LONGUE_MS else COURTE_MS
    }

    /** L'écran par-dessus le verrouillage (et le bouton de la notification, toujours là). */
    fun pleinEcran(cause: CauseSonnerie, role: String?, vues: Boolean): Boolean = cause == CauseSonnerie.MONTRE || telephone(role, vues)

    /** Le site ne suit que la sonnerie qu'il a demandée : lui seul est prévenu de sa fin. */
    fun ditLaFin(cause: CauseSonnerie?): Boolean = cause == CauseSonnerie.IGOR

    fun titre(cause: CauseSonnerie, pleinEcran: Boolean): String = when {
        cause == CauseSonnerie.MONTRE -> "Votre montre cherche le téléphone"
        pleinEcran -> "Igor fait sonner ce téléphone"
        else -> "Igor fait sonner cet appareil"
    }

    fun bouton(cause: CauseSonnerie, pleinEcran: Boolean): String = if (cause == CauseSonnerie.IGOR && pleinEcran) "Je l'ai" else "Arrêter"
}

/** Le mode de sonnerie du téléphone, dit au site dans son état (champ `ringer`). */
enum class ModeSonnerie(val wire: String) {
    NORMAL("normal"), VIBREUR("vibreur"), SILENCIEUX("silencieux");

    companion object {
        /** `AudioManager.getRingerMode` : 0 silencieux, 1 vibreur, 2 normal ; autre chose : inconnu. */
        fun deAndroid(mode: Int?): ModeSonnerie? = when (mode) { 0 -> SILENCIEUX; 1 -> VIBREUR; 2 -> NORMAL; else -> null }
    }
}

/** Le filtre « Ne pas déranger » d'Android (`NotificationManager.INTERRUPTION_FILTER_*`). */
enum class FiltreDnd(val android: Int) {
    TOUT(1), PRIORITE(2), RIEN(3), ALARMES(4);

    companion object { fun deAndroid(v: Int?): FiltreDnd? = entries.firstOrNull { it.android == v } }
}

/**
 * « Ne pas déranger » en silence total coupe même les alarmes, donc la sonnerie. Igor le lève le temps de sonner
 * (il pose « alarmes seulement », jamais « tout »), puis remet le filtre d'avant : seulement si la personne l'a voulu
 * dans les réglages et a donné l'accès dans Android.
 */
object NePasDerangerRegles {
    /** Android 15 et plus : une application ne change plus « Ne pas déranger » pour tout le téléphone (elle n'ajoute qu'une règle à elle). */
    const val ANDROID_FERME = 35

    /** Ce qu'Igor pose le temps de sonner. */
    val POSE = FiltreDnd.ALARMES

    fun possible(sdk: Int): Boolean = sdk < ANDROID_FERME

    /** [alarmesPermises] : en mode « priorité », les alarmes passent-elles ? */
    fun coupeLesAlarmes(filtre: FiltreDnd?, alarmesPermises: Boolean): Boolean = when (filtre) {
        FiltreDnd.RIEN -> true
        FiltreDnd.PRIORITE -> !alarmesPermises
        FiltreDnd.ALARMES, FiltreDnd.TOUT, null -> false
    }

    fun aLever(sdk: Int, voulu: Boolean, acces: Boolean, filtre: FiltreDnd?, alarmesPermises: Boolean): Boolean =
        possible(sdk) && voulu && acces && coupeLesAlarmes(filtre, alarmesPermises)

    /**
     * À l'arrêt (ou au redémarrage de l'application) : le filtre à remettre, ou null. [avant] : la valeur d'Android
     * gardée sur le disque ; [actuel] : le filtre du moment. Changé par la personne entre-temps : son choix reste.
     */
    fun aRemettre(avant: Int, actuel: FiltreDnd?): FiltreDnd? {
        if (actuel != POSE) return null
        return FiltreDnd.deAndroid(avant)?.takeIf { it == FiltreDnd.RIEN || it == FiltreDnd.PRIORITE }
    }
}

/**
 * La recherche d'une position fraîche pour l'action `position` : le GPS et le réseau sont écoutés ensemble. Une
 * position du GPS finit la recherche ; celle du réseau attend le GPS [PATIENCE_GPS_MS], puis suffit ; au bout de
 * [RECHERCHE_MS], on s'arrête (la dernière connue sera donnée, dite ancienne). Heures : celles du site.
 */
class RecherchePosition(private val debut: Long) {
    private var reseau: Fix? = null

    /** Une position reçue : celle qui finit la recherche, ou null (on attend encore). */
    fun recu(fix: Fix, gps: Boolean, maintenant: Long): Fix? {
        // Android redonne parfois une vieille position à l'abonnement : ce n'est pas une position fraîche.
        if (fix.at < debut - REUTILISE_MS) return null
        if (gps) return fix
        if (PositionPolicy.better(reseau, fix)) reseau = fix
        return echue(maintenant)
    }

    /** Le temps à attendre avant de regarder à nouveau : jusqu'à la fin de la patience du GPS, puis de la recherche. */
    fun attente(maintenant: Long): Long {
        val passe = maintenant - debut
        val borne = if (reseau != null && passe < PATIENCE_GPS_MS) PATIENCE_GPS_MS else RECHERCHE_MS
        return (borne - passe).coerceAtLeast(0)
    }

    /** La position du réseau, une fois la patience du GPS écoulée ; null : rien encore. */
    fun echue(maintenant: Long): Fix? = reseau?.takeIf { maintenant - debut >= PATIENCE_GPS_MS }

    fun finie(maintenant: Long): Boolean = maintenant - debut >= RECHERCHE_MS

    companion object {
        const val RECHERCHE_MS = 20_000L
        const val PATIENCE_GPS_MS = 8_000L
        /** Une position de moins de 5 s répond sans chercher (deux demandes de suite ne lancent pas deux recherches). */
        const val REUTILISE_MS = 5_000L
        /** Le délai laissé à l'action entière : la recherche, et de quoi répondre. */
        const val DELAI_ACTION_MS = RECHERCHE_MS + 3_000L

        fun suffit(connue: Fix?, maintenant: Long): Boolean = connue != null && maintenant - connue.at <= REUTILISE_MS && connue.at - maintenant <= REUTILISE_MS
    }
}

/** La réponse à l'action `position` : `{fraiche, lat, lon, accuracy, at}`, ou une erreur propre. */
object PositionDemandee {
    /** [fraiche] : trouvée par la recherche ; [derniere] : la dernière connue du téléphone. Hors des bornes du site : ignorée. */
    fun reponse(fraiche: Fix?, derniere: Fix?): ActionOutcome =
        fraiche?.let { resultat(it, true) } ?: derniere?.let { resultat(it, false) }
            ?: ActionOutcome.Err(ActionError.NotFound, "Aucune position connue sur ce téléphone.")

    private fun resultat(f: Fix, fraiche: Boolean): ActionOutcome? {
        if (PositionWire.body(f) == null) return null
        return ActionOutcome.Ok(JsonObject(linkedMapOf(
            "fraiche" to JsonPrimitive(fraiche), "lat" to JsonPrimitive(f.lat), "lon" to JsonPrimitive(f.lon),
            "accuracy" to JsonPrimitive(f.accuracy), "at" to JsonPrimitive(f.at),
        )))
    }

    /**
     * Pourquoi la position n'est pas donnée (null : elle peut l'être) : seulement un téléphone qui envoie déjà sa
     * position à Igor, parce que la personne l'a allumé et qu'Android l'a permis. La demande n'ouvre rien de plus.
     */
    fun refus(role: String?, envoyee: Boolean, autorisee: Boolean): String? = when {
        !DeviceRules.sendsOwnPosition(role) -> "Cet appareil n'envoie pas sa position."
        !envoyee -> "La position de ce téléphone n'est pas envoyée à Igor (réglage éteint)."
        !autorisee -> "Android n'a pas accordé la position à Igor."
        else -> null
    }
}

/** Ce que les réglages savent de « Retrouver ce téléphone ». */
data class EtatRetrouver(
    val connexion: Boolean,
    /** « Position » est allumée dans Igor. */
    val position: Boolean,
    /** Android a donné la position « Toujours » (ou n'a pas cette notion). */
    val toujours: Boolean,
    /** La personne veut qu'Igor lève « Ne pas déranger » le temps de sonner. */
    val dndVoulu: Boolean,
    /** L'accès « Ne pas déranger » est donné à Igor dans Android. */
    val dndAcces: Boolean,
    /** La version d'Android (`Build.VERSION.SDK_INT`). */
    val sdk: Int,
)

/** Une condition, son état ([ok] : rien à faire) et ce qu'il faut en savoir. */
data class ConditionRetrouver(val nom: String, val ok: Boolean, val dit: String)

object RetrouverConditions {
    const val TITRE = "Retrouver ce téléphone"
    const val EXPLICATION = "Depuis l'ordinateur, Igor le montre sur la carte et le fait sonner deux minutes, même en silencieux."
    const val LIMITE = "Éteint, sans réseau ou l'application arrêtée de force, il ne sonnera pas."

    /** Toujours trois, dans cet ordre : la connexion permanente, la position, « Ne pas déranger ». */
    fun de(e: EtatRetrouver): List<ConditionRetrouver> = listOf(
        ConditionRetrouver("Connexion permanente", e.connexion, if (e.connexion) "Allumée." else "Éteinte : rien n'arrive à ce téléphone, il ne sonnera pas."),
        ConditionRetrouver("Position", e.position && e.toujours, when {
            !e.position -> "Non envoyée : il sonnera, mais ne se verra pas sur la carte."
            !e.toujours -> "Autorisation « Toujours » à donner dans Android, sinon rien ne part l'application fermée."
            else -> "Envoyée, même l'application fermée."
        }),
        ConditionRetrouver("Ne pas déranger", NePasDerangerRegles.possible(e.sdk) && e.dndVoulu && e.dndAcces, when {
            !NePasDerangerRegles.possible(e.sdk) -> "Android 15 et plus ne laisse plus une application le lever : en silence total, ce téléphone ne sonnera pas."
            !e.dndVoulu -> "En silence total, ce téléphone ne sonnera pas. Allumé, Igor le lève le temps de sonner, puis le remet."
            !e.dndAcces -> "Accès « Ne pas déranger » à donner dans Android : touchez ici."
            else -> "Levé le temps de sonner, puis remis."
        }),
    )
}
