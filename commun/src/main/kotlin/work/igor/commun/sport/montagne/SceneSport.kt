package work.igor.commun.sport.montagne

import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.Territoire

/** Un parcours posé sur la montagne : ses vrais points et sa couleur (« #FF6B2C »). */
class TraceVue(val id: String, val points: List<PointGeo>, val teinte: String)

/** La place de la montagne à l'écran (dp) : le [volet] et le bas de l'en-tête ([tete]) du croquis, le plein écran, le 2D, les courbes de niveau. */
data class CadreScene(val deplie: Boolean, val hauteur: Float, val volet: Float, val tete: Float, val plein: Boolean = false, val plat: Boolean = false, val niveaux: Boolean = false)

/**
 * Ce qu'une page d'Igor Sport demande à la montagne (croquis 207), en vrais lieux : un parcours, coloré par une [mesure]
 * s'il en a une ; d'autres autour de lui ; ou un pays sans parcours ([centre], [km]). Deux scènes de même [cle] sont la même.
 */
class SceneSport(
    val parcours: TraceVue? = null, val mesure: String? = null, val valeurs: List<Double?>? = null, val autres: List<TraceVue> = emptyList(),
    val centre: PointGeo? = null, val km: Double = 11.0,
    val cap: Float = CadrageMontagne.LIBRE.a, val inclinaison: Float = CadrageMontagne.LIBRE.i,
    /** Le demi-côté montré, en part du bloc ; null : autour du parcours. */
    val part: Float? = null,
    val territoire: Territoire? = null,
    /** Le temps que met la trace à se dessiner (ms) ; null : le pas de la maison. */
    val dessin: Float? = null,
    /** La montagne remplit la scène autour du [centre] (croquis 212), de cette distance ; null : le bloc, ou le plein écran du volet rabattu. */
    val grand: Float? = null,
) {
    private val points get() = parcours?.points.orEmpty() + autres.flatMap { it.points }
    val cle: String = listOf(parcours?.let { "${it.id}/${it.points.size}/${it.teinte}" }, mesure, autres.joinToString(",") { "${it.id}/${it.points.size}" }, centre, km, cap, part, grand, territoire?.parcourues, territoire?.cellules?.size).joinToString("·")

    /** Le bloc où la montrer ; [ici], celui que l'on voit, s'il convient. null : rien à montrer. */
    fun emprise(ici: Emprise?): Emprise? = if (centre != null) Paysages.autourDe(centre, km, ici) else Paysages.pour(points, ici)

    /** L'image de cette scène ; [traces] garde les parcours déjà préparés d'un appel à l'autre. */
    fun image(t: Terrain, c: CadreScene, traces: MutableMap<String, TraceScene> = HashMap()): ImageMontagne {
        fun trace(v: TraceVue, m: String?, l: List<Double?>?): TraceScene? {
            if (v.points.size < 2) return null
            val cle = "${t.emprise}|${v.id}/${v.points.size}·${m.orEmpty()}"
            return traces.getOrPut(cle) { TraceScene(v.id, cle, Trace(t, v.points.map { t.emprise.x(it).toFloat() to t.emprise.y(it).toFloat() }, l)) }
        }
        val s = parcours?.let { trace(it, mesure, valeurs) }
        val milieu = t.km / 2
        val (x, y, demi) = if (s != null && part == null) CameraMontagne.cadre(s.trace, t.km) else {
            val p = centre; val k = if (grand != null) 0f else (part ?: .4364f) * t.km
            fun b(v: Double?) = (v?.toFloat() ?: milieu).coerceIn(minOf(k, milieu), maxOf(t.km - k, milieu))
            Triple(b(p?.let(t.emprise::x)), b(p?.let(t.emprise::y)), k)
        }
        val v = VueMontagne(x, y, demi, cap, inclinaison)
        return ImageMontagne(
            t, if (grand != null) CadrageMontagne.grand(v, t.km, c.deplie, grand, c.plat) else if (c.plein) CadrageMontagne.plein(v, t.km, c.deplie, if (s != null) demi else null, c.plat) else CadrageMontagne.bloc(v, c.deplie, c.hauteur, c.volet, c.tete, c.plat),
            s, Teinte.de(parcours?.teinte.orEmpty()), rev = if (valeurs != null) 1f else 0f, cont = if (c.niveaux) 1f else 0f, ter = if (territoire != null) 1f else 0f,
            cases = territoire?.let { z -> Cases(CasesTerritoire.image(t.km, z.cellules.asSequence().map { val p = z.centre(it); t.emprise.x(p) to t.emprise.y(p) })) },
            autres = autres.mapNotNull { a -> trace(a, null, null)?.let { it to Teinte.de(a.teinte) } },
        )
    }

    companion object {
        /**
         * Une mesure ramenée de 0 à 1 le long des points : entre ses 5 et 95 % les plus ordinaires, pour qu'un arrêt ou un
         * mauvais point ne mange pas toutes les couleurs. [inverse] : la petite valeur est la rapide (une allure).
         */
        fun echelle(l: List<Double?>, inverse: Boolean = false): List<Double?> {
            val v = l.filterNotNull().filter { it.isFinite() }.sorted(); if (v.isEmpty()) return l.map { null }
            val bas = v[(v.size * .05).toInt()]; val haut = v[((v.size - 1) * .95).toInt()]; val e = haut - bas
            return l.map { x -> x?.takeIf { it.isFinite() }?.let { val u = if (e <= 0) .5 else ((it - bas) / e).coerceIn(.02, .98); if (inverse) 1 - u else u } }
        }
    }
}
