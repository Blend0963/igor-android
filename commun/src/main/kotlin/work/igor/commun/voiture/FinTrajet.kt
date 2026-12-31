package work.igor.commun.voiture

import work.igor.commun.explorer.GarePeage
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie

/**
 * La fin de trajet décidée par le téléphone (croquis 147, B ; conception `2026-12-19-api-peages-fin-de-trajet-plein.md`,
 * § 3). Le téléphone est « dans la voiture » quand il est connecté à son Bluetooth ; il enregistre alors la part du
 * trajet (tracé, distance, péages) et décide de sa fin :
 *
 * | # | Situation | Suite |
 * |---|---|---|
 * | 1 | destination atteinte, voiture quittée | [Suite.Enregistre] tout de suite |
 * | 2 | voiture quittée à moins de [MAISON_M] de la maison | [Suite.Enregistre] tout de suite |
 * | 3 | voiture quittée ailleurs, sans guidage | [Suite.Demande] après [DEMANDE_MS] (la station attendue [STATION_MS] au plus) |
 * | 4 | Bluetooth perdu en roulant (relevés à plus de [ROULE_MS]) | rien |
 * | 5 | voiture quittée près d'une station-service | [Suite.Demande] avec « Plein fait » après [STATION_MS], fermé seul à [STATION_FIN_MS] |
 * | 6 | pas de réponse | fermé seul [SANS_REPONSE_MS] après la question |
 * | 7 | guidage pas arrivé, voiture quittée (nuit d'étape) | en pause ; repris s'il repart vers la même destination ; [PAUSE_MAX_MS] au plus |
 * | 8 | toujours dans la voiture, immobile [IMMOBILE_MS] | [Suite.Demande] (retirée si elle bouge), fermé seul ensuite |
 * | 11 | « Terminer », puis remonter dans [REPRISE_MS] | [Suite.ProposeReprise] ; « Reprendre » fait un seul trajet ([Suite.Enregistre.remplace]) |
 *
 * « Je repars » retire la question : le trajet attend le retour dans la voiture ([REPARS_MAX_MS] au plus).
 * Pur et essayé sans Android (FinTrajetTest) ; l'hôte lui donne le Bluetooth, les positions, l'heure (tic), la station.
 * Pas fait pour plusieurs fils : l'appeler toujours du même.
 */
class FinTrajet(private val maison: () -> PointGeo? = { null }) {
    sealed interface Suite {
        /** Le trajet est fini : la part part au carnet. [plein] : arrêt à une station ; [remplace] : la part reprise. */
        data class Enregistre(val part: PartTelephone, val plein: Boolean = false, val remplace: String? = null) : Suite
        /** « Trajet terminé ? » ([plein] : avec « Plein fait ») ; [apercu] : la part telle qu'elle serait enregistrée. */
        data class Demande(val apercu: PartTelephone, val plein: Boolean) : Suite
        /** La question (ou la proposition de reprise) n'a plus lieu d'être. */
        data object Retire : Suite
        /** « Reprendre le trajet ? » : remonté en voiture juste après « Terminer ». */
        data object ProposeReprise : Suite
    }

    /** Ce que rend [guidage] : [tient] : le téléphone tient ce trajet (le guidage n'a pas à faire sa propre part). */
    data class Guidage(val tient: Boolean, val suite: Suite?)

    private var part: PartGuidee? = null
    private var dedans = false
    private var dehorsDepuis: Long? = null
    private var lieu: PointGeo? = null
    private var stationCherchee = false
    private var station: Boolean? = null
    private var guide = false
    private var arrive = false
    private var destination: String? = null
    private var pause = false
    /** Quand la voiture a été quittée pour la pause (la fin du trajet s'il est fermé ensuite). */
    private var pauseFin: Long? = null
    private var question: Long? = null
    private var questionPlein = false
    private var repars: Long? = null
    private var arret: PointGeo? = null
    private var arretDepuis: Long? = null
    private var termine: Pair<PartTelephone, Long>? = null
    private var repriseProposee = false
    private var reprise: PartTelephone? = null

    val enTrajet: Boolean get() = part != null
    val dansLaVoiture: Boolean get() = dedans

    /** Le début et les péages du trajet en cours (croquis 244) ; null : aucun trajet. */
    val cout: Pair<Long, List<Peage>>? get() = part?.let { p -> p.depuis?.let { it to p.peages } }
    /** Le suivi des péages du trajet en cours : sa réponse lui revient, même si le trajet s'est fini entre-temps. */
    val suiviPeages: SuiviPeages? get() = part?.suivi

    /** Le GPS sert : dans la voiture, et [ECOUTE_APRES_MS] après l'avoir quittée (un Bluetooth perdu en roulant). */
    fun ecoute(t: Long): Boolean = dedans || (part != null && dehorsDepuis.let { it == null || t - it < ECOUTE_APRES_MS })

    fun voiture(dans: Boolean, t: Long): Suite? {
        if (dans == dedans) return null
        dedans = dans
        if (!dans) {
            if (part != null && dehorsDepuis == null) quitte(t)
            return evalue(t)
        }
        repars = null; arret = null; arretDepuis = null
        val avaitQuestion = question != null
        if (part != null) {
            dehorsDepuis = null; lieu = null; station = null; stationCherchee = false; question = null
            return if (avaitQuestion) Suite.Retire else null
        }
        part = PartGuidee(null)
        val dernier = termine
        termine = null
        if (dernier != null && t - dernier.second in 0..REPRISE_MS) { repriseProposee = true; reprise = dernier.first; return Suite.ProposeReprise }
        return null
    }

    fun position(p: PointGeo, vitesseMs: Double?, t: Long): Suite? {
        val pt = part ?: return null
        val roule = (vitesseMs ?: 0.0) > ROULE_MS
        if (!dedans) {
            if (!roule) { if (dehorsDepuis == null) quitte(t); return null }
            // Le Bluetooth perdu en roulant (scénario 4) : la voiture n'est pas quittée.
            val q = question != null
            dehorsDepuis = null; lieu = null; station = null; stationCherchee = false; question = null; repars = null
            pt.position(p, t)
            return if (q) Suite.Retire else null
        }
        pt.position(p, t)
        val lent = (vitesseMs ?: 0.0) < LENT_MS
        val a = arret
        if (a == null || Geodesie.distance(a, p) > IMMOBILE_RAYON_M) {
            arret = p; arretDepuis = if (lent) t else null
            // La voiture repart : « Je repars » est tenu, le prochain arrêt pourra redemander.
            repars = null
            if (question != null) { question = null; return Suite.Retire }
        } else if (lent && arretDepuis == null) arretDepuis = t
        return null
    }

    fun tic(t: Long): Suite? = evalue(t)

    /** Où chercher une station-service (une fois par arrêt) ; l'hôte répond par [station]. */
    fun stationACherche(): PointGeo? {
        if (stationCherchee || dehorsDepuis == null) return null
        stationCherchee = true
        return lieu
    }

    /** Une station connue à 50 m de la voiture quittée (ou non ; l'hôte ne sait pas : rien). */
    fun station(pres: Boolean) { if (dehorsDepuis != null) station = pres }

    /** Un guidage en voiture commence (ou reprend) : il donne au trajet sa destination et ses péages. */
    fun guidage(destination: String?, peagesEur: Double?, gares: List<GarePeage>, t: Long): Guidage {
        var suite: Suite? = null
        if (part != null && pause && destination != this.destination) suite = enregistre(t)
        if (part == null && dedans) part = PartGuidee(null)
        val pt = part ?: return Guidage(false, suite)
        pt.guide(destination, peagesEur, gares)
        guide = true; arrive = false; pause = false; this.destination = destination
        return Guidage(true, suite)
    }

    fun arrivee() { if (guide) arrive = true }

    fun guidageFini(arrive: Boolean, t: Long): Suite? {
        guide = false
        if (arrive) this.arrive = true
        // Le guidage abandonné pendant la pause (12 h hors de la voiture) : le trajet est fini là où on l'a laissé.
        if (pause && dehorsDepuis != null && !arrive) return enregistre(t)
        pause = false
        return evalue(t)
    }

    /** « Terminer » : enregistré tout de suite ; remonter dans les 10 min proposera de le reprendre. */
    fun terminer(t: Long): Suite? {
        if (part == null) return null
        val s = enregistre(t)
        if (s is Suite.Enregistre) termine = s.part to t
        return s
    }

    /** « Je repars » : la question part, le trajet attend le retour dans la voiture. */
    fun jeRepars(t: Long = 0): Suite? {
        if (question == null || part == null) return null
        question = null
        repars = dehorsDepuis ?: arretDepuis ?: t
        return Suite.Retire
    }

    /** « Reprendre » : le trajet en cours continue celui qui venait d'être terminé. */
    fun reprendre() {
        val r = reprise
        if (!repriseProposee || r == null) return
        part?.reprend(r)
        repriseProposee = false
    }

    private fun quitte(t: Long) {
        dehorsDepuis = t
        lieu = part?.ici
        station = null; stationCherchee = false
        pause = guide && !arrive
        if (pause) pauseFin = t
    }

    private fun evalue(t: Long): Suite? {
        val pt = part ?: return null
        val dehors = dehorsDepuis
        if (dehors == null) {
            // Scénario 8 : toujours dans la voiture, immobile (pas pendant un guidage qui n'est pas arrivé).
            val depuis = arretDepuis ?: return null
            val q = question
            if (q != null) return if (t - q >= SANS_REPONSE_MS) enregistre(t) else null
            if (repars != null || (guide && !arrive) || t - depuis < IMMOBILE_MS) return null
            return demande(t, plein = false)
        }
        val d = t - dehors
        if (pause) return if (d >= PAUSE_MAX_MS) enregistre(t) else null
        if (arrive) return enregistre(t)
        val m = maison()
        val l = lieu
        if (m != null && l != null && Geodesie.distance(m, l) <= MAISON_M) return enregistre(t)
        repars?.let { return if (t - it >= REPARS_MAX_MS) enregistre(t) else null }
        question?.let { q ->
            val limite = if (questionPlein) maxOf(q + SANS_REPONSE_MS, dehors + STATION_FIN_MS) else q + SANS_REPONSE_MS
            return if (t >= limite) enregistre(t) else null
        }
        if (station == true && d >= STATION_MS) return demande(t, plein = true)
        if (station == false && d >= DEMANDE_MS) return demande(t, plein = false)
        if (station == null && d >= STATION_MS) return demande(t, plein = false)
        return null
    }

    private fun demande(t: Long, plein: Boolean): Suite? {
        val apercu = part?.termine(dehorsDepuis ?: arretDepuis ?: t, arrive)
        if (apercu == null) { oublie(); return null }
        question = t; questionPlein = plein
        return Suite.Demande(apercu, plein)
    }

    private fun enregistre(t: Long): Suite? {
        val pt = part ?: return null
        val avaitQuestion = question != null
        val plein = questionPlein && avaitQuestion
        val p = pt.termine(dehorsDepuis ?: pauseFin ?: arretDepuis ?: t, arrive)
        val remplace = if (!repriseProposee) reprise?.id else null
        oublie()
        return when {
            p != null -> Suite.Enregistre(p, plein, remplace)
            avaitQuestion -> Suite.Retire
            else -> null
        }
    }

    private fun oublie() {
        part = null; dehorsDepuis = null; lieu = null; station = null; stationCherchee = false
        guide = false; arrive = false; destination = null; pause = false; pauseFin = null
        question = null; questionPlein = false; repars = null; arret = null; arretDepuis = null
        reprise = null; repriseProposee = false
    }

    companion object {
        const val MAISON_M = 300.0
        const val DEMANDE_MS = 60_000L
        const val STATION_MS = 2 * 60_000L
        const val STATION_FIN_MS = 20 * 60_000L
        const val SANS_REPONSE_MS = 10 * 60_000L
        const val IMMOBILE_MS = 10 * 60_000L
        const val IMMOBILE_RAYON_M = 50.0
        const val REPRISE_MS = 10 * 60_000L
        const val REPARS_MAX_MS = 3 * 3_600_000L
        const val PAUSE_MAX_MS = 20 * 3_600_000L
        const val ECOUTE_APRES_MS = 3 * 60_000L
        /** Au-dessus (≈ 29 km/h), c'est la voiture qui roule, pas quelqu'un à pied. */
        const val ROULE_MS = 8.0
        /** En dessous (≈ 5 km/h), la voiture est arrêtée. */
        const val LENT_MS = 1.4
    }
}
