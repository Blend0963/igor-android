package work.igor.explorer.ecrans.etat

// Les jonctions du guidage (croquis 86 et 88) : un seul calcul, fait par le moteur à chaque relevé ; la fenêtre
// (commun/guidage/FenetreJonction.kt) va dans la trame de l'autoradio, et le zoom de la carte du téléphone en suit
// les bornes, cadré dans ce que les panneaux laissent voir (carte/CadrageJonction.kt). Pur : ni Android, ni moteur de carte (l'heure est donnée).

import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.explorer.guidage.Parcours
import work.igor.commun.explorer.guidage.Virage
import work.igor.commun.guidage.FenetreJonction
import work.igor.commun.guidage.GenreManoeuvre
import work.igor.commun.guidage.JonctionOuverte
import work.igor.commun.guidage.ManoeuvreVue
import work.igor.commun.guidage.Pictos
import work.igor.commun.guidage.SorteJonction
import work.igor.commun.guidage.SuiviJonction
import work.igor.explorer.ecrans.carte.CadrageJonction
import work.igor.explorer.ecrans.carte.ZoneVisible
import work.igor.explorer.ecrans.carte.ZoomJonction
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Les manœuvres d'un itinéraire telles que la fenêtre les voit, tirées du même modèle que la vue de jonction
 * (ConversionGuidage.modele). Faites une fois par itinéraire ; une présélection ne se reconnaît qu'avec le code des
 * voies, lu quand le virage approche ([voies]).
 */
class ManoeuvresDuParcours(val parcours: Parcours) {
    private val autoroutes = parcours.virages.map { autorouteAvant(parcours, it) }
    var liste: List<ManoeuvreVue> = parcours.virages.mapIndexed { i, v -> vue(v, ConversionGuidage.modele(parcours, v, null, autoroutes[i])) }
        private set
    private val lus = mutableSetOf<Int>()

    /** Le prochain virage et le code des voies du moment : un virage simple avec ses voies devient une présélection (une fois). */
    fun voies(prochain: Virage?, code: String?) {
        val i = prochain?.let { parcours.virages.indexOf(it) }?.takeIf { it >= 0 } ?: return
        if (code == null || !lus.add(i)) return
        val m = ConversionGuidage.modele(parcours, prochain, code, autoroutes[i])
        if (m?.modele == "preselection" && liste[i].genre == GenreManoeuvre.CARREFOUR) liste = liste.toMutableList().also { it[i] = it[i].copy(genre = GenreManoeuvre.PRESELECTION) }
    }

    companion object {
        /** La route avant la manœuvre est une autoroute (son numéro commence par A ou E). */
        fun autorouteAvant(p: Parcours, v: Virage): Boolean =
            p.virages.lastOrNull { it.a < v.a }?.consigne?.numeros.orEmpty().any { Regex("^[AE] ?\\d").containsMatchIn(it.trim()) }

        fun vue(v: Virage, j: ModeleJonction?): ManoeuvreVue {
            val c = v.consigne
            val genre = when (j?.modele) {
                "rond_point" -> GenreManoeuvre.ROND_POINT
                "sortie_droite", "sortie_gauche" -> GenreManoeuvre.SORTIE
                "echangeur" -> GenreManoeuvre.ECHANGEUR
                "bifurcation" -> GenreManoeuvre.FOURCHE
                "insertion" -> GenreManoeuvre.INSERTION
                "demi_tour" -> GenreManoeuvre.DEMI_TOUR
                "preselection" -> GenreManoeuvre.PRESELECTION
                "carrefour", "patte_oie", "t" -> GenreManoeuvre.CARREFOUR
                else -> when {
                    c.manoeuvre.startsWith("ARRIVE") || c.picto.startsWith(Pictos.ARRIVEE) -> GenreManoeuvre.ARRIVEE
                    c.manoeuvre == "DEPART" || c.picto == Pictos.DEPART -> GenreManoeuvre.DEPART
                    c.manoeuvre in setOf("STRAIGHT", "FOLLOW", "TRANSIT") || c.picto == Pictos.TOUT_DROIT -> GenreManoeuvre.TOUT_DROIT
                    else -> GenreManoeuvre.AUTRE
                }
            }
            // Le plus petit angle entre deux branches : la patte d'oie (la branche prise contre celle qui continue),
            // un virage serré (la branche prise contre celle d'où l'on vient).
            val ecart = when (j?.modele) {
                "patte_oie" -> abs(j.angle).toDouble()
                "carrefour" -> (180.0 - abs(j.angle)).takeIf { abs(j.angle) in 1..180 }
                else -> null
            }
            return ManoeuvreVue(v.a, genre, ecartBranches = ecart, anneau = if (genre == GenreManoeuvre.ROND_POINT) FenetreJonction.ANNEAU_M else 0.0)
        }
    }
}

/**
 * Le zoom de la carte pendant une fenêtre de jonction (croquis 86), cadré à chaque relevé (CadrageJonction) : la
 * jonction au milieu de la zone que les panneaux laissent voir ([zone], mesurée dans la mise en page), la voiture
 * toujours dedans, le cap d'arrivée. Le zoom ne fait que se resserrer, de [CadrageJonction.VITESSE_ZOOM] par seconde
 * au plus ; il ne recule que si la voiture ou la jonction sortiraient de la zone. Rien pour une fenêtre que seul
 * l'autoradio montre, ni quand le réglage est coupé ou la puce touchée pour cette jonction.
 */
class ZoomCarrefour(
    /** La carte et ce qui la masque, mesurés ; null avant la première mesure ([ZoneVisible.DEFAUT]). */
    private val zone: () -> ZoneVisible? = { null },
) {
    private var courant: ZoomJonction? = null
    private var vuA = 0L

    fun avance(o: JonctionOuverte?, p: Parcours?, voiture: PointGeo?, permis: Boolean, refusee: Double?, maintenant: Long): ZoomJonction? {
        if (o == null || p == null || !o.sorte.zoom || !permis || refusee == o.manoeuvre.a) { courant = null; return null }
        val autoroute = o.sorte == SorteJonction.AUTOROUTE
        val zMin = if (autoroute) CadrageJonction.ZOOM_MIN_AUTOROUTE else CadrageJonction.ZOOM_MIN_VILLE
        val z0 = zone() ?: ZoneVisible.DEFAUT
        val c = courant?.takeIf { it.cle == o.manoeuvre.a }
        val m = o.manoeuvre
        val jonction = c?.jonction ?: centre(p, m)
        val cap = c?.cap ?: cap(p, m.a)
        val a = m.a - o.m
        val v = voiture ?: Geodesie.pointA(p.trace, p.cumuls, max(0.0, a))
        val autres = route(p, a, FenetreJonction.fin(m))
        val cible = CadrageJonction.zoomCible(jonction, autres, v, cap, z0, zMin, CadrageJonction.ZOOM_MAX)
        val zoom = if (c == null) cible else {
            val dt = (maintenant - vuA).coerceIn(0L, 5_000L) / 1000.0
            when {
                cible >= c.zoom -> min(cible, c.zoom + CadrageJonction.VITESSE_ZOOM * dt)
                // Plus large demandé (le GPS a sauté, la route tourne) : on garde le zoom tant que tout tient encore.
                CadrageJonction.cadre(jonction, autres, v, cap, z0, c.zoom).tout -> c.zoom
                else -> cible
            }
        }
        vuA = maintenant
        val cadre = CadrageJonction.cadre(jonction, autres, v, cap, z0, zoom)
        if (c != null && abs(zoom - c.zoom) < 0.02 &&
            Geodesie.distance(cadre.centre, c.centre) * CadrageJonction.dpParMetre(zoom, jonction.lat) < 2.0) return c
        return ZoomJonction(m.a, cadre.centre, jonction, cap, zoom, autoroute, c?.depuis ?: maintenant,
            enchainee = c?.enchainee ?: (courant != null || o.enchainee)).also { courant = it }
    }

    companion object {
        /** Les points de l'itinéraire de [de] à [a] mètres (la route jusqu'à la jonction, l'anneau, la sortie), 60 au plus. */
        fun route(p: Parcours, de: Double, a: Double): List<PointGeo> {
            val d = max(0.0, de)
            if (a <= d) return emptyList()
            val pas = max(10.0, (a - d) / 60)
            return generateSequence(d) { it + pas }.takeWhile { it <= a }.map { Geodesie.pointA(p.trace, p.cumuls, it) }.toList() +
                Geodesie.pointA(p.trace, p.cumuls, a)
        }

        /** Le centre : le nez de la sortie, le carrefour, ou le milieu de l'anneau (entre son entrée et sa sortie). */
        fun centre(p: Parcours, m: ManoeuvreVue): PointGeo {
            val a = Geodesie.pointA(p.trace, p.cumuls, m.a)
            if (m.anneau <= 0) return a
            val b = Geodesie.pointA(p.trace, p.cumuls, m.a + m.anneau)
            return PointGeo((a.lat + b.lat) / 2, (a.lon + b.lon) / 2)
        }

        /** Le cap d'arrivée : la route sur les 40 m avant la manœuvre. */
        fun cap(p: Parcours, a: Double): Double =
            Geodesie.cap(Geodesie.pointA(p.trace, p.cumuls, max(0.0, a - 40)), Geodesie.pointA(p.trace, p.cumuls, max(a, 1.0)))
    }
}

/**
 * Les jonctions d'un guidage, d'un seul tenant : les manœuvres de l'itinéraire, la fenêtre (la même pour la trame et
 * la caméra) et le zoom de la carte. Le moteur (Navigation) l'appelle à chaque relevé.
 */
class JonctionsDuGuidage(zone: () -> ZoneVisible? = { null }) {
    private var manoeuvres: ManoeuvresDuParcours? = null
    private val suivi = SuiviJonction()
    private val zoom = ZoomCarrefour(zone)

    /** Ce que le relevé donne : la fenêtre ouverte (pour la trame) et le zoom de la carte. */
    data class Etat(val jonction: JonctionOuverte?, val zoom: ZoomJonction?)

    /**
     * [surItineraire] faux (hors itinéraire, recalcul, pas en voiture) : plus de fenêtre ni de zoom. [code] : le code
     * des voies du moment ; [permis] : le réglage « zoom aux carrefours » ; [refusee] : la jonction dont la puce a été touchée.
     */
    fun avance(p: Parcours, a: Double, vitesse: Double, surItineraire: Boolean, code: String?, voiture: PointGeo?, permis: Boolean, refusee: Double?, maintenant: Long): Etat {
        if (!surItineraire) { oublie(); return Etat(null, null) }
        val m = manoeuvres?.takeIf { it.parcours === p } ?: ManoeuvresDuParcours(p).also { manoeuvres = it }
        m.voies(p.prochain(a), code)
        val o = suivi.avance(m.liste, a, vitesse, maintenant)
        return Etat(o, zoom.avance(o, p, voiture, permis, refusee, maintenant))
    }

    fun oublie() { suivi.oublie(); zoom.avance(null, null, null, false, null, 0) }
}
