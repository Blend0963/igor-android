package work.igor.voiture.igor

import work.igor.voiture.CodeDefaut
import work.igor.voiture.Trajet
import java.time.Instant
import java.time.ZoneId

/**
 * Ce qu'Igor regarde, à chaque tour (une fois par seconde) : des copies d'états, rien d'Android. L'hôte la remplit à
 * partir de l'état de la voiture, du guidage, du téléphone et de l'heure.
 */
data class EntreeIgor(
    val maintenant: Long,
    /** L'heure locale, en minutes depuis minuit (le silence de nuit). */
    val minuteDuJour: Int,
    /** Le jour local (jours depuis 1970) : « une fois par jour », « cette semaine ». */
    val jour: Long,
    val moteurTourne: Boolean,
    val vitesseKmh: Double? = null,
    /** La température d'eau (PID 05). */
    val eauC: Double? = null,
    /** La tension de l'adaptateur (ATRV) ou du calculateur. */
    val tensionV: Double? = null,
    /** Les codes enregistrés et en attente ; null : pas encore lus. */
    val codes: List<CodeDefaut>? = null,
    /** Le trajet en cours (ou fini depuis peu) de la voiture. */
    val trajet: Trajet? = null,
    /** L'autonomie estimée ; null : inconnue (rien n'est dit sur le carburant). */
    val autonomieKm: Double? = null,
    /** Les stations devant vous (igor-geo) ; null : pas de réseau ou pas de réponse. */
    val stations: List<StationRoute>? = null,
    /** La pluie annoncée sur le trajet (la météo de la frise) ; null : rien. */
    val pluie: PluieRoute? = null,
    /** Les échéances du carnet (dernière copie reçue). */
    val echeances: List<EcheanceIgor> = emptyList(),
    val guidage: GuidageIgor = GuidageIgor(),
    /** Un appel en cours : rien n'est dit. */
    val appel: Boolean = false,
    /** Vous parlez à Igor : rien n'est dit. */
    val parleAIgor: Boolean = false,
) {
    companion object {
        /** La minute du jour et le jour locaux, pour une heure et un fuseau. */
        fun heureLocale(maintenant: Long, fuseau: ZoneId): Pair<Int, Long> {
            val t = Instant.ofEpochMilli(maintenant).atZone(fuseau)
            return (t.hour * 60 + t.minute) to t.toLocalDate().toEpochDay()
        }
    }
}

/** Le guidage vu par la discrétion : rien à moins de 500 m d'un virage, rien pendant une consigne. */
data class GuidageIgor(val actif: Boolean = false, val distanceVirageM: Double? = null, val consigneEnCours: Boolean = false)

/** Une station devant vous : [detourMin] 0 si elle est sur la route. */
data class StationRoute(
    val nom: String, val prixEur: Double, val distanceKm: Double, val detourMin: Double, val lat: Double, val lon: Double,
    val carburant: String = "gazole",
)

/** Une averse annoncée sur le trajet : [cle] la distingue (une fois par averse), [heure] « 18:05 ». */
data class PluieRoute(val cle: String, val heure: String, val dansKm: Double?)

data class EcheanceIgor(val nom: String, val resteKm: Double?, val resteJours: Double?)
