package work.igor.voiture.trajet

import work.igor.voiture.Memoire
import work.igor.voiture.Trajet
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

/*
 * La reprise intelligente du trajet (bloc p8, lot D). [SuiviTrajet] ferme un trajet après 3 min d'arrêt, comme
 * avant ; ce fichier décide, quand la voiture repart, si le nouveau trajet CONTINUE le précédent :
 *
 *   - à la maison, ou plus de 3 h d'arrêt                       → nouveau trajet ;
 *   - de 45 min à 3 h                                           → la question « Reprendre le trajet ? » ;
 *   - moins de 45 min, et (guidage encore actif, OU plus de 90 km/h dans les 5 min avant l'arrêt,
 *     OU départ dans le même cap à 45° près)                    → reprise seule ;
 *   - moins de 45 min sans aucune de ces conditions             → la question.
 *
 * Les tronçons partent toujours un par un dans la file (le carnet ne change pas) ; la reprise est dite au site par
 * le geste « reprendre » ([PasReprise.envoyerReprise]), et l'autoradio montre le trajet cumulé « N pauses · X min ».
 * Pur : ni horloge ni réseau, les heures sont celles des mesures. Une seule coroutine.
 */

enum class Decision {
    /** Le trajet continue le précédent, sans rien demander. */
    Reprise,
    /** « Reprendre le trajet ? » : l'utilisateur choisit. */
    Question,
    /** Un nouveau trajet. */
    Nouveau,
    /** Le cap du départ n'est pas encore connu (voiture pas encore lancée) : redemander au pas suivant. */
    Attendre,
}

/** Ce qu'on sait au départ. [aLaMaison] nul : on ne sait pas (alors jamais de reprise seule, on demande). */
data class Situation(
    /** Du bout du trajet précédent au départ de celui-ci. */
    val arretMs: Long,
    val guidageActif: Boolean,
    /** Plus de 90 km/h dans les 5 min avant l'arrêt. */
    val rapideAvant: Boolean,
    /** Le cap en roulant juste avant l'arrêt (degrés), s'il est connu. */
    val capAvant: Double?,
    /** Le cap une fois la voiture relancée. */
    val capApres: Double?,
    val aLaMaison: Boolean?,
    /** On a assez attendu le cap du départ : on décide sans lui. */
    val capAttenduFini: Boolean = false,
)

/** Le trajet à montrer, cumulé s'il a été repris. */
data class TrajetCumule(val trajet: Trajet, val pauses: Int, val pausesMs: Long) {
    /** « 2 pauses · 25 min », vide sans pause. */
    val texte: String get() = Reprise.pauses(pauses, pausesMs)
}

/** L'encart « Reprendre le trajet ? ». */
data class QuestionReprise(
    /** La durée de l'arrêt, en minutes. */
    val arretMin: Int,
    /** Ce qui avait été roulé avant l'arrêt (tous tronçons repris compris). */
    val avantKm: Double,
)

data class PasReprise(
    /** Le trajet en cours (cumulé s'il est repris), sinon le dernier fini (cumulé) ; nul s'il n'y en a pas. */
    val trajet: TrajetCumule?,
    /** Non nul : montrer « Reprendre le trajet ? » (Oui / Nouveau trajet), réponse par [SuiviReprise.repond]. */
    val question: QuestionReprise? = null,
    /** Vrai une seule fois, quand la reprise vient d'être décidée seule : déposer le geste « reprendre » dans la file. */
    val envoyerReprise: Boolean = false,
    /** Où en est le trajet en cours ; nul entre deux trajets. */
    val decision: Decision? = null,
)

object Reprise {
    const val SEULE_MS = 45 * 60_000L
    const val QUESTION_MS = 3 * 3_600_000L
    const val VITESSE_RAPIDE_KMH = 90.0
    const val AVANT_ARRET_MS = 5 * 60_000L
    const val CAP_TOLERANCE = 45.0

    fun decide(s: Situation): Decision {
        if (s.aLaMaison == true) return Decision.Nouveau
        if (s.arretMs > QUESTION_MS) return Decision.Nouveau
        // L'heure a reculé : on ne sait pas juger la durée de l'arrêt, on demande.
        if (s.arretMs < 0 || s.arretMs >= SEULE_MS) return Decision.Question
        val memeCap = if (s.capAvant != null && s.capApres != null) memeCap(s.capAvant, s.capApres) else null
        if (s.guidageActif || s.rapideAvant || memeCap == true) return if (s.aLaMaison == null) Decision.Question else Decision.Reprise
        if (memeCap == null && s.capAvant != null && !s.capAttenduFini) return Decision.Attendre
        return Decision.Question
    }

    /** Deux caps à [CAP_TOLERANCE] près, en passant par le nord. */
    fun memeCap(a: Double, b: Double): Boolean {
        val d = abs(((a - b) % 360 + 540) % 360 - 180)
        return d <= CAP_TOLERANCE
    }

    /** « 1 pause · 12 min », « 2 pauses · 1 h 05 », vide sans pause. */
    fun pauses(n: Int, ms: Long): String {
        if (n <= 0) return ""
        val m = (ms / 60_000.0).roundToLong()
        val duree = if (m >= 60) "${m / 60} h ${"%02d".format(m % 60)}" else "$m min"
        return "$n ${if (n > 1) "pauses" else "pause"} · $duree"
    }

    /** Le trajet [b] à la suite de [a] : départ et numéro du premier, arrivée et état du second, le reste cumulé. */
    fun fusionne(a: Trajet, b: Trajet): Trajet = b.copy(
        id = a.id, startMs = a.startMs,
        distanceKm = a.distanceKm + b.distanceKm, drivingSeconds = a.drivingSeconds + b.drivingSeconds,
        idleSeconds = a.idleSeconds + b.idleSeconds, maxSpeedKmh = max(a.maxSpeedKmh, b.maxSpeedKmh), maxRpm = max(a.maxRpm, b.maxRpm),
        maxCoolantC = listOfNotNull(a.maxCoolantC, b.maxCoolantC).maxOrNull(), fuelLitres = a.fuelLitres + b.fuelLitres,
        harshAccelerations = a.harshAccelerations + b.harshAccelerations, harshBrakings = a.harshBrakings + b.harshBrakings,
        overRevs = a.overRevs + b.overRevs, coldOverRevs = a.coldOverRevs + b.coldOverRevs,
        crankVoltage = a.crankVoltage ?: b.crankVoltage,
        zeroTo100Seconds = listOfNotNull(a.zeroTo100Seconds, b.zeroTo100Seconds).minOrNull(),
        eightyTo120Seconds = listOfNotNull(a.eightyTo120Seconds, b.eightyTo120Seconds).minOrNull(),
    )
}

/**
 * Le suivi d'un arrêt à l'autre, gardé dans la [Memoire] (les autoradios arrêtent l'application à la coupure du
 * contact : l'arrêt se passe presque toujours application éteinte).
 *
 * Branchement (hôte, à côté de [SuiviTrajet], même verrou) :
 *   chaque vitesse OBD (avec le cap du GPS) → [allure] ;
 *   chaque trajet rendu par SuiviTrajet     → [trajetFini] (avant de le déposer dans la file, comme aujourd'hui) ;
 *   chaque seconde                          → [pas] (avec `SuiviTrajet.enCours`) ;
 *   « Oui » / « Nouveau trajet »            → [repond] ; vrai : déposer le geste « reprendre ».
 */
class SuiviReprise(private val memoire: Memoire) {
    /** Le dernier trajet fini, cumulé, avec ce qu'on savait juste avant son arrêt. */
    private class Precedent(val cumul: TrajetCumule, val rapideA: Long?, val capFin: Double?)
    private enum class Mode { Attente, Question, Repris, Nouveau }
    private class Courant(val id: Long, var mode: Mode, val depuis: Long, var capApres: Double?)

    private var precedent: Precedent? = null
    private var courant: Courant? = null
    /** Le trajet qui roule : sa dernière seconde à plus de 90 km/h, son dernier cap en roulant. */
    private var rapideA: Long? = null
    private var capFin: Double? = null
    private var allureGardeeA: Long? = null

    init {
        precedent = memoire.lit(CLE_PRECEDENT)?.let(::litPrecedent)
        courant = memoire.lit(CLE_COURANT)?.let(::litCourant)
        memoire.lit(CLE_ALLURE)?.split("|")?.takeIf { it.size == 2 }?.let { (r, c) ->
            rapideA = r.toLongOrNull(); capFin = c.toDoubleOrNull()?.takeIf { it.isFinite() }
        }
    }

    /** Le dernier trajet fini, cumulé. */
    val dernier: TrajetCumule? get() = precedent?.cumul

    /** Une vitesse lue à l'instant [a] (km/h), avec le cap du GPS s'il est connu. */
    fun allure(a: Long, vitesseKmh: Double?, cap: Double?) {
        val v = vitesseKmh?.takeIf { it.isFinite() } ?: return
        val c = cap?.takeIf { it.isFinite() }
        var change = false
        if (v > Reprise.VITESSE_RAPIDE_KMH) { if (rapideA == null) change = true; rapideA = a }
        if (v >= VITESSE_CAP && c != null) capFin = c
        courant?.takeIf { it.mode == Mode.Attente && it.capApres == null && v >= VITESSE_CAP_DEPART && c != null }?.let {
            it.capApres = c; gardeCourant()
        }
        val g = allureGardeeA
        if (change || g == null || a - g >= GARDE_MS || a < g) {
            memoire.ecrit(CLE_ALLURE, "${rapideA ?: ""}|${capFin ?: ""}")
            allureGardeeA = a
        }
    }

    /** Un trajet que [SuiviTrajet] vient de fermer : il devient le précédent (cumulé au sien s'il était repris). */
    fun trajetFini(t: Trajet) {
        val fini = t.copy(active = false, paused = false, fuelRateLh = null, fuelL100 = null)
        val c = courant
        val p = precedent
        val cumul = if (c != null && c.id == t.id && c.mode == Mode.Repris && p != null)
            TrajetCumule(Reprise.fusionne(p.cumul.trajet, fini), p.cumul.pauses + 1, p.cumul.pausesMs + max(0L, t.startMs - p.cumul.trajet.endMs))
        else TrajetCumule(fini, 0, 0)
        precedent = Precedent(cumul, rapideA, capFin)
        courant = null
        rapideA = null; capFin = null; allureGardeeA = null
        memoire.ecrit(CLE_PRECEDENT, ecritPrecedent(precedent!!))
        memoire.ecrit(CLE_COURANT, null)
        memoire.ecrit(CLE_ALLURE, null)
    }

    /** Un pas (chaque seconde). [enCours] : `SuiviTrajet.enCours` ; [aLaMaison] nul : inconnu. */
    fun pas(maintenant: Long, enCours: Trajet?, guidageActif: Boolean, aLaMaison: Boolean?): PasReprise {
        if (enCours == null) return PasReprise(precedent?.cumul)
        val p = precedent
        var c = courant
        if (c == null || c.id != enCours.id) {
            c = Courant(enCours.id, if (p == null) Mode.Nouveau else Mode.Attente, maintenant, null)
            courant = c
            gardeCourant()
        }
        var envoyer = false
        val arret = if (p != null) enCours.startMs - p.cumul.trajet.endMs else 0L
        if (c.mode == Mode.Attente && p != null) {
            val rapide = p.rapideA?.let { p.cumul.trajet.endMs - it in 0..Reprise.AVANT_ARRET_MS } ?: false
            val d = Reprise.decide(Situation(arret, guidageActif, rapide, p.capFin, c.capApres, aLaMaison, maintenant - c.depuis > ATTENTE_CAP_MS))
            c.mode = when (d) {
                Decision.Reprise -> { envoyer = true; Mode.Repris }
                Decision.Question -> Mode.Question
                Decision.Nouveau -> Mode.Nouveau
                Decision.Attendre -> Mode.Attente
            }
            if (c.mode != Mode.Attente) gardeCourant()
        }
        if (c.mode == Mode.Question && maintenant - c.depuis > QUESTION_TENUE_MS) { c.mode = Mode.Nouveau; gardeCourant() }

        val trajet = if (c.mode == Mode.Repris && p != null)
            TrajetCumule(Reprise.fusionne(p.cumul.trajet, enCours), p.cumul.pauses + 1, p.cumul.pausesMs + max(0L, arret))
        else TrajetCumule(enCours, 0, 0)
        val question = if (c.mode == Mode.Question && p != null)
            QuestionReprise((max(0L, arret) / 60_000).toInt(), p.cumul.trajet.distanceKm) else null
        val decision = when (c.mode) {
            Mode.Attente -> Decision.Attendre
            Mode.Question -> Decision.Question
            Mode.Repris -> Decision.Reprise
            Mode.Nouveau -> Decision.Nouveau
        }
        return PasReprise(trajet, question, envoyer, decision)
    }

    /** La réponse à « Reprendre le trajet ? ». Vrai : la reprise est décidée, déposer le geste « reprendre ». */
    fun repond(oui: Boolean): Boolean {
        val c = courant?.takeIf { it.mode == Mode.Question } ?: return false
        c.mode = if (oui) Mode.Repris else Mode.Nouveau
        gardeCourant()
        return oui
    }

    /** « Oublier cet appareil » : tout s'en va. */
    fun oublie() {
        precedent = null; courant = null; rapideA = null; capFin = null; allureGardeeA = null
        memoire.ecrit(CLE_PRECEDENT, null); memoire.ecrit(CLE_COURANT, null); memoire.ecrit(CLE_ALLURE, null)
    }

    private fun gardeCourant() {
        val c = courant ?: return memoire.ecrit(CLE_COURANT, null)
        memoire.ecrit(CLE_COURANT, "${c.id}|${c.mode.name}|${c.depuis}|${c.capApres ?: ""}")
    }

    private fun ecritPrecedent(p: Precedent) =
        "${p.cumul.pauses}|${p.cumul.pausesMs}|${p.rapideA ?: ""}|${p.capFin ?: ""}|${GardeTrajet.encode(p.cumul.trajet)}"

    private fun litPrecedent(texte: String): Precedent? = runCatching {
        val m = texte.split("|", limit = 5)
        require(m.size == 5)
        val t = GardeTrajet.decode(m[4])!!.copy(active = false)
        val n = m[0].toInt().also { require(it >= 0) }
        Precedent(TrajetCumule(t, n, m[1].toLong()), m[2].takeIf { it.isNotEmpty() }?.toLong(), m[3].takeIf { it.isNotEmpty() }?.toDouble()?.also { require(it.isFinite()) })
    }.getOrNull()

    private fun litCourant(texte: String): Courant? = runCatching {
        val m = texte.split("|")
        require(m.size == 4)
        Courant(m[0].toLong(), Mode.valueOf(m[1]), m[2].toLong(), m[3].takeIf { it.isNotEmpty() }?.toDouble())
    }.getOrNull()

    companion object {
        const val CLE_PRECEDENT = "reprise.precedent"
        const val CLE_COURANT = "reprise.courant"
        const val CLE_ALLURE = "reprise.allure"
        /** Au-dessus, le cap du GPS veut dire quelque chose. */
        const val VITESSE_CAP = 15.0
        /** Le cap du départ se prend une fois sorti du stationnement. */
        const val VITESSE_CAP_DEPART = 30.0
        /** Sans cap du départ au bout de 2 min, on décide sans lui. */
        const val ATTENTE_CAP_MS = 2 * 60_000L
        /** La question reste 10 min ; sans réponse, c'est un nouveau trajet. */
        const val QUESTION_TENUE_MS = 10 * 60_000L
        private const val GARDE_MS = 10_000L
    }
}
