package work.igor.commun.sport

import work.igor.commun.explorer.PointGeo
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Ce que la relecture change à la caméra du survol pour voir le point : un écart de cap (la caméra tourne autour du
 * point) et, si aucun cap ne suffit, une inclinaison plus faible (la caméra regarde plus d'en haut). [inclinaison]
 * nulle : celle du survol.
 */
data class Degagement(val ecartCap: Double, val inclinaison: Double?) {
    companion object { val AUCUN = Degagement(0.0, null) }
}

/**
 * La caméra de la relecture qui ne reste pas derrière une montagne (12 décembre). Pendant la lecture, on regarde
 * régulièrement si le relief coupe la ligne entre la caméra et le point ; si oui, on essaie d'autres caps (±30, ±60,
 * ±90, 180), le plus proche du cap actuel d'abord ; sinon, on penche moins la caméra. Une hystérésis évite de
 * battre au bord : on ne revient au cap du survol que lorsqu'il est franchement dégagé.
 *
 * Tout est pur : l'altitude vient d'une fonction (celle de Mapbox sur le téléphone, un relief inventé dans les
 * essais) ; elle peut répondre null (tuile pas chargée, pas de relief) et rien n'est alors caché.
 *
 * La géométrie est celle de Mapbox : un champ vertical de 36,87° (tan du demi-champ = 1/3), donc la caméra est à
 * 1,5 hauteur d'écran du centre ; penchée de i, elle recule de d·sin i et monte de d·cos i au-dessus du centre.
 */
class CameraDegagee(private val hauteurDp: Double, initial: Degagement = Degagement.AUCUN) {
    var actuel: Degagement = initial
        private set
    /** Le côté du dernier écart (+1 ou −1) : à égalité, on tourne du même côté que la fois d'avant. */
    private var cote = if (initial.ecartCap < 0) -1 else 1

    /**
     * Le dégagement voulu pour la caméra [cam] du survol (son cap et son inclinaison, sans écart).
     *
     * Le relief inconnu (relecture du 13 décembre) : Mapbox ne rend l'altitude que là où il a ses tuiles, souvent pas
     * derrière la caméra ni sur un cap tourné. La règle retenue, prudente : une ligne de vue est « cachée » dès qu'un
     * échantillon connu la coupe ; elle n'est « dégagée » que si le point et au moins 60 % de ses échantillons sont
     * connus ([PART_INCONNUE_MAX]) et qu'aucun ne la coupe. Sinon elle est « inconnue » : on ne quitte jamais le cap en
     * cours sur une lecture inconnue, on n'y revient pas non plus, et un candidat inconnu n'est jamais choisi (une
     * inclinaison plus faible vérifiée passe devant). Rien de vérifié : on garde ce qu'on a.
     */
    fun verifie(altitude: (PointGeo) -> Double?, cam: CameraSurvol): Degagement {
        val point = PointGeo(cam.lat, cam.lon)
        fun lis(d: Degagement) = lecture(altitude, point, cam.zoom, cam.cap + d.ecartCap, d.inclinaison ?: cam.inclinaison, hauteurDp)
        val surVol = lis(Degagement.AUCUN)
        // Sur le cap du survol : on y reste tant que rien ne prouve qu'il est caché.
        if (actuel == Degagement.AUCUN && !surVol.cache) return actuel
        // Le cap du survol, franchement dégagé (et vérifié) : on y revient.
        if (surVol.degage(MARGE_RETOUR)) return garde(Degagement.AUCUN)
        // L'écart en cours n'est pas prouvé caché : on le garde (pas de va-et-vient).
        if (actuel != Degagement.AUCUN && !lis(actuel).cache) return actuel
        // Caché : les autres caps, à l'inclinaison du survol puis de plus en plus d'en haut ; seulement des vérifiés.
        val inclinaisons = listOf<Double?>(null) + PENTES.filter { it < cam.inclinaison }
        for (inc in inclinaisons) {
            for (e in candidats(actuel.ecartCap)) {
                val d = Degagement(e, inc)
                if (d == actuel) continue
                if (lis(d).degage(MARGE_CHOIX)) return garde(d)
            }
        }
        return actuel
    }

    private fun garde(d: Degagement): Degagement {
        if (d.ecartCap != 0.0) cote = if (d.ecartCap < 0) -1 else 1
        actuel = d
        return d
    }

    /** Les écarts à essayer : le plus proche de l'écart actuel, puis le plus proche du cap du survol, puis le même côté. */
    private fun candidats(courant: Double): List<Double> = ECARTS.sortedWith(
        compareBy<Double>({ Geo.ecartCap(it, courant) }, { abs(it) }, { if (it == 0.0 || (it < 0) == (cote < 0)) 0 else 1 }),
    )

    companion object {
        /** Les écarts de cap essayés. */
        val ECARTS = listOf(0.0, 30.0, -30.0, 60.0, -60.0, 90.0, -90.0, 180.0)
        /** Les inclinaisons de repli, quand aucun cap ne suffit. */
        val PENTES = listOf(45.0, 30.0, 15.0, 0.0)
        /**
         * La part de la hauteur de la ligne de vue qui doit rester libre au-dessus du relief pour revenir au cap du
         * survol (0 : la ligne frôle le relief ; 1 : le sol est plat sous elle).
         */
        const val MARGE_RETOUR = 0.25
        /** … et pour choisir un autre cap. */
        const val MARGE_CHOIX = 0.05
        /** Le temps de lissage des transitions (ms). */
        const val TAU_MS = 1_200.0
        /** Les échantillons de la ligne de vue. */
        private const val PAS = 40
        /** Au-delà de cette part d'échantillons sans altitude, une ligne de vue n'est pas vérifiée. */
        const val PART_INCONNUE_MAX = 0.4

        /** Le point est-il vu par la caméra (centrée sur lui, de ce cap, cette inclinaison et ce zoom) ? */
        fun voit(altitude: (PointGeo) -> Double?, point: PointGeo, zoom: Double, cap: Double, inclinaison: Double, hauteurDp: Double): Boolean =
            marge(altitude, point, zoom, cap, inclinaison, hauteurDp) >= 0

        /**
         * De combien la ligne de vue passe au plus juste au-dessus du relief, en part de sa hauteur au-dessus du point
         * (négatif : le relief la coupe ; 1 : sol plat). Infini si l'altitude du point est inconnue ou si rien n'est
         * sous la ligne. Une part plutôt que des mètres : près du point, la ligne est basse, et des mètres y seraient
         * toujours trop justes.
         */
        fun marge(altitude: (PointGeo) -> Double?, point: PointGeo, zoom: Double, cap: Double, inclinaison: Double, hauteurDp: Double): Double =
            lecture(altitude, point, zoom, cap, inclinaison, hauteurDp).marge

        /**
         * La ligne de vue lue : sa [LigneDeVue.marge] sur les échantillons connus et la part d'inconnus. On s'arrête au
         * premier échantillon qui la coupe (prouvée cachée : la suite ne changerait rien ; moins d'appels à Mapbox).
         */
        fun lecture(altitude: (PointGeo) -> Double?, point: PointGeo, zoom: Double, cap: Double, inclinaison: Double, hauteurDp: Double): LigneDeVue {
            val base = altitude(point) ?: return LigneDeVue(Double.POSITIVE_INFINITY, 1.0)
            val i = Math.toRadians(inclinaison.coerceIn(0.0, 85.0))
            val d = 1.5 * hauteurDp * Geo.metresParPixel(point.lat, zoom)
            val recul = d * sin(i)
            val haut = d * cos(i)
            if (recul < 1.0) return LigneDeVue(Double.POSITIVE_INFINITY, 0.0) // vue d'en haut : rien entre elle et le point
            val dir = Math.toRadians(cap + 180.0)
            val mLat = 111_320.0
            val mLon = 111_320.0 * cos(Math.toRadians(point.lat))
            var pire = Double.POSITIVE_INFINITY
            var lus = 0; var inconnus = 0
            // On laisse les tout premiers mètres autour du point : sa propre pente ne le cache pas.
            for (k in 1 until PAS) {
                val t = k.toDouble() / PAS
                if (t < 0.02) continue
                val s = recul * t
                val p = PointGeo(point.lat + s * cos(dir) / mLat, point.lon + s * sin(dir) / mLon)
                lus++
                val sol = altitude(p)
                if (sol == null) { inconnus++; continue }
                val dessus = haut * t
                pire = minOf(pire, (base + dessus - sol) / dessus)
                if (pire < 0) break
            }
            return LigneDeVue(pire, if (lus == 0) 0.0 else inconnus.toDouble() / lus)
        }

        /** Rapproche [actuel] de [voulu] en [dtMs] (lissage exponentiel, sans à-coup). */
        fun lisse(actuel: Double, voulu: Double, dtMs: Long): Double {
            if (dtMs <= 0) return actuel
            return actuel + (voulu - actuel) * (1 - exp(-dtMs / TAU_MS))
        }

        /** Comme [lisse], pour un cap : par le plus court chemin (170° → −170° passe par 180°). */
        fun lisseCap(actuel: Double, voulu: Double, dtMs: Long): Double {
            if (dtMs <= 0) return actuel
            val diff = ((voulu - actuel) % 360 + 540) % 360 - 180
            return actuel + diff * (1 - exp(-dtMs / TAU_MS))
        }
    }
}

/** Une ligne de vue lue : sa marge (part libre, négative si coupée) sur ce qui est connu, et la part d'inconnu. */
data class LigneDeVue(val marge: Double, val partInconnue: Double) {
    /** Un échantillon connu la coupe : cachée, quoi que soit le reste. */
    val cache: Boolean get() = marge < 0
    /** Assez connue ([CameraDegagee.PART_INCONNUE_MAX]) et libre d'au moins [seuil]. */
    fun degage(seuil: Double): Boolean = partInconnue <= CameraDegagee.PART_INCONNUE_MAX && marge >= seuil
}

/**
 * Le doigt pendant la relecture : la caméra est posée à chaque image, et un geste (tourner, pencher, pincer) serait
 * effacé à l'image suivante. On note ce que la carte a reçu ([pose]), on lit ce qu'elle montre ([lit]) : la
 * différence est le geste, qui s'ajoute aux images suivantes ([applique]) jusqu'à ce qu'on l'[oublie] (nouvelle
 * lecture).
 */
class DoigtSurvol {
    private var pose: Triple<Double, Double, Double>? = null
    private var dCap = 0.0
    private var dInc = 0.0
    private var dZoom = 0.0

    fun pose(cap: Double, inclinaison: Double, zoom: Double) { pose = Triple(cap, inclinaison, zoom) }

    fun lit(cap: Double, inclinaison: Double, zoom: Double) {
        val (c, i, z) = pose ?: return
        dCap += ((cap - c) % 360 + 540) % 360 - 180
        dInc += inclinaison - i
        dZoom += zoom - z
        // La référence devient ce qui est lu : un second geste dans la même pause (aucune image posée) se mesure d'ici.
        pose = Triple(cap, inclinaison, zoom)
    }

    fun applique(cap: Double, inclinaison: Double, zoom: Double): Triple<Double, Double, Double> =
        Triple(cap + dCap, (inclinaison + dInc).coerceIn(0.0, 85.0), zoom + dZoom)

    fun oublie() { pose = null; dCap = 0.0; dInc = 0.0; dZoom = 0.0 }
}
