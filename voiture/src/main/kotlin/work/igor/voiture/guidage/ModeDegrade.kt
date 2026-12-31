package work.igor.voiture.guidage

import work.igor.commun.guidage.frise.*

import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.PrixPeages
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.explorer.guidage.Guide
import work.igor.commun.explorer.guidage.Parcours
import work.igor.commun.explorer.guidage.Radar
import work.igor.commun.explorer.guidage.Releve
import work.igor.commun.explorer.guidage.Virage
import work.igor.commun.guidage.DestinationTrame
import work.igor.commun.guidage.EtapeReste
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.RadarTrame
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.RouteTrame
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.VirageTrame
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/*
 * Le mode dégradé (classe CarRelay de l'original) : le téléphone muet en plein guidage, l'autoradio demande
 * l'itinéraire à Igor vers la même destination (mêmes étapes), sans carte, et guide sur son propre GPS, la position
 * prolongée avec la vitesse OBD entre deux relevés (10 s au plus). Distances « ≈ », annonces un peu plus tôt.
 *
 * Pur et sans réseau : `pas(…)` (chaque seconde) rend l'état, les DEMANDES à faire au réseau et les phrases à dire ;
 * l'hôte fait les demandes par [ServicesRelais] et rend les réponses par `itineraireRecu` / `radarsRecus`
 * (ou appelle `sert(…)`, qui fait les deux). Il réemploie `Parcours` (place sur la trace, prochain virage, reste)
 * et `Guide` (ce qui reste, l'heure de l'étape, la limite de la route) de `commun`.
 *
 * Services d'igor-geo qu'il lui faut, par la porte signée `/site/app/geo/` :
 *   - `route { from, to, via, avoid: [], route_type: "fastest", heading }` → l'itinéraire (trace, étapes, bouchons, péages) ;
 *   - `car_cameras { latitude, longitude, radius_km: 20 }` → la liste officielle des radars autour de la voiture.
 */

enum class SorteRelais { Virage, Reprise, Arrivee }

/** Une phrase du mode dégradé (à passer par [Parole.relais]). */
data class PhraseRelais(val texte: String, val sorte: SorteRelais)

sealed interface DemandeRelais {
    /** `route` : de [de] (déjà projeté de 2 s vers l'avant si la voiture roule) vers [vers] par [etapes] ; [cap] si la voiture roule. */
    data class Itineraire(val de: PointGeo, val vers: PointGeo, val etapes: List<PointGeo>, val cap: Int?, val pour: DestinationTrame) : DemandeRelais
    /** `car_cameras` autour de [autour]. */
    data class Radars(val autour: PointGeo, val rayonKm: Int = 20) : DemandeRelais
}

/** Les appels réseau du mode dégradé, fournis par l'assembleur. Nul : la demande a échoué. */
interface ServicesRelais {
    suspend fun itineraire(d: DemandeRelais.Itineraire): Itineraire?
    suspend fun radars(d: DemandeRelais.Radars): List<Radar>?
}

data class PasRelais(
    /** À donner à [Ambiance.relais]. */
    val etat: EtatRelais,
    val demandes: List<DemandeRelais> = emptyList(),
    val phrases: List<PhraseRelais> = emptyList(),
    /** Arrivé (à moins de 40 m) : le relais est fini ; l'hôte vide la destination ([EtatGuidage.arrete]). */
    val arrive: Boolean = false,
)

class ModeDegrade {
    private var pour: DestinationTrame? = null
    private var finiPour: DestinationTrame? = null
    private var parcours: Parcours? = null
    private var guide: Guide? = null
    private var virages: List<Virage> = emptyList()
    private var occupe = false
    private var demandeA = 0L
    private var echec = false
    private var repris = false
    private var repriseADire = false
    private val dits = mutableSetOf<String>()
    private val montres = mutableSetOf<Int>()
    private var segment = 1
    private var releveVu: Long? = null
    private var releveALong = 0.0
    private var releveA = 0L
    private var horsRoute = 0
    private var radars: List<Pair<Double, Radar>>? = null
    private var radarsDe: PointGeo? = null
    private var radarsOccupe = false
    private var seq = 0L

    /** Le relais guide (un itinéraire est là). */
    val actif: Boolean get() = parcours != null

    private fun vitesse(releve: Releve?, obdKmh: Double?): Double = obdKmh?.takeIf { it.isFinite() }?.let { max(0.0, it / 3.6) } ?: max(0.0, releve?.vitesse ?: 0.0)

    private fun demande(d: DestinationTrame, releve: Releve?, v: Double, maintenant: Long): DemandeRelais.Itineraire? {
        releve ?: return null
        occupe = true; demandeA = maintenant
        // Le départ projeté de 2 s vers l'avant (80 m au plus) quand la voiture roule.
        val de = if (v > 3 && releve.cap != null) Geodesie.projette(releve.point, releve.cap!!, min(80.0, v * 2)) else releve.point
        return DemandeRelais.Itineraire(de, PointGeo(d.lat, d.lon), d.etapes.map { PointGeo(it.lat, it.lon) },
            if (v > 2 && releve.cap != null) ((releve.cap!!.roundToInt() % 360) + 360) % 360 else null, d)
    }

    private fun arrete() {
        parcours = null; guide = null; virages = emptyList(); pour = null; occupe = false; radars = null; radarsDe = null; radarsOccupe = false
    }

    /**
     * Un pas (chaque seconde). [voulu] : [VueGuidage.relaisVoulu] (nul : le relais s'arrête) ; [releve] : le dernier
     * relevé du GPS de l'autoradio ; [vitesseObdKmh] : la vitesse OBD (sinon celle du relevé).
     */
    fun pas(voulu: DestinationTrame?, releve: Releve?, vitesseObdKmh: Double?, maintenant: Long): PasRelais {
        if (voulu == null) { arrete(); finiPour = null; return PasRelais(EtatRelais.Inactif) }
        if (voulu == finiPour) return PasRelais(EtatRelais.Inactif)
        val v = vitesse(releve, vitesseObdKmh)
        if (pour != voulu) {
            // Une fois par destination.
            arrete(); pour = voulu; echec = false; repris = false; repriseADire = false; dits.clear(); montres.clear()
            val d = demande(voulu, releve, v, maintenant)
            if (d == null) { echec = true; return PasRelais(EtatRelais.Echec) }
            return PasRelais(EtatRelais.Calcule, listOf(d))
        }
        val p = parcours ?: return PasRelais(if (echec) EtatRelais.Echec else EtatRelais.Calcule)
        val demandes = mutableListOf<DemandeRelais>()
        val phrases = mutableListOf<PhraseRelais>()
        if (repriseADire) {
            repriseADire = false
            phrases += PhraseRelais("Le téléphone ne guide plus. Je reprends le guidage vers ${nom(voulu) ?: "votre destination"}.", SorteRelais.Reprise)
        }
        // Hors de la route : redemandé, une fois par minute au plus.
        if (horsRoute >= 2 && !occupe && maintenant - demandeA > 60_000) { horsRoute = 0; demande(voulu, releve, v, maintenant)?.let { demandes += it } }

        // Où est la voiture le long de la route, prolongée avec la vitesse entre deux relevés (10 s au plus).
        if (releve != null && releve.instant != releveVu) {
            releveVu = releve.instant
            p.place(releve.point, segment, releve.cap?.takeIf { v > 2.0 }, releveALong)?.let { pl ->
                segment = pl.segment; releveALong = pl.a; releveA = maintenant
                horsRoute = if (pl.ecart > max(60.0, (releve.precision ?: 0.0) * 1.5)) horsRoute + 1 else 0
            } ?: run { horsRoute = 0 }
        }
        val a = min(p.total, releveALong + v * min(10.0, (maintenant - releveA) / 1000.0))
        val reste = max(0.0, p.total - a)
        val i = virages.indexOfFirst { it.a > a + 8 && !it.consigne.manoeuvre.startsWith("ARRIVE") }
        val prochain = virages.getOrNull(i)
        val apres = if (i >= 0) virages.getOrNull(i + 1) else null
        val dn = prochain?.let { it.a - a } ?: reste
        val nomDest = nom(voulu)

        if (prochain == null && reste < 40) {
            if (dits.add("arr")) phrases += PhraseRelais("Vous êtes arrivé" + (nomDest?.let { ", $it" } ?: ""), SorteRelais.Arrivee)
            arrete(); finiPour = voulu
            return PasRelais(EtatRelais.Inactif, phrases = phrases, arrive = true)
        }

        // Les mots, un peu plus tôt que ceux du téléphone (le relevé vient tard).
        if (prochain == null) {
            if (reste < 60 && dits.add("arr")) phrases += PhraseRelais("Vous êtes arrivé" + (nomDest?.let { ", $it" } ?: ""), SorteRelais.Arrivee)
        } else {
            val loin = if (v > 22) 1500.0 else if (v > 12) 800.0 else 500.0
            val pres = max(150.0, v * 9)
            val ph = court(prochain)
            if (dn <= pres) { if (dits.add("${i}n")) { dits += "${i}f"; phrases += PhraseRelais(ph, SorteRelais.Virage) } }
            else if (dn <= loin && dits.add("${i}f")) phrases += PhraseRelais("Dans ${dite(dn)}, ${Mots.minuscule(ph)}", SorteRelais.Virage)
        }

        // La même règle que le téléphone : le virage montré environ 12 s avant, « Continuez » jusque-là.
        if (prochain != null && dn <= devoile(v)) montres += i
        val tu = prochain != null && i !in montres
        val puis = if (!tu && prochain != null && apres != null && !apres.consigne.manoeuvre.startsWith("ARRIVE") && apres.a - prochain.a <= 200) "puis " + Mots.minuscule(court(apres)) else null
        val virage = VirageTrame(
            picto = if (tu) work.igor.commun.guidage.Pictos.TOUT_DROIT else prochain?.consigne?.picto ?: EtatGuidage.PICTO_ARRIVEE,
            m = dn.roundToInt().coerceIn(0, MAX_M),
            texte = if (tu) "Continuez" else prochain?.let(::court) ?: nomDest ?: "Arrivée",
            puis = puis,
            rue = prochain?.consigne?.route?.takeIf { !tu && it.isNotBlank() },
            continuez = tu,
            puisPicto = if (puis != null) apres?.consigne?.picto else null,
            rang = prochain?.consigne?.rang?.takeIf { !tu && it in 1..12 },
            angle = prochain?.consigne?.angle?.takeIf { !tu && it in -360..360 },
        )

        // Ce qui reste : de `Guide` (avec l'heure de l'étape et la limite de la route) ; à défaut, au prorata.
        val tour = guide?.avance(Releve(Geodesie.pointA(p.trace, p.cumuls, a), releve?.cap, v, null, maintenant))
        val secondes = tour?.restant?.secondes ?: p.secondesRestantes(a)
        val bouchons = if (p.itineraire.retardS >= 60) (p.itineraire.retardS / 60).roundToInt() else 0
        val resteT = ResteTrame(reste.roundToInt().coerceIn(0, MAX_M), secondes.roundToInt().coerceIn(0, 864_000), maintenant + (secondes * 1000).toLong(),
            bouchons.takeIf { it > 0 }?.coerceAtMost(1440), tour?.restant?.etape?.let { (n, quand) -> n.takeIf { it.isNotBlank() }?.let { EtapeReste(it.take(60), quand) } })

        // Ce qui vient, pour la frise : les radars de la liste officielle le long de la route (redemandés tous les 8 km), les bouchons, les péages.
        if (releve != null && !radarsOccupe && (radarsDe == null || Geodesie.distance(radarsDe!!, releve.point) > 8000)) {
            radarsOccupe = true; radarsDe = releve.point
            demandes += DemandeRelais.Radars(releve.point)
        }
        val ev = mutableListOf<PointDevant>()
        var radar: RadarTrame? = null
        radars.orEmpty().forEach { (ra, q) ->
            val d = ra - a
            if (d < -20 || d > min(reste, 30_000.0)) return@forEach
            val quoi = q.quoi.ifBlank { "Radar" }
            val sansVitesse = q.sansVitesse || Regex("feu|passage", RegexOption.IGNORE_CASE).containsMatchIn(quoi)
            val limite = if (sansVitesse) null else p.limiteA(ra)?.takeIf { it in 5..150 }
            ev += PointDevant(SortePoint.Radar, d.roundToInt(), quoi.take(30) + (limite?.let { l -> " · $l" } ?: ""))
            if (radar == null && d >= 0 && d <= (if (v > 25) 1000 else 500)) {
                radar = RadarTrame(d.roundToInt(), quoi.take(24), limite, sansVitesse)
            }
        }
        p.itineraire.bouchons.forEach { j ->
            val ja = p.aIndice(j.debut); val jb = p.aIndice(j.fin)
            if (jb > a + 30) {
                val nomJ = if (j.niveau == 2) (if (j.retardS >= 60) "+${(j.retardS / 60.0).roundToInt()} min" else "bouchon") else "ralenti"
                ev += PointDevant(SortePoint.Bouchon, max(0.0, ja - a).roundToInt(), nomJ, long = (jb - max(ja, a)).roundToInt(), niveau = if (j.niveau == 2) 2 else 1)
            }
        }
        // Les deux barrières de chaque tronçon payant, y compris celle qu'on vient de passer (1,5 km derrière).
        PrixPeages.peages(p).forEach { g -> if (g.a > a - 1500) ev += PointDevant(SortePoint.Peage, (g.a - a).roundToInt(), g.nom.take(40).ifBlank { "péage" }, prix = g.prix, estime = if (g.prix != null) g.estime else null) }

        val trame = TrameGuidage(seq = seq++, a = maintenant, guide = true, destination = voulu, virage = virage, reste = resteT,
            route = RouteTrame(limite = tour?.limiteRoute?.takeIf { it in 5..150 }), radar = radar, devant = ev.sortedBy { it.m }.take(24))
        return PasRelais(EtatRelais.Guide(trame), demandes, phrases)
    }

    /** La réponse à une demande d'itinéraire (nul : échec). */
    fun itineraireRecu(d: DemandeRelais.Itineraire, it: Itineraire?, maintenant: Long) {
        if (d.pour != pour) return
        occupe = false
        if (it == null || it.trace.size < 2) { if (parcours == null) echec = true; return }
        val p = Parcours(it)
        parcours = p
        virages = p.virages.filter { v -> v.consigne.manoeuvre != "DEPART" }
        guide = Guide(p, Destination(PointGeo(d.pour.lat, d.pour.lon), d.pour.nom, d.pour.etapes.map { e -> Destination(PointGeo(e.lat, e.lon), e.nom, emptyList(), emptyList()) }, emptyList()), maintenant)
        segment = 1; releveVu = null; releveALong = 0.0; releveA = maintenant; horsRoute = 0; radars = null; radarsDe = null; montres.clear()
        if (!repris) { repris = true; repriseADire = true }
    }

    /** La réponse à une demande de radars (nul : échec) : ne sont gardés que ceux à moins de 40 m de la route. */
    fun radarsRecus(liste: List<Radar>?) {
        radarsOccupe = false
        val p = parcours ?: return
        liste ?: return
        radars = liste.mapNotNull { q -> p.aLongDe(q.position, 40.0)?.let { it to q } }.sortedBy { it.first }
    }

    /** Fait les demandes d'un pas par [services] et rend les réponses. */
    suspend fun sert(pas: PasRelais, services: ServicesRelais, horloge: () -> Long) {
        for (d in pas.demandes) when (d) {
            is DemandeRelais.Itineraire -> itineraireRecu(d, runCatching { services.itineraire(d) }.getOrNull(), horloge())
            is DemandeRelais.Radars -> radarsRecus(runCatching { services.radars(d) }.getOrNull())
        }
    }

    private fun nom(d: DestinationTrame): String? = d.nom.takeIf { it.isNotBlank() && it != "destination" }
    private fun court(v: Virage): String = v.consigne.court.ifEmpty { v.consigne.texte }

    companion object {
        private const val MAX_M = 10_000_000

        /** La distance à dire : « 800 mètres », « 1,5 kilomètre », « 2 kilomètres ». */
        fun dite(m: Double): String = if (m >= 1000) ((m / 100).roundToLong() / 10.0).toString().removeSuffix(".0").replace('.', ',') + (if (m >= 2000) " kilomètres" else " kilomètre")
        else "${(m / 100).roundToLong() * 100} mètres"

        /** À quelle distance le virage se dévoile (gpsReveal) : environ 12 s avant, 150 à 600 m selon la vitesse (m/s). */
        fun devoile(v: Double): Double = when {
            v <= 14 -> (v * 14).coerceIn(150.0, 200.0)
            v <= 25 -> (v * 12).coerceIn(250.0, 300.0)
            else -> (v * 16).coerceIn(400.0, 600.0)
        }
    }
}
