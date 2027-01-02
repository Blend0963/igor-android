package work.igor.voiture.trajet

import work.igor.voiture.Horloge
import work.igor.voiture.Memoire
import work.igor.voiture.Mesure
import work.igor.voiture.PositionVoiture
import work.igor.voiture.Trajet
import work.igor.voiture.obd.PidRegistry
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Fait les trajets à partir des mesures : un trajet part quand le moteur tourne (régime au-dessus de
 * [REGIME_TOURNANT]) et finit après [PAUSE_MS] moteur arrêté, ou sans mesure (l'autoradio s'éteint souvent avec
 * le contact, avant qu'on ait vu le moteur s'arrêter). Un arrêt plus court (calage, arrêt minute) est une pause :
 * le trajet continue quand le moteur repart. Porté du `TripTracker` d'obd2mqtt, avec la garde du trajet en cours
 * (`TripStore`, et ce que faisait le service autour) dans la [Memoire].
 *
 * [recoit], [tic] et [termine] rendent le trajet **qui vient de se fermer**, une seule fois : c'est lui qui part
 * dans la file d'envoi. Un trajet gardé retrouvé trop tard au démarrage (application arrêtée plus longtemps que la
 * pause) est fermé là où il s'était arrêté et rendu au premier [tic] ou [recoit] : il n'est jamais perdu.
 *
 * Le GPS de la voiture ([position]) comble les silences de l'adaptateur : les kilomètres d'une coupure et ceux roulés
 * avant qu'il réponde comptent, et un trajet ne se coupe pas tant que la voiture roule.
 *
 * Les heures sont celles des mesures ([Mesure.a]) ; [horloge] ne sert qu'au démarrage et à [tic]. [ecoule] (le temps
 * depuis l'allumage) dit quand l'heure de l'autoradio vient d'être corrigée : le trajet suit, au lieu d'être coupé.
 * Pas fait pour plusieurs fils : l'appeler depuis une seule coroutine.
 */
class SuiviTrajet(private val memoire: Memoire, private val horloge: Horloge, private val ecoule: (() -> Long)? = null) {
    private val gps = RouleGps()
    private var ecartHorloge: Long? = null
    /** La dernière preuve que la voiture vit : une mesure, ou le GPS qui roule. */
    private val activite: Long get() = max(derniereMesureMs, gps.rouleA ?: 0)

    private var courant: Constructeur? = null
    private var derniereMesureMs = 0L
    private var moteurArreteDepuisMs: Long? = null
    /** Les tensions des dernières secondes avant le départ du moteur, pour le creux au démarreur. */
    private val tensions = ArrayDeque<Pair<Long, Double>>()
    /** Les dernières valeurs lues, toutes mesures confondues. */
    private val valeurs = mutableMapOf<Int, Double>()
    /** Et leur heure : une valeur ancienne ne prouve rien sur maintenant. */
    private val luesA = mutableMapOf<Int, Long>()
    private val aRendre = ArrayDeque<Trajet>()
    private var gardeA: Long? = null

    /** Le dernier trajet fini, à montrer jusqu'au départ du suivant (avec les meilleurs temps d'aujourd'hui). */
    var dernier: Trajet? = null
        get() = field?.let(::avecMeilleurs)
        private set

    /** Le trajet en cours (à l'heure de la dernière mesure), null entre deux trajets. */
    val enCours: Trajet?
        get() = courant?.let { c -> c.trajet(activite, active = true, enPause = moteurArreteDepuisMs != null, plusKm = if (c.muet(activite)) gps.km else 0.0) }?.let(::avecMeilleurs)

    /** Les meilleurs 0-100 et 80-120 de la voiture, d'un trajet à l'autre (gardés dans la [Memoire]). */
    private var meilleur0100: Double? = memoire.lit(CLE_MEILLEUR_0100)?.toDoubleOrNull()?.takeIf { it > 0 }
    private var meilleur80120: Double? = memoire.lit(CLE_MEILLEUR_80120)?.toDoubleOrNull()?.takeIf { it > 0 }

    private fun avecMeilleurs(t: Trajet) = t.copy(best0to100Seconds = meilleur0100, best80to120Seconds = meilleur80120)

    /** Un chrono vient d'être mesuré : il devient le meilleur s'il bat l'ancien. */
    private fun retientMeilleurs(c: Constructeur) {
        c.zeroCent?.let { s ->
            if (meilleur0100.let { it == null || s < it }) { meilleur0100 = s; memoire.ecrit(CLE_MEILLEUR_0100, s.toString()) }
        }
        c.quatreVingtCentVingt?.let { s ->
            if (meilleur80120.let { it == null || s < it }) { meilleur80120 = s; memoire.ecrit(CLE_MEILLEUR_80120, s.toString()) }
        }
    }

    init {
        // L'application a été arrêtée avec le contact pendant un arrêt : le trajet continue s'il est encore dans la pause
        memoire.lit(CLE)?.let(GardeTrajet::decode)?.let { garde ->
            if (horloge.maintenant() - garde.endMs in 0..PAUSE_MS) {
                courant = Constructeur.depuis(garde)
                derniereMesureMs = garde.endMs
                moteurArreteDepuisMs = garde.endMs
                gardeA = garde.endMs
            } else {
                // Trop tard (ou l'heure a reculé) : il s'est fini là où il s'était arrêté
                courant = Constructeur.depuis(garde)
                ferme(garde.endMs)
            }
        }
        if (courant == null) memoire.ecrit(CLE, null)
    }

    /** Une mesure lue. Rend le trajet qui vient de se fermer, s'il y en a un. */
    fun recoit(m: Mesure): Trajet? {
        remetALHeure(m.a)
        // Plus de mesure depuis longtemps, et la voiture ne roulait plus : ce trajet s'est fini là
        if (courant != null && m.a - activite > PAUSE_MS) ferme(activite)
        derniereMesureMs = m.a
        valeurs[m.pid] = m.valeur
        luesA[m.pid] = m.a

        if (m.pid == PidRegistry.ADAPTER_VOLTAGE) {
            tensions.addLast(m.a to m.valeur)
            while (tensions.first().first < m.a - FENETRE_DEMARREUR_MS) tensions.removeFirst()
        }

        if (m.pid == REGIME) {
            if (m.valeur >= REGIME_TOURNANT) {
                moteurArreteDepuisMs = null
                if (courant == null) part(m.a)
            } else {
                val depuis = moteurArreteDepuisMs ?: m.a.also { moteurArreteDepuisMs = it }
                if (courant != null && m.a - depuis >= PAUSE_MS) ferme(depuis)
            }
        }
        courant?.let { c ->
            if (m.pid == VITESSE) c.avantVitesse(m.valeur, m.a)
            c.recoit(m.pid, m.valeur, m.a, valeurs, luesA)
            if (m.pid == VITESSE) { c.comble(m.a, if (gps.suivi) gps.prend() else null); retientMeilleurs(c) }
        }
        garde(m.a)
        return aRendre.removeFirstOrNull()
    }

    /** Où est la voiture, d'après son propre GPS. */
    fun position(p: PositionVoiture) {
        gps.recoit(p)
        if (gps.rouleA == p.a) moteurArreteDepuisMs = null
    }

    /** L'heure de l'autoradio a sauté (mise à l'heure après l'allumage) : le trajet en cours saute avec elle. */
    private fun remetALHeure(a: Long) {
        val ecart = a - (ecoule ?: return)()
        val saut = ecart - (ecartHorloge ?: ecart)
        ecartHorloge = if (abs(saut) > SAUT_MS || ecartHorloge == null) ecart else ecartHorloge
        if (abs(saut) <= SAUT_MS) return
        courant?.decale(saut)
        derniereMesureMs += saut
        moteurArreteDepuisMs = moteurArreteDepuisMs?.plus(saut)
        gps.decale(saut)
        tensions.clear(); luesA.clear(); gardeA = null
    }

    /** À appeler de temps en temps, même sans mesure (liaison coupée) : ferme le trajet resté sans mesure plus que la pause. */
    fun tic(): Trajet? {
        if (courant != null && horloge.maintenant() - activite > PAUSE_MS) ferme(activite)
        return aRendre.removeFirstOrNull()
    }

    /** L'arrêt demandé par l'utilisateur : ferme le trajet en cours à la dernière mesure. */
    fun termine(): Trajet? {
        if (courant != null) ferme(activite)
        return aRendre.removeFirstOrNull()
    }

    /**
     * « Oublier cet appareil » : le trajet en cours, sa copie gardée et le dernier trajet s'en vont sans être rendus
     * (ils ne partiront pas vers un autre site). Si le moteur tourne, un trajet neuf part à la mesure suivante.
     */
    fun oublie() {
        courant = null
        dernier = null
        aRendre.clear()
        moteurArreteDepuisMs = null
        gardeA = null
        gps.prend()
        memoire.ecrit(CLE, null)
    }

    private fun part(a: Long) {
        // Le démarreur tire la batterie vers le bas une seconde ou deux juste avant que le moteur tourne
        val creux = tensions.minOfOrNull { it.second }?.takeIf { it < CREUX_MAX_V }
        // L'adaptateur répond souvent après le départ : ce que le GPS a déjà vu rouler est du même trajet
        val debut = gps.debut?.takeIf { it < a && gps.km >= DEPART_MIN_KM && a - (gps.rouleA ?: 0) <= PAUSE_MS }
        val km = gps.prend()
        courant = if (debut == null) Constructeur(a, creux) else Constructeur(debut, creux).apply { ajoute(km, a - debut) }
    }

    private fun ferme(fin: Long) {
        val c = courant ?: return
        if (c.muet(fin)) c.ajoute(gps.prend(), fin - derniereMesureMs)
        courant = null
        moteurArreteDepuisMs = null
        gardeA = null
        memoire.ecrit(CLE, null)
        // Quelques secondes de ralenti ne font pas un trajet (moteur lancé puis coupé, raté de l'adaptateur)
        val fini = c.trajet(max(fin, c.departMs), active = false)
        if (fini.distanceKm >= TRAJET_MIN_KM || fini.durationSeconds >= TRAJET_MIN_SECONDES) {
            dernier = fini
            aRendre.addLast(fini)
        }
    }

    /** Le trajet en cours est gardé toutes les quelques secondes (peu coûteux), oublié une fois fini. */
    private fun garde(a: Long) {
        val c = courant ?: return
        val precedent = gardeA
        if (precedent == null || a - precedent >= GARDE_MS || a < precedent) {
            memoire.ecrit(CLE, GardeTrajet.encode(c.trajet(a, active = true)))
            gardeA = a
        }
    }

    private class Constructeur(var departMs: Long, val creuxDemarreur: Double?, val id: Long = departMs) {
        var distanceKm = 0.0
        /** Les kilomètres dont la consommation n'a pas été lue : ils comptent à la moyenne du trajet. */
        private var kmSansLitres = 0.0
        var secondesRoulees = 0.0
        var secondesRalenti = 0.0
        var vitesseMax = 0.0
        var regimeMax = 0.0
        var eauMax: Double? = null
        var litres = 0.0
        var accelerations = 0
        var freinages = 0
        var surregimes = 0
        var surregimesAFroid = 0
        var secondesVives = 0.0
        var secondesAppuyees = 0.0
        var secondesHautRegime = 0.0
        var secondesRapides = 0.0
        var zeroCent: Double? = null
        var quatreVingtCentVingt: Double? = null
        var debitLh: Double? = null

        private var derniereVitesse: Pair<Long, Double>? = null
        private var dernierDebitMs: Long? = null
        private var derniereAccelerationMs: Long? = null
        private var dernierFreinageMs: Long? = null
        private var enSurregime = false
        private var enSurregimeAFroid = false
        /** 0-100 : l'instant où la voiture a quitté l'arrêt, oublié si elle ralentit en route. */
        private val lance = Elan()
        /** 80-120 : l'instant du passage à 80 km/h. */
        private val depuis80 = Elan()
        /** La vitesse d'il y a une seconde ou plus, pour mesurer les accélérations sur une fenêtre stable. */
        private val fenetre = ArrayDeque<Pair<Long, Double>>()

        private var trou: Triple<Long, Double, Double>? = null

        /** La dernière vitesse lue est trop ancienne : le GPS parle à sa place. */
        fun muet(a: Long): Boolean = a - (derniereVitesse?.first ?: departMs) > TROU_MAX_S * 1000

        fun ajoute(km: Double, ms: Long) {
            if (km <= 0) return
            distanceKm += km; kmSansLitres += km
            secondesRoulees += ms.coerceAtLeast(0) / 1000.0
        }

        /** La vitesse [v] arrive en [t] : y avait-il un trou avant elle ? */
        fun avantVitesse(v: Double, t: Long) {
            trou = derniereVitesse?.takeIf { t - it.first > TROU_MAX_S * 1000 }?.let { Triple(t - it.first, it.second, v) }
        }

        /** Le trou, comblé par le GPS ([km] ; null : il ne suivait pas), sinon par la vitesse de part et d'autre s'il est court. */
        fun comble(t: Long, km: Double?) {
            val (ms, v0, v1) = trou ?: return
            trou = null
            if (km != null) ajoute(km, ms)
            else if (ms <= TROU_COURT_MS && v0 >= TROU_KMH && v1 >= TROU_KMH) ajoute((v0 + v1) / 2 * ms / 3_600_000.0, ms)
        }

        fun decale(ms: Long) {
            departMs += ms
            derniereVitesse = derniereVitesse?.let { it.first + ms to it.second }
            dernierDebitMs = dernierDebitMs?.plus(ms)
            derniereAccelerationMs = null; dernierFreinageMs = null
            fenetre.clear(); lance.annule(); depuis80.annule()
        }

        fun recoit(pid: Int, valeur: Double, t: Long, valeurs: Map<Int, Double>, luesA: Map<Int, Long>) {
            when (pid) {
                VITESSE -> vitesse(valeur, t, valeurs)
                REGIME -> {
                    regimeMax = max(regimeMax, valeur)
                    val eau = valeurs[EAU]
                    val froid = eau != null && eau < MOTEUR_FROID_C
                    // Chaque dépassement compte une fois, pas chaque mesure au-dessus du seuil
                    if (valeur > SURREGIME) { if (!enSurregime) surregimes++; enSurregime = true }
                    else if (valeur < SURREGIME - 300) enSurregime = false
                    if (froid && valeur > SURREGIME_A_FROID) { if (!enSurregimeAFroid) surregimesAFroid++; enSurregimeAFroid = true }
                    else if (valeur < SURREGIME_A_FROID - 300) enSurregimeAFroid = false
                }
                EAU -> eauMax = max(eauMax ?: valeur, valeur)
                DEBIT_AIR -> debitAir(valeur, t, valeurs, injectionCoupee(t, valeurs, luesA))
            }
        }

        private fun vitesse(v: Double, t: Long, valeurs: Map<Int, Double>) {
            val avant = derniereVitesse
            derniereVitesse = t to v
            vitesseMax = max(vitesseMax, v)
            val acceleration = evenements(t, v)
            if (avant != null) {
                val dt = (t - avant.first) / 1000.0
                if (dt in 0.0..TROU_MAX_S) {
                    distanceKm += (avant.second + v) / 2 * dt / 3600
                    val moteurTourne = (valeurs[REGIME] ?: 0.0) >= REGIME_TOURNANT
                    if (v < 1 && avant.second < 1) { if (moteurTourne) secondesRalenti += dt } else secondesRoulees += dt
                    chronos(avant.first, avant.second, t, v)
                    if (acceleration != null && acceleration > ACCELERATION_VIVE) secondesVives += dt
                    if (acceleration != null && acceleration < -FREINAGE_APPUYE) secondesAppuyees += dt
                    if (v >= 1 && (valeurs[REGIME] ?: 0.0) > HAUT_REGIME) secondesHautRegime += dt
                    if ((avant.second + v) / 2 > RAPIDE_KMH) secondesRapides += dt
                }
            }
        }

        /** Compte les événements brusques ; rend l'accélération sur la dernière seconde (m/s²), null sans fenêtre stable. */
        private fun evenements(t: Long, v: Double): Double? {
            fenetre.addLast(t to v)
            while (fenetre.size > 2 && t - fenetre[1].first >= 1000) fenetre.removeFirst()
            val (t0, v0) = fenetre.first()
            val dt = (t - t0) / 1000.0
            if (dt < 0.8 || dt > 3) return null
            val acceleration = (v - v0) / 3.6 / dt  // m/s²
            if (acceleration > ACCELERATION_BRUSQUE && passe(derniereAccelerationMs, t)) { accelerations++; derniereAccelerationMs = t }
            if (acceleration < -FREINAGE_BRUSQUE && passe(dernierFreinageMs, t)) { freinages++; dernierFreinageMs = t }
            return acceleration
        }

        private fun passe(dernier: Long?, t: Long) = dernier == null || t - dernier > ANTI_REBOND_MS

        /** 0-100 et 80-120 km/h ; l'instant de passage est interpolé entre deux mesures. */
        private fun chronos(t0: Long, v0: Double, t1: Long, v1: Double) {
            fun passage(cible: Double) = t0 + (t1 - t0) * ((cible - v0) / (v1 - v0))

            if (v1 <= ARRET_KMH) lance.annule()
            else if (v0 <= ARRET_KMH) lance.part(passage(ARRET_KMH), v1)
            lance.departMs?.let { depart ->
                // Pied levé : pas un départ à fond (un passage de vitesse, court et peu profond, est toléré)
                if (!lance.suit(t1, v1)) lance.annule()
                else if (v0 < 100 && v1 >= 100) {
                    val s = (passage(100.0) - depart) / 1000
                    zeroCent = min(zeroCent ?: s, s)
                    lance.annule()
                }
            }

            if (depuis80.departMs == null && v0 < 80 && v1 >= 80) depuis80.part(passage(80.0), v1)
            depuis80.departMs?.let { depart ->
                if (!depuis80.suit(t1, v1)) depuis80.annule()
                else if (v0 < 120 && v1 >= 120) {
                    val s = (passage(120.0) - depart) / 1000
                    quatreVingtCentVingt = min(quatreVingtCentVingt ?: s, s)
                    depuis80.annule()
                }
            }
        }

        /** Pied levé, moteur entraîné par la voiture : le calculateur coupe l'injection. Seulement sur des mesures de l'instant. */
        private fun injectionCoupee(t: Long, valeurs: Map<Int, Double>, luesA: Map<Int, Long>): Boolean {
            fun frais(pid: Int) = valeurs[pid]?.takeIf { t - (luesA[pid] ?: return null) in 0..COUPURE_FRAIS_MS }
            return (frais(CHARGE) ?: return false) <= COUPURE_CHARGE && (frais(REGIME) ?: return false) > COUPURE_REGIME && (frais(VITESSE) ?: return false) > COUPURE_KMH
        }

        /**
         * Le gazole d'après le débit d'air : carburant = air / rapport air-carburant. La sonde lambda à large bande
         * donne le rapport quand elle n'est pas saturée (λ < 1,95) ; sinon il est estimé d'après la charge (très
         * pauvre au ralenti, environ 20:1 à pleine charge). À ±15 % près ; le carnet corrige d'après les pleins.
         */
        private fun debitAir(grammesParSeconde: Double, t: Long, valeurs: Map<Int, Double>, coupee: Boolean) {
            val lambda = valeurs[PidRegistry.LAMBDA]
            val charge = valeurs[CHARGE] ?: 30.0
            val rapport = if (lambda != null && lambda in 0.7..1.95) STOECHIOMETRIE_GAZOLE * lambda
            else max(18.0, 75 - 0.55 * charge)
            val carburant = if (!coupee && (valeurs[REGIME] ?: 0.0) >= REGIME_TOURNANT) grammesParSeconde / rapport else 0.0
            debitLh = carburant * 3600 / GAZOLE_G_PAR_L
            dernierDebitMs?.let { avant ->
                val dt = (t - avant) / 1000.0
                if (dt in 0.0..TROU_MAX_S) litres += carburant * dt / GAZOLE_G_PAR_L
            }
            dernierDebitMs = t
        }

        fun trajet(a: Long, active: Boolean, enPause: Boolean = false, plusKm: Double = 0.0): Trajet {
            val lus = distanceKm - kmSansLitres
            val sans = if (lus >= 1 && litres > 0) (kmSansLitres + plusKm) * litres / lus else 0.0
            val vitesse = derniereVitesse?.second ?: 0.0
            val debit = if (active) debitLh else null
            return Trajet(
                id = id, active = active, startMs = departMs, endMs = a,
                distanceKm = distanceKm + plusKm, drivingSeconds = secondesRoulees, idleSeconds = secondesRalenti,
                maxSpeedKmh = vitesseMax, maxRpm = regimeMax, maxCoolantC = eauMax, fuelLitres = litres + sans,
                harshAccelerations = accelerations, harshBrakings = freinages,
                overRevs = surregimes, coldOverRevs = surregimesAFroid, crankVoltage = creuxDemarreur,
                zeroTo100Seconds = zeroCent, eightyTo120Seconds = quatreVingtCentVingt,
                fuelRateLh = debit,
                fuelL100 = if (debit != null && vitesse >= 5) debit / vitesse * 100 else null,
                paused = enPause,
                sharpAccelSeconds = secondesVives, firmBrakeSeconds = secondesAppuyees,
                highRpmSeconds = secondesHautRegime, fastSeconds = secondesRapides,
            )
        }

        companion object {
            fun depuis(t: Trajet) = Constructeur(t.startMs, t.crankVoltage, t.id).apply {
                distanceKm = t.distanceKm
                secondesRoulees = t.drivingSeconds
                secondesRalenti = t.idleSeconds
                vitesseMax = t.maxSpeedKmh
                regimeMax = t.maxRpm
                eauMax = t.maxCoolantC
                litres = t.fuelLitres
                accelerations = t.harshAccelerations
                freinages = t.harshBrakings
                surregimes = t.overRevs
                surregimesAFroid = t.coldOverRevs
                zeroCent = t.zeroTo100Seconds
                quatreVingtCentVingt = t.eightyTo120Seconds
                secondesVives = t.sharpAccelSeconds
                secondesAppuyees = t.firmBrakeSeconds
                secondesHautRegime = t.highRpmSeconds
                secondesRapides = t.fastSeconds
            }
        }
    }

    /**
     * Une montée en vitesse chronométrée. Un passage de vitesse fait baisser la vitesse un instant : une baisse d'au
     * plus [BAISSE_MAX_KMH] sous la pointe, pendant au plus [BAISSE_MAX_MS], ne rompt pas l'élan ; au-delà, c'est le
     * pied levé.
     */
    internal class Elan {
        var departMs: Double? = null
            private set
        private var pointe = 0.0
        private var baisseDepuis: Long? = null

        fun part(depart: Double, v: Double) { departMs = depart; pointe = v; baisseDepuis = null }
        fun annule() { departMs = null; pointe = 0.0; baisseDepuis = null }

        /** La vitesse [v] à l'instant [t] ; false : l'élan est rompu. */
        fun suit(t: Long, v: Double): Boolean {
            if (v >= pointe) { pointe = v; baisseDepuis = null; return true }
            if (v < pointe - BAISSE_MAX_KMH) return false
            val depuis = baisseDepuis ?: t.also { baisseDepuis = it }
            return t - depuis <= BAISSE_MAX_MS
        }
    }

    companion object {
        /** La clé du trajet en cours dans la [Memoire]. */
        const val CLE = "trajet.enCours"
        /** Les meilleurs temps de la voiture : ils restent quand l'appareil est oublié (ils sont de la voiture). */
        const val CLE_MEILLEUR_0100 = "trajet.meilleur.0100"
        const val CLE_MEILLEUR_80120 = "trajet.meilleur.80120"
        /** Le passage de vitesse toléré pendant un chrono. */
        const val BAISSE_MAX_KMH = 8.0
        const val BAISSE_MAX_MS = 1_500L

        private const val VITESSE = 0x0D
        private const val REGIME = 0x0C
        private const val CHARGE = 0x04
        private const val EAU = 0x05
        private const val DEBIT_AIR = 0x10

        const val REGIME_TOURNANT = 300.0
        /** Le plus long arrêt (moteur coupé ou sans mesure) qui ne finit pas le trajet ; la même valeur côté carnet. */
        const val PAUSE_MS = 3 * 60_000L
        const val GARDE_MS = 10_000L
        private const val FENETRE_DEMARREUR_MS = 20_000L
        /** Au-dessus, la batterie n'a pas plongé : le démarrage n'a pas été vu (l'application s'est connectée après). */
        private const val CREUX_MAX_V = 11.8
        private const val TRAJET_MIN_KM = 0.3
        private const val TRAJET_MIN_SECONDES = 120.0
        /** Un trou plus long entre deux mesures n'est pas intégré (la liaison était perdue). */
        private const val TROU_MAX_S = 5.0
        /** Sans GPS, la vitesse de part et d'autre comble un trou d'une minute au plus, et seulement en roulant. */
        private const val TROU_COURT_MS = 60_000L
        private const val TROU_KMH = 15.0
        private const val DEPART_MIN_KM = 0.1
        private const val SAUT_MS = 60_000L

        const val ACCELERATION_BRUSQUE = 2.7   // m/s² : un 2.0 HDi à fond fait environ 3
        const val FREINAGE_BRUSQUE = 3.5       // m/s²
        /** La conduite vive, comptée en temps pour la note : une estimation, à caler sur de vrais trajets. */
        const val ACCELERATION_VIVE = 1.5      // m/s² : 0 à 100 km/h en moins de 19 s
        const val FREINAGE_APPUYE = 2.5        // m/s²
        const val HAUT_REGIME = 2_800.0        // tr/min : un diesel est économe entre 1 500 et 2 500
        const val RAPIDE_KMH = 130.0
        private const val ANTI_REBOND_MS = 3_000L
        const val SURREGIME = 3_800.0
        const val SURREGIME_A_FROID = 2_500.0
        const val MOTEUR_FROID_C = 60.0
        private const val ARRET_KMH = 3.0

        /** L'injection coupée (croquis 245) : charge nulle ou presque, au-dessus du ralenti, en roulant. */
        const val COUPURE_CHARGE = 2.0
        const val COUPURE_REGIME = 1_100.0
        const val COUPURE_KMH = 15.0
        private const val COUPURE_FRAIS_MS = 3_000L

        private const val STOECHIOMETRIE_GAZOLE = 14.5
        private const val GAZOLE_G_PAR_L = 832.0
    }
}
