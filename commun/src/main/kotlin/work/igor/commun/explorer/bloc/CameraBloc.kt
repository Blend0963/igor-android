package work.igor.commun.explorer.bloc

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import work.igor.commun.explorer.PointGeo

/** Le téléphone plié (volet en bas) ou déplié (volet à droite). */
enum class FormeTelephone {
    PLIE, DEPLIE;

    companion object {
        /** Une largeur de téléphone tenu droit ; au-delà, l'écran se partage en deux colonnes. */
        fun de(largeurDp: Double): FormeTelephone = if (largeurDp > 600) DEPLIE else PLIE

        /**
         * La forme de cet écran, ou null quand la maquette n'y tient pas (un téléphone couché, un partage d'écran, une grande
         * tablette, l'autoradio) : l'écran plein d'avant reste.
         */
        fun pour(largeurDp: Double, hauteurDp: Double): FormeTelephone? = when {
            largeurDp in 340.0..600.0 && hauteurDp >= 640 -> PLIE
            min(largeurDp, hauteurDp) >= 740 && max(largeurDp, hauteurDp) <= 1000 -> DEPLIE
            else -> null
        }
    }
}

/** Ce que l'écran montre : la carte libre, le choix de l'itinéraire, le guidage. */
enum class SceneBloc { EXPLORER, ITINERAIRE, GUIDAGE }

/**
 * La forme du bloc pour une image : [ouvert] 0 le bloc, 1 la carte à plat ou la rue ; [plein] 0 le bloc, 1 la ville plein
 * écran ; [taille] sous 1 : le bloc entier est un peu plus petit, pour qu'un monument très haut tienne sous la recherche.
 */
data class FormeBloc(val ouvert: Double, val plein: Double, val taille: Double = 1.0) {
    /** De combien le carré est ouvert, tous motifs confondus. */
    val part: Double get() = max(ouvert, plein)
    /** Le côté du carré (dp) : il grandit jusqu'à sortir de l'écran, sans fondu. */
    fun cote(largeur: Double, hauteur: Double): Double = COTE * taille + (2.4 * max(largeur, hauteur) - COTE * taille) * part * part
    val sansBord: Boolean get() = part > 0.995

    companion object {
        /** Le côté du bloc fermé et l'épaisseur de sa tranche (dp). */
        const val COTE = 285.0
        const val EPAISSEUR = 60.0
    }
}

/** Ce qui dépasse des toits : son pied, et sa hauteur (m). */
data class HautBloc(val position: PointGeo, val metres: Double)

/** Ce que la caméra doit prendre à cette image (null : ne pas y toucher). */
data class Redresse(val pente: Double, val zoom: Double? = null, val cap: Double? = null)

/** Un pas du volet ou de l'ouverture, quand la carte est au repos. [encore] : une autre image est utile. */
data class PasBloc(val pente: Double, val plusZoom: Double, val marges: MargesVue, val encore: Boolean)

/**
 * La caméra du croquis 200, sans moteur de carte. Le bloc, la ville plein écran et la carte à plat sont la même chose vue
 * plus ou moins ouverte ; chaque mouvement passe par ces quelques nombres, avancés image par image.
 *
 * - le volet sorti : le bloc ; rangé ([ville]) : la ville ; tenu au doigt ([tirage]) : entre les deux, sous le doigt ;
 * - en reculant, le bloc s'ouvre peu à peu entre les zooms 10 et 6,3, puis la Terre s'arrondit : une couche à nous n'est
 *   juste qu'au-dessus du zoom 6, la vue est donc toujours à plat avant ;
 * - rien ne bouge : [PasBloc.encore] est faux et aucune image n'est demandée.
 */
class CameraBloc(private val animer: () -> Boolean = { true }) {
    var forme = FormeTelephone.PLIE
    var scene = SceneBloc.EXPLORER
    /** Le volet est rangé : la ville plein écran. */
    var ville = false
    /** Le doigt tient le volet : 0 sorti, 1 rangé ; null : personne ne le tient. */
    var tirage: Double? = null
    /** Une fiche est ouverte par-dessus la ville. */
    var fiche = false
    /** Le bouton « 2D ». */
    var deuxD = false; private set
    var largeur = 411.0
    var hauteur = 914.0
    /** Le bas de l'itinéraire proposé (dp) : la feuille mesurée par l'écran. */
    var basItineraire = 425.0
    /** Ce que le système prend de plus que sur le croquis : en haut (l'heure, la caméra), en bas (la barre de navigation). */
    var encartHaut = 0.0
    var encartBas = 0.0

    private var plat = 0.0
    private var guide = 0.0
    private var p = 0.0
    private var pAvant = 0.0
    /** Un vol ou un lieu choisi : le recul du doigt seul ouvre le bloc. */
    private var garde = true
    private var recule = 0.0
    private var zoomAvant = Double.NaN
    private var quand = 0L
    /** La taille du bloc (croquis 209), celle qu'il lui faut ici, et celle de l'image d'avant : le zoom la suit. */
    private var taille = 1.0
    var tailleVoulue = 1.0; private set
    private var tailleAvant = 1.0
    private var bougeA = 0L
    private var cap = CAP

    /** De 0 (volet sorti) à 1 (rangé), en marche : l'interface glisse avec. */
    val part: Double get() = p

    private data class Buts(val plat: Double, val guide: Double, val p: Double)

    private fun buts(z: Double) = Buts(
        plat = if (scene == SceneBloc.ITINERAIRE || deuxD || z < ZOOM_PLAT) 1.0
        else if (recule < 0 && !garde) ((10 - z) / 3.7).coerceIn(0.0, 1.0) else 0.0,
        guide = if (scene == SceneBloc.GUIDAGE) 1.0 else 0.0,
        p = if (scene != SceneBloc.EXPLORER) 0.0 else tirage ?: if (ville) 1.0 else 0.0,
    )

    val pente: Double get() = PENTE * (1 - doux(plat)) + ((if (deuxD) 0.0 else PENTE_GUIDAGE) - PENTE * (1 - doux(plat))) * doux(guide)

    fun formeBloc(): FormeBloc = FormeBloc(max(doux(plat), doux(guide)), doux(p), taille)

    private val butTaille get() = if (scene != SceneBloc.EXPLORER || ville || tirage != null) 1.0 else tailleVoulue

    /** La brume du haut de l'écran, qui cache le bord des bâtiments quand la vue est penchée et ouverte. */
    val voile: Double get() = max(doux(guide), 0.75 * doux(p) * (1 - doux(plat)))

    private fun reste(z: Double): Boolean = buts(z).let { abs(it.plat - plat) > 0.002 || abs(it.guide - guide) > 0.002 || abs(it.p - p) > 0.002 } || taille != butTaille

    private fun avance(z: Double, t: Long) {
        val dt = (t - quand).coerceIn(0, 50).toDouble(); quand = t
        if (zoomAvant.isNaN()) zoomAvant = z
        if (abs(z - zoomAvant) > 1e-4) { recule = z - zoomAvant; zoomAvant = z; bougeA = t } else if (t - bougeA > 260) recule = 0.0
        val b = buts(z)
        fun vers(de: Double, a: Double, ms: Double): Double { val pas = if (animer()) dt / ms else 1.0; return de + (a - de).coerceIn(-pas, pas) }
        plat = vers(plat, b.plat, 850.0)
        guide = vers(guide, b.guide, 1300.0)
        p = if (tirage != null) b.p else vers(p, b.p, 750.0)
        val n = butTaille
        taille = if (!animer() || abs(n - taille) < 0.001) n else taille + (n - taille) * (1 - exp(-dt / 280))
    }

    /**
     * La taille du bloc qui garde entier, sous la recherche, tout ce qui dépasse du carré vu par [v] ; 1 presque partout. [nue] :
     * [v] est la vue d'un bloc de taille 1 (un vol qui commence). La ville posée dessus reste la même : le zoom suit la taille.
     */
    fun mesure(v: VueBloc, hauts: List<HautBloc>, nue: Boolean = false): Double {
        val z = v.zoom - if (nue) 0.0 else log2(taille)
        val demi = FormeBloc.COTE / 2 * Mercator.point(z) / Mercator.metre(v.centre.lat)
        val dessus = if (z < ZOOM_HAUTS || v.pente < 1) emptyList() else hauts.filter { h -> v.ecart(h.position).let { (e, n) -> abs(e) < demi && abs(n) < demi } }
        val limite = marges(0.0).haut + if (forme == FormeTelephone.PLIE) SOUS_RECHERCHE else 0.0
        fun tient(s: Double) = v.copy(zoom = z + log2(s)).let { w -> dessus.all { h -> w.ecran(h.position, h.metres).let { it != null && it.y >= limite } } }
        tailleVoulue = if (tient(1.0)) 1.0 else { var a = TAILLE_MIN; var b = 1.0; repeat(12) { val m = (a + b) / 2; if (tient(m)) a = m else b = m }; a }
        return tailleVoulue
    }

    /** La caméra a bougé (un doigt, un vol) : ce qu'il faut corriger à cette image. */
    fun corrige(zoom: Double, capVu: Double, t: Long): Redresse {
        avance(zoom, t); tailleAvant = taille
        if (zoom >= ZOOM_PLAT) cap = capVu
        return Redresse(pente,
            zoom = if (formeBloc().ouvert < 0.999 && zoom < ZOOM_SEUIL) ZOOM_SEUIL else null,
            // La Terre se regarde nord en haut : le cap revient à zéro en s'éloignant.
            cap = if (zoom < ZOOM_PLAT) cap180(cap) * max(0.0, (zoom - 4) / 2.12) else null)
    }

    /** Une image du mouvement propre au bloc, la carte au repos ([libre]) ou menée par un doigt ou un vol. */
    fun pas(zoom: Double, t: Long, libre: Boolean): PasBloc {
        avance(zoom, t)
        val d = p - pAvant; pAvant = p
        val s = log2(taille / tailleAvant); tailleAvant = taille
        val plus = if (libre && scene == SceneBloc.EXPLORER && zoom > 7) d * PLUS_PRES + s else 0.0
        if (plus != 0.0) zoomAvant = zoom + plus
        return PasBloc(pente, plus, marges(), reste(zoom) || recule != 0.0)
    }

    /** Un appui sur « 2D » ou « 3D ». */
    fun mode2D(oui: Boolean) { deuxD = oui; garde = true; recule = 0.0 }

    /** La carte s'en va vers ce zoom d'elle-même. Vrai : le bloc doit d'abord s'ouvrir (850 ms), il est trop près du seuil. */
    fun part(vers: Double, de: Double): Boolean { garde = vers > 6.2; return !garde && de < 7 && plat < 0.9 && animer() }

    /** Le doigt prend la carte : reculer ne l'ouvre pas pendant qu'il la glisse. */
    fun glisse() { if (scene == SceneBloc.EXPLORER) garde = true }
    /** Le doigt pince la carte : c'est lui qui recule ou s'approche. */
    fun pince() { garde = false }

    /** Un pincement s'achève : zoomer fort dans le bloc range le volet, reculer dans la ville le sort. null : rien. */
    fun apresPincement(zoom: Double, volet: Boolean): Boolean? = when {
        scene != SceneBloc.EXPLORER || volet || deuxD -> null
        !ville && zoom > 16.2 -> true
        ville && zoom < 12.8 -> false
        else -> null
    }

    /** Sans animation : tout à sa place (un pli, une reprise). */
    fun pose(zoom: Double) { zoomAvant = zoom; recule = 0.0; val b = buts(zoom); plat = b.plat; guide = b.guide; p = b.p; pAvant = p; taille = butTaille; tailleAvant = taille }

    /** La place de l'interface autour de la carte, entre le volet sorti et rangé. */
    fun marges(part: Double = doux(p)): MargesVue = margesNues(part).let { it.copy(haut = it.haut + encartHaut, bas = it.bas + encartBas) }

    private fun margesNues(part: Double): MargesVue {
        val d = forme == FormeTelephone.DEPLIE
        if (scene == SceneBloc.ITINERAIRE && !d) return MargesVue(130.0, basItineraire, 0.0, 0.0)
        val a = if (d) MargesVue(40.0, 130.0, 0.0, COLONNE) else MargesVue(84.0, 402.0, 0.0, 0.0)
        if (scene != SceneBloc.EXPLORER) return a
        val v = if (d) MargesVue(60.0, 90.0, 0.0, if (fiche) COLONNE else 0.0) else MargesVue(80.0, if (fiche) 290.0 else 110.0, 0.0, 0.0)
        fun m(x: Double, y: Double) = x + (y - x) * part
        return MargesVue(m(a.haut, v.haut), m(a.bas, v.bas), m(a.gauche, v.gauche), m(a.droite, v.droite))
    }

    /** Où les noms peuvent se poser (gauche, haut, droite, bas), en dp. */
    fun zone(): DoubleArray {
        val m = marges(if (ville) 1.0 else 0.0); val d = forme == FormeTelephone.DEPLIE
        if (scene == SceneBloc.EXPLORER && ville) return doubleArrayOf(m.gauche + 8, 64.0 + encartHaut, largeur - m.droite - 8, hauteur - encartBas - if (fiche && !d) 262 else 90)
        return doubleArrayOf(m.gauche + 8, m.haut - 10, largeur - m.droite - if (!d && scene == SceneBloc.EXPLORER) 68 else 8, hauteur - m.bas + 6)
    }

    /** Un point du sol est-il sur le carré (à [marge] près) ? */
    fun surLeCarre(v: VueBloc, p: PointGeo, marge: Double = 1.0): Boolean {
        val demi = formeBloc().cote(largeur, hauteur) / 2 * Mercator.point(v.zoom) / Mercator.metre(v.centre.lat) * marge
        val (e, n) = v.ecart(p)
        return abs(e) < demi && abs(n) < demi
    }

    /** Un nom se montre-t-il ici ? Son point est sur le carré et dans la place libre. */
    fun montre(v: VueBloc, p: PointGeo, marge: Double = 1.0): Boolean {
        if (!surLeCarre(v, p, marge)) return false
        val q = v.ecran(p) ?: return false
        val (a, b, c, d) = zone()
        return q.x > a + 12 && q.x < c - 12 && q.y > b + 24 && q.y < d
    }

    companion object {
        const val PENTE = 52.0
        const val PENTE_GUIDAGE = 56.0
        const val CAP = -32.0
        /** En dessous, la vue est à plat ; le seuil où elle attend de l'être. */
        const val ZOOM_PLAT = 6.12
        const val ZOOM_SEUIL = 6.02
        /** Le volet rangé, on est un peu plus près. */
        const val PLUS_PRES = 0.45
        /** La colonne de droite du téléphone déplié. */
        const val COLONNE = 395.0
        /** Les quatre vues : quartier, ville, pays, la Terre. */
        val ZOOMS = listOf(14.85, 11.4, 5.0, 0.75)
        const val ZOOM_LIEU = 15.3
        const val OUVRE_MS = 850L
        /** Ce que la recherche prend sous la marge du haut (dp), et un peu d'air ; le bloc ne descend jamais sous cette taille. */
        const val SOUS_RECHERCHE = 24.0
        const val TAILLE_MIN = 0.5
        /** En dessous de ce zoom, les tuiles n'ont pas de bâtiment. */
        const val ZOOM_HAUTS = 13.0

        fun doux(t: Double): Double = t * t * (3 - 2 * t)
        /** Un cap entre -180 et 180. */
        fun cap180(c: Double): Double = ((c % 360) + 540) % 360 - 180

        /** Le doigt lâche le volet : rangé (vrai) ou sorti ? [vitesse] en part par milliseconde. */
        fun lache(part: Double, vitesse: Double): Boolean = if (abs(vitesse) > 0.0012) vitesse > 0 else part > 0.5

        /** Le zoom qui montre ces points dans la place libre, carte au nord et à plat (l'itinéraire). */
        fun cadre(points: List<PointGeo>, z: DoubleArray): Pair<PointGeo, Double>? {
            if (points.isEmpty()) return null
            val x = points.map { Mercator.x(it.lon) }; val y = points.map { Mercator.y(it.lat) }
            val l = max(1e-9, x.max() - x.min()); val h = max(1e-9, y.max() - y.min())
            val zoom = min(16.0, kotlin.math.log2(min(max(60.0, z[2] - z[0] - 70) / l, max(60.0, z[3] - z[1] - 90) / h) / Mercator.TUILE))
            return PointGeo(Mercator.lat((y.max() + y.min()) / 2), Mercator.lon((x.max() + x.min()) / 2)) to max(0.75, zoom)
        }
    }
}
