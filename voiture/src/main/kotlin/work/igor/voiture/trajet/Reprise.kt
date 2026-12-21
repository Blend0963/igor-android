package work.igor.voiture.trajet

import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.PointGeo
import work.igor.commun.reprise.BoutonReprise
import work.igor.commun.reprise.EncartReprise
import work.igor.voiture.Memoire
import work.igor.voiture.Trajet
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

/*
 * La reprise du trajet, comme un GPS classique (conception du 6 décembre 2026, atelier
 * `architecture/2026-12-06-reprise-trajet.md`). [SuiviTrajet] ferme un trajet après 3 min d'arrêt (un arrêt plus
 * court, péage ou bouchon, ne ferme rien) ; ce fichier décide, quand la voiture repart, si le nouveau trajet CONTINUE
 * le précédent :
 *
 *   - arrêté à la maison (300 m), ou destination du guidage atteinte              → nouveau trajet, jamais de question ;
 *   - de 3 à 45 min avec un indice : guidage non arrivé, OU plus de 90 km/h dans
 *     les 5 min avant l'arrêt, OU départ dans le même cap à 45° près             → reprise seule (bandeau d'1 min) ;
 *     (maison inconnue : seul le guidage non arrivé suffit, sinon la question)
 *   - de 3 à 45 min sans indice, ou de 45 min à 3 h                               → la question « Reprendre le trajet ? » ;
 *   - plus de 3 h                                                                 → nouveau trajet, sauf guidage non
 *                                                                                   arrivé : la question (nuit d'étape).
 *
 * La question sans réponse reste 10 min ou 2 min de roulage, puis le choix par défaut s'applique (reprise si guidage
 * non arrivé ou autoroute, sinon nouveau). Chaque choix (sauf le nouveau trajet évident) se montre 1 min dans un
 * bandeau qui permet de changer d'avis ; le geste « reprendre » ne part au site qu'à la fin de cette minute.
 * Le réglage « Proposer “Reprendre le trajet” » coupé : jamais de question (elle devient « nouveau trajet »).
 * Pur : ni horloge ni réseau, les heures sont celles données. Une seule coroutine.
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

/** Ce qu'on sait au départ. [aLaMaison] nul : on ne sait pas. */
data class Situation(
    /** Du bout du trajet précédent au départ de celui-ci. */
    val arretMs: Long,
    /** Le guidage du téléphone, à l'instant (vers une destination pas encore atteinte). */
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
    /** Un guidage vers une destination était en cours à l'arrêt, et elle n'était pas atteinte. */
    val guidageAvant: Boolean = false,
    /** La destination du guidage a été atteinte (arrivée annoncée, ou arrêté à moins de 300 m d'elle). */
    val arrive: Boolean = false,
    /** Le réglage « Proposer “Reprendre le trajet” ». */
    val proposer: Boolean = true,
)

/** Le trajet à montrer, cumulé s'il a été repris. */
data class TrajetCumule(val trajet: Trajet, val pauses: Int, val pausesMs: Long) {
    /** « 2 pauses · 25 min », vide sans pause. */
    val texte: String get() = Reprise.pauses(pauses, pausesMs)
}

/** La question « Reprendre le trajet ? ». */
data class QuestionReprise(
    /** La durée de l'arrêt, en minutes. */
    val arretMin: Int,
    /** Ce qui avait été roulé avant l'arrêt (tous tronçons repris compris). */
    val avantKm: Double,
    /** La destination du guidage d'avant l'arrêt, s'il y en avait un (« vers Lyon »). */
    val vers: String? = null,
    /** Sans réponse, le trajet sera repris (sinon : nouveau trajet). */
    val defautReprise: Boolean = false,
)

/** Le bandeau d'une minute qui suit un choix : [repris] ou nouveau trajet, et de quoi changer d'avis pendant [resteS] secondes. */
data class BandeauReprise(val repris: Boolean, val pauses: String, val resteS: Int = 60)

/** Le guidage vu par l'hôte à l'instant : la destination en cours (ou nulle) et l'arrivée annoncée. */
data class GuidageReprise(val actif: Boolean = false, val nom: String? = null, val destination: PointGeo? = null, val arrive: Boolean = false) {
    companion object { val AUCUN = GuidageReprise() }
}

data class PasReprise(
    /** Le trajet en cours (cumulé s'il est repris), sinon le dernier fini (cumulé) ; nul s'il n'y en a pas. */
    val trajet: TrajetCumule?,
    /** Non nul : montrer « Reprendre le trajet ? » (Oui / Nouveau trajet), réponse par [SuiviReprise.repond]. */
    val question: QuestionReprise? = null,
    /** Vrai une seule fois, quand la reprise est acquise (fin de la minute d'annulation) : déposer le geste « reprendre ». */
    val envoyerReprise: Boolean = false,
    /** Où en est le trajet en cours ; nul entre deux trajets. */
    val decision: Decision? = null,
    /** Non nul : le bandeau d'une minute (« Trajet repris » / « Nouveau trajet »). */
    val bandeau: BandeauReprise? = null,
    /** Vrai une seule fois, quand la question vient d'apparaître : la dire à voix haute. */
    val direQuestion: Boolean = false,
)

object Reprise {
    const val SEULE_MS = 45 * 60_000L
    const val QUESTION_MS = 3 * 3_600_000L
    const val VITESSE_RAPIDE_KMH = 90.0
    const val AVANT_ARRET_MS = 5 * 60_000L
    const val CAP_TOLERANCE = 45.0
    /** À moins de cette distance de la maison ou de la destination, on y est. */
    const val PRES_M = 300.0

    fun decide(s: Situation): Decision {
        if (s.aLaMaison == true || s.arrive) return Decision.Nouveau
        val d = brute(s)
        return if (d == Decision.Question && !s.proposer) Decision.Nouveau else d
    }

    private fun brute(s: Situation): Decision {
        val guide = s.guidageAvant || s.guidageActif
        // L'heure a reculé : on ne sait pas juger la durée de l'arrêt, on demande.
        if (s.arretMs < 0) return Decision.Question
        if (s.arretMs > QUESTION_MS) return if (guide) Decision.Question else Decision.Nouveau
        if (s.arretMs >= SEULE_MS) return Decision.Question
        if (guide) return Decision.Reprise
        val memeCap = if (s.capAvant != null && s.capApres != null) memeCap(s.capAvant, s.capApres) else null
        // Maison inconnue : la vitesse ou le cap seuls ne suffisent pas (on peut habiter près d'une sortie d'autoroute).
        if (s.rapideAvant || memeCap == true) return if (s.aLaMaison == false) Decision.Reprise else Decision.Question
        if (memeCap == null && s.capAvant != null && !s.capAttenduFini) return Decision.Attendre
        return Decision.Question
    }

    /** Sans réponse à la question : reprise si un guidage n'était pas arrivé ou après l'autoroute, sinon nouveau trajet. */
    fun defautReprise(s: Situation): Boolean = !s.arrive && s.aLaMaison != true && (s.guidageAvant || s.guidageActif || s.rapideAvant)

    /** Deux caps à [CAP_TOLERANCE] près, en passant par le nord. */
    fun memeCap(a: Double, b: Double): Boolean {
        val d = abs(((a - b) % 360 + 540) % 360 - 180)
        return d <= CAP_TOLERANCE
    }

    /** À moins de [PRES_M] ; nul si l'un des deux points manque. */
    fun pres(a: PointGeo?, b: PointGeo?): Boolean? = if (a == null || b == null) null else Distance.metres(a, b) < PRES_M

    /** « 1 pause · 12 min », « 2 pauses · 1 h 05 », vide sans pause. */
    fun pauses(n: Int, ms: Long): String {
        if (n <= 0) return ""
        val m = (ms / 60_000.0).roundToLong()
        return "$n ${if (n > 1) "pauses" else "pause"} · ${duree(m)}"
    }

    private fun duree(m: Long) = if (m >= 60) "${m / 60} h ${"%02d".format(m % 60)}" else "$m min"
    private fun km(v: Double) = String.format(Locale.FRANCE, "%.1f", v).removeSuffix(",0")

    /** « Reprendre le trajet vers Lyon ? », ou sans destination « Reprendre le trajet ? » (dit aussi à voix haute). */
    fun titre(q: QuestionReprise): String = q.vers?.takeIf { it.isNotBlank() }?.let { "Reprendre le trajet vers ${it.trim()} ?" } ?: "Reprendre le trajet ?"

    /** « Arrêt de 52 min · 214 km avant ». */
    fun detail(q: QuestionReprise): String = "Arrêt de ${duree(q.arretMin.toLong())} · ${km(q.avantKm)} km avant"

    /** Ce que montrent tous les écrans de l'autoradio ; null : rien. */
    fun encart(p: PasReprise?): EncartReprise? {
        if (p == null) return null
        p.question?.let { q ->
            return EncartReprise(
                question = true, titre = titre(q), detail = detail(q),
                pied = if (q.defautReprise) "Sans réponse, le trajet sera repris." else "Sans réponse, ce sera un nouveau trajet.",
                boutons = listOf(BoutonReprise("Oui", reprendre = true, principal = true), BoutonReprise("Nouveau trajet", reprendre = false, principal = false)),
            )
        }
        val b = p.bandeau ?: return null
        // Le choix est fait : le bandeau le dit, et un petit « Annuler » avec son compte à rebours permet de changer d'avis.
        val annuler = "Annuler · ${b.resteS.coerceIn(1, 60)} s"
        return if (b.repris) EncartReprise(false, "Trajet repris", b.pauses.ifEmpty { "Le trajet continue." }, "", listOf(BoutonReprise(annuler, reprendre = false, principal = false)))
        else EncartReprise(false, "Nouveau trajet", "Le trajet d'avant est fini.", "", listOf(BoutonReprise(annuler, reprendre = true, principal = false)))
    }

    /**
     * Le trajet que l'autoradio montre en roulant : repris, le cumul (distance, durée, carburant depuis le premier
     * départ) ; sinon le trajet tel quel. Sans ce cumul, « Trajet repris » repartait de zéro à l'écran.
     */
    fun trajetAffiche(p: PasReprise?, brut: Trajet?): Trajet? {
        if (brut == null || !brut.active || p?.decision != Decision.Reprise) return brut
        return p.trajet?.trajet?.takeIf { it.active } ?: brut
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
        sharpAccelSeconds = a.sharpAccelSeconds + b.sharpAccelSeconds, firmBrakeSeconds = a.firmBrakeSeconds + b.firmBrakeSeconds,
        highRpmSeconds = a.highRpmSeconds + b.highRpmSeconds, fastSeconds = a.fastSeconds + b.fastSeconds,
        zeroTo100Seconds = listOfNotNull(a.zeroTo100Seconds, b.zeroTo100Seconds).minOrNull(),
        eightyTo120Seconds = listOfNotNull(a.eightyTo120Seconds, b.eightyTo120Seconds).minOrNull(),
    )
}

/**
 * Le suivi d'un arrêt à l'autre, gardé dans la [Memoire] (les autoradios arrêtent l'application à la coupure du
 * contact : l'arrêt se passe presque toujours application éteinte).
 *
 * Branchement (hôte, à côté de [SuiviTrajet]) :
 *   chaque vitesse OBD (avec la position du GPS) → [allure] ;
 *   chaque trajet fini vu (même au lancement)    → [trajetFini] ; vrai : déposer le geste « reprendre » ;
 *   chaque seconde                               → [pas] (avec `SuiviTrajet.enCours`, le guidage, la maison) ;
 *   un bouton de l'encart                        → [repond].
 */
class SuiviReprise(private val memoire: Memoire) {
    /** Le dernier trajet fini, cumulé, avec ce qu'on savait juste avant son arrêt. */
    private class Precedent(
        val cumul: TrajetCumule, val rapideA: Long?, val capFin: Double?, val position: PointGeo?,
        val vers: String?, val destination: PointGeo?, val guidageFin: Boolean, val arriveFin: Boolean, val dernierId: Long,
    )
    private enum class Mode { Attente, Question, Repris, Nouveau }
    private class Courant(
        val id: Long, var mode: Mode, val depuis: Long, var capApres: Double?,
        var defaut: Boolean = false, var questionA: Long? = null, var bandeauA: Long? = null,
        var envoye: Boolean = false, var dite: Boolean = false, var roulageMs: Long = 0,
    )

    private var precedent: Precedent? = null
    private var courant: Courant? = null
    /** Le trajet qui roule : sa dernière seconde à plus de 90 km/h, son dernier cap en roulant, sa dernière position. */
    private var rapideA: Long? = null
    private var capFin: Double? = null
    private var position: PointGeo? = null
    private var capDepuis: PointGeo? = null
    /** Le guidage du trajet qui roule : la dernière destination vue, encore active ou non, atteinte ou non. */
    private var vers: String? = null
    private var destination: PointGeo? = null
    private var guidageFin = false
    private var arriveFin = false
    private var allureGardeeA: Long? = null
    private var derniereAllureA: Long? = null

    init {
        precedent = memoire.lit(CLE_PRECEDENT)?.let(::litPrecedent)
        courant = memoire.lit(CLE_COURANT)?.let(::litCourant)
        memoire.lit(CLE_ALLURE)?.let(::litAllure)
    }

    /** Le dernier trajet fini, cumulé. */
    val dernier: TrajetCumule? get() = precedent?.cumul

    /** Une vitesse lue à l'instant [a] (km/h), avec le cap et la position du GPS s'ils sont connus. */
    fun allure(a: Long, vitesseKmh: Double?, cap: Double?, ici: PointGeo? = null) {
        val v = vitesseKmh?.takeIf { it.isFinite() } ?: return
        var change = false
        val p = ici?.takeIf { it.lat in -90.0..90.0 && it.lon in -180.0..180.0 }
        if (p != null) { position = p }
        // Le cap : celui du GPS s'il le donne, sinon entre deux positions assez éloignées.
        var c = cap?.takeIf { it.isFinite() }
        if (c == null && p != null) {
            val d = capDepuis
            if (d == null) capDepuis = p
            else if (Distance.metres(d, p) >= CAP_ECART_M) { if (v >= VITESSE_CAP) c = Distance.cap(d, p); capDepuis = p }
        }
        if (v > Reprise.VITESSE_RAPIDE_KMH) { if (rapideA == null) change = true; rapideA = a }
        if (v >= VITESSE_CAP && c != null) capFin = c
        courant?.takeIf { it.mode == Mode.Attente && it.capApres == null && v >= VITESSE_CAP_DEPART && c != null }?.let {
            it.capApres = c; gardeCourant()
        }
        // Le roulage pendant la question : au bout de 2 min, le choix par défaut s'applique.
        val avant = derniereAllureA
        derniereAllureA = a
        courant?.takeIf { it.mode == Mode.Question && v >= VITESSE_ROULE && avant != null }?.let { it.roulageMs += (a - avant!!).coerceIn(0, 5_000) }
        val g = allureGardeeA
        if (change || g == null || a - g >= GARDE_MS || a < g) gardeAllure(a)
    }

    /**
     * Un trajet que [SuiviTrajet] a fermé : il devient le précédent (cumulé au sien s'il était repris). Appelé aussi
     * pour un trajet déjà vu (au lancement de l'application) : sans effet. Vrai : la reprise de ce trajet n'avait pas
     * encore été dite au site, déposer le geste « reprendre ».
     */
    fun trajetFini(t: Trajet): Boolean {
        val p = precedent
        if (p != null && (t.id == p.dernierId || t.endMs <= p.cumul.trajet.endMs)) return false
        val fini = t.copy(active = false, paused = false, fuelRateLh = null, fuelL100 = null)
        val c = courant?.takeIf { it.id == t.id }
        val repris = c != null && c.mode == Mode.Repris && p != null
        val cumul = if (repris)
            TrajetCumule(Reprise.fusionne(p!!.cumul.trajet, fini), p.cumul.pauses + 1, p.cumul.pausesMs + max(0L, t.startMs - p.cumul.trajet.endMs))
        else TrajetCumule(fini, 0, 0)
        val envoyer = repris && !c!!.envoye
        precedent = Precedent(cumul, rapideA, capFin, position, vers, destination, guidageFin, arriveFin, t.id)
        courant = null
        rapideA = null; capFin = null; capDepuis = null; allureGardeeA = null; derniereAllureA = null
        vers = null; destination = null; guidageFin = false; arriveFin = false
        // La position reste : la voiture repartira d'ici.
        memoire.ecrit(CLE_PRECEDENT, ecritPrecedent(precedent!!))
        memoire.ecrit(CLE_COURANT, null)
        gardeAllure(null)
        return envoyer
    }

    /**
     * Un pas (chaque seconde). [enCours] : `SuiviTrajet.enCours` ; [guidage] : le guidage à l'instant ; [maison] : le
     * centre de la zone de la maison, nul s'il n'est pas connu ; [proposer] : le réglage.
     */
    fun pas(maintenant: Long, enCours: Trajet?, guidage: GuidageReprise, maison: PointGeo?, proposer: Boolean = true): PasReprise {
        if (enCours == null) return PasReprise(precedent?.cumul)
        noteGuidage(guidage)
        val p = precedent
        var c = courant
        if (c == null || c.id != enCours.id) {
            c = Courant(enCours.id, if (p == null) Mode.Nouveau else Mode.Attente, maintenant, null, envoye = true)
            courant = c
            gardeCourant()
        }
        val arret = if (p != null) enCours.startMs - p.cumul.trajet.endMs else 0L
        if (c.mode == Mode.Attente && p != null) {
            val s = situation(p, arret, guidage, c, maison, proposer, maintenant)
            when (Reprise.decide(s)) {
                Decision.Reprise -> { c.mode = Mode.Repris; c.bandeauA = maintenant; c.envoye = false }
                Decision.Question -> { c.mode = Mode.Question; c.questionA = maintenant; c.defaut = Reprise.defautReprise(s); c.roulageMs = 0 }
                Decision.Nouveau -> { c.mode = Mode.Nouveau; c.envoye = true }
                Decision.Attendre -> {}
            }
            if (c.mode != Mode.Attente) gardeCourant()
        }
        if (c.mode == Mode.Question) {
            val depuis = c.questionA ?: c.depuis
            val tenue = maintenant - depuis > QUESTION_TENUE_MS || maintenant < depuis || c.roulageMs > QUESTION_ROULAGE_MS
            if (tenue || !proposer) choisit(c, c.defaut, maintenant)
        }
        var envoyer = false
        val b = c.bandeauA
        val bandeauEnCours = b != null && maintenant - b in 0 until ANNULATION_MS
        if (c.mode == Mode.Repris && !c.envoye && !bandeauEnCours) { c.envoye = true; envoyer = true; gardeCourant() }
        var dire = false
        if (c.mode == Mode.Question && !c.dite) { c.dite = true; dire = true; gardeCourant() }

        val trajet = if (c.mode == Mode.Repris && p != null)
            TrajetCumule(Reprise.fusionne(p.cumul.trajet, enCours), p.cumul.pauses + 1, p.cumul.pausesMs + max(0L, arret))
        else TrajetCumule(enCours, 0, 0)
        val question = if (c.mode == Mode.Question && p != null)
            QuestionReprise((max(0L, arret) / 60_000).toInt(), p.cumul.trajet.distanceKm, p.vers?.takeIf { p.guidageFin && !p.arriveFin }, c.defaut) else null
        val bandeau = if (bandeauEnCours && (c.mode == Mode.Repris || c.mode == Mode.Nouveau)) BandeauReprise(c.mode == Mode.Repris, trajet.texte, ((ANNULATION_MS - (maintenant - b!!) + 999) / 1000).toInt()) else null
        val decision = when (c.mode) {
            Mode.Attente -> Decision.Attendre
            Mode.Question -> Decision.Question
            Mode.Repris -> Decision.Reprise
            Mode.Nouveau -> Decision.Nouveau
        }
        return PasReprise(trajet, question, envoyer, decision, bandeau, dire)
    }

    /**
     * Un bouton : la réponse à la question, ou un changement d'avis pendant la minute du bandeau ([reprendre] vrai :
     * le trajet continue le précédent). Faux : rien à changer (plus de question, minute passée).
     */
    fun repond(reprendre: Boolean, maintenant: Long): Boolean {
        val c = courant ?: return false
        val b = c.bandeauA
        val changeable = when (c.mode) {
            Mode.Question -> true
            Mode.Repris, Mode.Nouveau -> b != null && maintenant - b in 0 until ANNULATION_MS && !(c.mode == Mode.Repris && c.envoye)
            Mode.Attente -> false
        }
        if (!changeable || precedent == null) return false
        choisit(c, reprendre, maintenant)
        return true
    }

    /** « Oublier cet appareil » : tout s'en va. */
    fun oublie() {
        precedent = null; courant = null; rapideA = null; capFin = null; position = null; capDepuis = null
        vers = null; destination = null; guidageFin = false; arriveFin = false; allureGardeeA = null; derniereAllureA = null
        memoire.ecrit(CLE_PRECEDENT, null); memoire.ecrit(CLE_COURANT, null); memoire.ecrit(CLE_ALLURE, null)
    }

    private fun choisit(c: Courant, reprendre: Boolean, maintenant: Long) {
        c.mode = if (reprendre) Mode.Repris else Mode.Nouveau
        c.bandeauA = maintenant
        c.envoye = !reprendre
        gardeCourant()
    }

    private fun situation(p: Precedent, arret: Long, g: GuidageReprise, c: Courant, maison: PointGeo?, proposer: Boolean, maintenant: Long): Situation {
        val rapide = p.rapideA?.let { p.cumul.trajet.endMs - it in 0..Reprise.AVANT_ARRET_MS } ?: false
        val ici = p.position ?: position
        val arrive = p.arriveFin || (Reprise.pres(ici, p.destination) == true && (p.guidageFin || p.arriveFin))
        return Situation(
            arretMs = arret, guidageActif = g.actif && !g.arrive && g.destination != null && !memeLieu(g.destination, ici), rapideAvant = rapide,
            capAvant = p.capFin, capApres = c.capApres, aLaMaison = Reprise.pres(ici, maison),
            capAttenduFini = maintenant - c.depuis > ATTENTE_CAP_MS, guidageAvant = p.guidageFin && !p.arriveFin, arrive = arrive, proposer = proposer,
        )
    }

    /** Le guidage d'à présent vise l'endroit même où l'on est : c'est une arrivée, pas une raison de reprendre. */
    private fun memeLieu(d: PointGeo?, ici: PointGeo?) = Reprise.pres(d, ici) == true

    private fun noteGuidage(g: GuidageReprise) {
        var change = false
        if (g.destination != null && (g.destination != destination || g.nom != vers)) {
            if (destination != null && Reprise.pres(destination, g.destination) != true) arriveFin = false
            destination = g.destination; vers = g.nom; change = true
        }
        val actif = g.actif && g.destination != null
        if (actif != guidageFin) { guidageFin = actif; change = true }
        if (g.arrive && !arriveFin) { arriveFin = true; change = true }
        if (change) gardeAllure(allureGardeeA)
    }

    private fun gardeAllure(a: Long?) {
        val champs = listOf(
            rapideA ?: "", capFin ?: "", position?.lat ?: "", position?.lon ?: "", propre(vers), destination?.lat ?: "", destination?.lon ?: "",
            if (guidageFin) "1" else "", if (arriveFin) "1" else "",
        )
        memoire.ecrit(CLE_ALLURE, champs.joinToString("|"))
        allureGardeeA = a
    }

    private fun litAllure(texte: String) {
        val m = texte.split("|")
        rapideA = m.getOrNull(0)?.toLongOrNull()
        capFin = m.getOrNull(1)?.toDoubleOrNull()?.takeIf { it.isFinite() }
        position = point(m.getOrNull(2), m.getOrNull(3))
        vers = m.getOrNull(4)?.takeIf { it.isNotEmpty() }
        destination = point(m.getOrNull(5), m.getOrNull(6))
        guidageFin = m.getOrNull(7) == "1"
        arriveFin = m.getOrNull(8) == "1"
    }

    private fun gardeCourant() {
        val c = courant ?: return memoire.ecrit(CLE_COURANT, null)
        memoire.ecrit(
            CLE_COURANT,
            listOf(c.id, c.mode.name, c.depuis, c.capApres ?: "", if (c.defaut) "1" else "", c.questionA ?: "", c.bandeauA ?: "",
                if (c.envoye) "1" else "", if (c.dite) "1" else "").joinToString("|"),
        )
    }

    private fun ecritPrecedent(p: Precedent) = listOf(
        V2, p.cumul.pauses, p.cumul.pausesMs, p.rapideA ?: "", p.capFin ?: "", p.position?.lat ?: "", p.position?.lon ?: "",
        propre(p.vers), p.destination?.lat ?: "", p.destination?.lon ?: "", if (p.guidageFin) "1" else "", if (p.arriveFin) "1" else "",
        p.dernierId, GardeTrajet.encode(p.cumul.trajet),
    ).joinToString("|")

    private fun litPrecedent(texte: String): Precedent? = runCatching {
        if (texte.startsWith("$V2|")) {
            val m = texte.split("|", limit = 14)
            require(m.size == 14)
            val t = GardeTrajet.decode(m[13])!!.copy(active = false)
            val n = m[1].toInt().also { require(it >= 0) }
            Precedent(
                TrajetCumule(t, n, m[2].toLong()), m[3].takeIf { it.isNotEmpty() }?.toLong(), m[4].takeIf { it.isNotEmpty() }?.toDouble()?.also { require(it.isFinite()) },
                point(m[5], m[6]), m[7].takeIf { it.isNotEmpty() }, point(m[8], m[9]), m[10] == "1", m[11] == "1", m[12].toLong(),
            )
        } else {
            // L'ancienne forme (avant le 6 décembre 2026) : « pauses|ms|rapide|cap|trajet ».
            val m = texte.split("|", limit = 5)
            require(m.size == 5)
            val t = GardeTrajet.decode(m[4])!!.copy(active = false)
            val n = m[0].toInt().also { require(it >= 0) }
            Precedent(TrajetCumule(t, n, m[1].toLong()), m[2].takeIf { it.isNotEmpty() }?.toLong(), m[3].takeIf { it.isNotEmpty() }?.toDouble()?.also { require(it.isFinite()) },
                null, null, null, false, false, t.id)
        }
    }.getOrNull()

    private fun litCourant(texte: String): Courant? = runCatching {
        val m = texte.split("|")
        require(m.size == 4 || m.size == 9)
        fun l(i: Int) = m.getOrNull(i)?.takeIf { it.isNotEmpty() }
        Courant(
            m[0].toLong(), Mode.valueOf(m[1]), m[2].toLong(), l(3)?.toDouble(),
            defaut = l(4) == "1", questionA = l(5)?.toLong(), bandeauA = l(6)?.toLong(),
            // L'ancienne forme ne savait pas différer l'envoi : déjà envoyé.
            envoye = if (m.size == 4) true else l(7) == "1", dite = if (m.size == 4) true else l(8) == "1",
        )
    }.getOrNull()

    private fun point(lat: String?, lon: String?): PointGeo? {
        val a = lat?.toDoubleOrNull()?.takeIf { it in -90.0..90.0 } ?: return null
        val o = lon?.toDoubleOrNull()?.takeIf { it in -180.0..180.0 } ?: return null
        return PointGeo(a, o)
    }

    private fun propre(s: String?) = s.orEmpty().replace('|', ' ').replace('\n', ' ').take(80)

    companion object {
        const val CLE_PRECEDENT = "reprise.precedent"
        const val CLE_COURANT = "reprise.courant"
        const val CLE_ALLURE = "reprise.allure"
        private const val V2 = "v2"
        /** Au-dessus, le cap du GPS veut dire quelque chose. */
        const val VITESSE_CAP = 15.0
        /** Le cap du départ se prend une fois sorti du stationnement. */
        const val VITESSE_CAP_DEPART = 30.0
        /** Le cap entre deux positions : au moins cet écart. */
        const val CAP_ECART_M = 30.0
        /** Sans cap du départ au bout de 2 min, on décide sans lui. */
        const val ATTENTE_CAP_MS = 2 * 60_000L
        /** La question reste 10 min… */
        const val QUESTION_TENUE_MS = 10 * 60_000L
        /** … ou 2 min de roulage ; puis le choix par défaut. */
        const val QUESTION_ROULAGE_MS = 2 * 60_000L
        /** Au-dessus, la voiture roule (pour compter le roulage pendant la question). */
        const val VITESSE_ROULE = 10.0
        /** Le bandeau qui suit un choix, et le temps de changer d'avis : le geste « reprendre » part après. */
        const val ANNULATION_MS = 60_000L
        private const val GARDE_MS = 10_000L
    }
}
