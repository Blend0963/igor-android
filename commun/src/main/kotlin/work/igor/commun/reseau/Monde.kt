package work.igor.commun.reseau

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.number
import work.igor.commun.objects
import work.igor.commun.strings
import work.igor.commun.text
import work.igor.commun.textOr
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * La carte du monde des connexions (nives.dns_map, lu par /site/app/lire), comme
 * la carte du mur igor-map-card : chaque réponse DNS de la fenêtre placée par
 * pays (bases libres de DB-IP, situées chez soi), un arc de la maison vers
 * chaque pays, épais selon le nombre de réponses ; un pays choisi montre ses
 * appareils, ses opérateurs et ses domaines. Le fond est celui du mur
 * (igor-world.json : Natural Earth, domaine public), embarqué dans l'application.
 */

/** Le fond : le contour des terres (un chemin SVG, 360 × 150) et le centre de chaque pays. */
data class Fond(val largeur: Float, val hauteur: Float, val terres: String, val centres: Map<String, Pt>, val source: String) {
    companion object {
        /** Null : illisible. */
        fun of(texte: String): Fond? {
            val o = runCatching { Json.parseToJsonElement(texte) }.getOrNull() as? JsonObject ?: return null
            val terres = o.text("land", 2_000_000) ?: return null
            val c = (o["c"] as? JsonObject)?.mapNotNull { (cc, v) ->
                val a = v as? JsonArray ?: return@mapNotNull null
                val x = (a.getOrNull(0) as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                val y = (a.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
                cc.uppercase() to Pt(x.toFloat(), y.toFloat())
            }?.toMap() ?: emptyMap()
            return Fond((o.number("w") ?: 360.0).toFloat(), (o.number("h") ?: 150.0).toFloat(), terres, c, o.textOr("src", 60))
        }
    }
}

data class Pays(val cc: String, val nombre: Int, val appareils: Map<String, Int>, val domaines: List<String>, val operateurs: List<String>)

/** La réponse de nives.dns_map. [statut] : ok, downloading, unavailable, error. */
data class CarteDns(
    val statut: String, val erreur: String?, val pays: List<Pays>, val total: Int, val situees: Int, val bloquees: Int,
    val bloqueesPar: Map<String, Int>, val maison: String,
) {
    companion object {
        fun of(e: JsonElement?): CarteDns? {
            val o = e as? JsonObject ?: return null
            fun compte(x: JsonObject?): Map<String, Int> = x?.entries?.take(50)?.mapNotNull { (k, v) ->
                (v as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.let { k.take(80) to it.toInt() }
            }?.toMap() ?: emptyMap()
            val pays = o.objects("countries").take(300).mapNotNull { c ->
                val cc = c.text("cc", 2)?.uppercase()?.takeIf { Regex("^[A-Z]{2}$").matches(it) } ?: return@mapNotNull null
                Pays(cc, (c.number("count") ?: 0.0).toInt(), compte(c["devices"] as? JsonObject), c.strings("domains", 120).take(12), c.strings("orgs", 60).take(8))
            }
            return CarteDns(o.textOr("status", 20), o.text("error", 300), pays, (o.number("total") ?: 0.0).toInt(), (o.number("located") ?: 0.0).toInt(),
                (o.number("blocked") ?: 0.0).toInt(), compte(o["blocked_by"] as? JsonObject), o.textOr("home", 2).uppercase())
        }
    }
}

/** Paris, quand le pays de la maison n'est pas connu (le mur prend la position de Home Assistant, que l'application n'a pas). */
val PARIS = Pt(182.35f, 41.15f)

data class LignePays(val cc: String, val nom: String, val nombre: Int, val part: Float)
/** Un arc de la maison au pays ; [controle] null : trop près, un point seulement. [epaisseur] en points d'écran. */
data class Arc(val cc: String, val de: Pt, val controle: Pt?, val vers: Pt, val epaisseur: Float, val rayon: Float)
data class DetailPays(val titre: String, val parties: List<Pair<String, List<String>>>)

data class VueMonde(
    val maison: Pt,
    val arcs: List<Arc>,
    val lignes: List<LignePays>,
    val resume: String,
    val note: String,
    val vide: String?,
    val detail: DetailPays?,
)

/** Ce que la carte dit et dessine ; [sel] : le pays choisi (« » : aucun, le détail du premier). [noms] : les noms donnés aux appareils. */
fun vueMonde(c: CarteDns?, fond: Fond?, noms: Map<String, String>, sel: String): VueMonde {
    val centres = fond?.centres ?: emptyMap()
    val maison = centres[c?.maison ?: ""] ?: PARIS
    val rows = c?.pays?.filter { it.cc in centres } ?: emptyList()
    val max = (rows.maxOfOrNull { it.nombre } ?: 1).coerceAtLeast(1)
    val arcs = rows.map { p ->
        val q = centres.getValue(p.cc)
        val dx = q.x - maison.x; val dy = q.y - maison.y
        val dist = sqrt(dx * dx + dy * dy)
        val part = sqrt(p.nombre.toFloat() / max)
        // Une courbe vers le haut, plus haute pour les pays lointains.
        val ctrl = if (dist > 1.5f) Pt((maison.x + q.x) / 2, (maison.y + q.y) / 2 - min(30f, dist * 0.35f)) else null
        Arc(p.cc, maison, ctrl, q, 1f + 3.2f * part, 0.8f + 2.2f * part)
    }
    val ok = c?.statut == "ok"
    val resume = if (ok) "${rows.size} pays · ${c!!.situees} réponses" + (if (c.bloquees > 0) " · ${c.bloquees} bloquées" else "") else ""
    val note = if (ok && c!!.total > 0) "${(100.0 * c.situees / c.total).roundToInt()} % des requêtes situées" else ""
    val vide = when {
        c == null || c.statut.isEmpty() -> "Lecture…"
        c.statut == "downloading" -> "Téléchargement des bases d'adresses (une fois par mois)…"
        !ok -> "Indisponible : " + (c.erreur?.takeIf { it.isNotBlank() } ?: c.statut)
        rows.isEmpty() -> if (fond == null) "Lecture…" else "Aucune réponse située sur la période."
        else -> null
    }
    fun qui(n: String) = noms[n] ?: n
    val detail = if (vide != null) null else {
        val cur = rows.firstOrNull { it.cc == sel } ?: rows.first()
        val parties = listOf(
            "appareils" to cur.appareils.map { (k, n) -> "${qui(k)} · $n" },
            "opérateurs" to cur.operateurs,
            "domaines" to cur.domaines,
        ) + if (sel.isEmpty() && c!!.bloqueesPar.isNotEmpty()) listOf("bloquées par appareil" to c.bloqueesPar.map { (k, n) -> "${qui(k)} · $n" }) else emptyList()
        DetailPays("${nomPays(cur.cc)} · ${cur.nombre} réponses", parties.filter { it.second.isNotEmpty() })
    }
    return VueMonde(
        maison, arcs,
        rows.map { LignePays(it.cc, nomPays(it.cc) + (it.operateurs.firstOrNull()?.let { o -> " · $o" } ?: ""), it.nombre, it.nombre.toFloat() / max) },
        resume, note, vide, detail,
    )
}

/** La part du monde à l'écran (unités du fond, 360 × 150), bornée comme le mur. */
data class Fenetre(val x: Float, val y: Float, val w: Float, val h: Float) {
    /** [f] > 1 : on s'éloigne ; autour de (cx, cy), le centre par défaut. */
    fun zoom(f: Float, cx: Float = x + w / 2, cy: Float = y + h / 2): Fenetre {
        val nw = (w * f).coerceIn(12f, 360f)
        val k = nw / w
        return Fenetre(cx - (cx - x) * k, cy - (cy - y) * k, nw, h * k).borne()
    }

    /** Glisse de (dx, dy) en unités du fond. */
    fun deplace(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy).borne()

    private fun borne(): Fenetre {
        val bw = min(360f, w); val bh = min(150f, h)
        return Fenetre(x.coerceIn(-bw * 0.3f, 360f - bw * 0.7f), y.coerceIn(-bh * 0.3f, 150f - bh * 0.7f), bw, bh)
    }

    companion object {
        val MONDE = Fenetre(0f, 0f, 360f, 150f)
        val EUROPE = Fenetre(166f, 16f, 58f, 42f)
    }
}

/** Le pays touché (en unités du fond) : le point le plus proche, à [rayon] près. */
fun paysTouche(p: Pt, arcs: List<Arc>, rayon: Float): String? =
    arcs.map { it.cc to (it.vers.x - p.x).let { d -> d * d } + (it.vers.y - p.y).let { d -> d * d } }
        .filter { it.second <= rayon * rayon }.minByOrNull { it.second }?.first
