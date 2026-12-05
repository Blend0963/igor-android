package work.igor.commun.reseau

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import work.igor.commun.human
import work.igor.commun.number
import work.igor.commun.objects
import work.igor.commun.strings
import work.igor.commun.text
import work.igor.commun.textOr
import java.text.Collator
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Le schéma du réseau complet (nives.net_map, lu par /site/app/lire), comme la
 * carte du mur igor-netmap-card : OPNsense en haut, un bloc par réseau (VLAN)
 * avec sa passerelle et ses appareils, les opérateurs d'internet à droite ; les
 * flux passent d'un réseau à l'autre par OPNsense. Trois mises en page (par
 * VLAN, arbre, libre), la recherche, les filtres, la fiche : tout ce qui décide
 * est ici, pur, essayé sur la JVM ; l'application ne fait que dessiner.
 * Seul ce qui traverse le routeur se voit.
 */

enum class Sorte { Routeur, Appareil, Distant }

/** Un pair WireGuard : connecté ou non, d'où (hors de la maison). */
data class Vpn(
    val enLigne: Boolean, val depuis: String, val cc: String, val operateur: String, val ou: String,
    val contactS: Double?, val recu: Double, val envoye: Double,
)

data class Noeud(
    val id: String, val sorte: Sorte, val nom: String, val ip: String = "", val mac: String = "", val wifi: String = "",
    val vlan: String = "", val fabricant: String = "", val signal: Double? = null, val cc: String = "", val vpn: Vpn? = null,
)

data class Flux(val a: String, val b: String, val nombre: Int, val octets: Double, val ports: List<String>)
data class Refus(val a: String, val b: String, val nombre: Int, val ports: List<String>, val regles: List<String>)
data class Regle(val active: Boolean, val action: String, val iface: String, val src: String, val dst: String, val port: String, val proto: String, val descr: String)
data class Vlan(val nom: String, val passerelle: String)

/** La réponse de nives.net_map ; [erreur] : ce que le service a dit à la place. */
data class SchemaReseau(
    val noeuds: List<Noeud>,
    val flux: List<Flux>,
    val refus: List<Refus>,
    val regles: List<Regle>,
    val notes: List<String>,
    val etats: Int,
    val vlans: List<Vlan>,
    val erreur: String?,
) {
    companion object {
        private const val MAX = 3000

        /** Null : rien de lisible (pas encore lu). Ce qui est mal formé est laissé de côté, jamais tout. */
        fun of(e: JsonElement?): SchemaReseau? {
            val o = e as? JsonObject ?: return null
            val noeuds = o.objects("nodes").take(MAX).mapNotNull(::noeud)
            val flux = o.objects("edges").take(MAX).mapNotNull { f ->
                Flux(f.text("a", 120) ?: return@mapNotNull null, f.text("b", 120) ?: return@mapNotNull null,
                    (f.number("count") ?: 0.0).toInt(), (f.number("bytes") ?: 0.0).coerceAtLeast(0.0), f.strings("ports", 40).take(8))
            }
            val refus = o.objects("blocked").take(MAX).mapNotNull { f ->
                Refus(f.text("a", 120) ?: return@mapNotNull null, f.text("b", 120) ?: return@mapNotNull null,
                    (f.number("count") ?: 0.0).toInt(), f.strings("ports", 40).take(8), f.strings("rules", 80).take(3))
            }
            val regles = o.objects("rules").take(500).map { r ->
                Regle((r["enabled"] as? kotlinx.serialization.json.JsonPrimitive)?.let { it.content != "false" && it.content != "0" } ?: false,
                    r.text("action", 20) ?: "pass", r.textOr("iface", 60), r.text("src", 80) ?: "any", r.text("dst", 80) ?: "any",
                    r.textOr("port", 40), r.textOr("proto", 20), r.textOr("descr", 80))
            }
            val vlans = o.objects("vlans").mapNotNull { v -> v.text("name", 60)?.takeIf { it.isNotBlank() }?.let { Vlan(it, v.textOr("gateway", 45)) } }
            return SchemaReseau(noeuds, flux, refus, regles, o.strings("notes", 300).take(20), (o.number("states") ?: 0.0).toInt(), vlans,
                o.text("error", 300)?.takeIf { it.isNotBlank() })
        }

        private fun noeud(n: JsonObject): Noeud? {
            val id = n.text("id", 120)?.takeIf { it.isNotBlank() } ?: return null
            val sorte = when (n.text("kind")) { "router" -> Sorte.Routeur; "device" -> Sorte.Appareil; "remote" -> Sorte.Distant; else -> return null }
            val vpn = (n["vpn"] as? JsonObject)?.let { v ->
                Vpn((v["online"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true", v.textOr("endpoint", 60), v.textOr("cc", 2),
                    v.textOr("org", 60), v.textOr("where", 20), v.number("handshake_s"), v.number("rx") ?: 0.0, v.number("tx") ?: 0.0)
            }
            return Noeud(id, sorte, n.textOr("name", 80), n.textOr("ip", 45), n.textOr("mac", 17), n.textOr("net", 60), n.textOr("vlan", 60),
                n.textOr("vendor", 60), n.number("signal"), n.textOr("cc", 2), vpn)
        }
    }
}

/** Les réseaux, leurs appareils et les opérateurs, nommés ; [noms] : les noms donnés par la carte (adresse ou MAC → nom). */
class Modele(val schema: SchemaReseau, private val noms: Map<String, String> = emptyMap()) {
    val parId: Map<String, Noeud> = LinkedHashMap<String, Noeud>().also { m -> schema.noeuds.forEach { m.putIfAbsent(it.id, it) } }
    val passerelles: Map<String, String> = schema.vlans.associate { it.nom to it.passerelle }
    val vlans: List<String> = (schema.vlans.map { it.nom } + parId.values.filter { it.sorte == Sorte.Appareil }.map(::vlanDuNoeud)).distinct().sorted()
    val appareils: Map<String, List<Noeud>> = run {
        val tri = Collator.getInstance(Locale.FRENCH)
        vlans.associateWith { v -> parId.values.filter { it.sorte == Sorte.Appareil && vlanDuNoeud(it) == v }.sortedWith { a, b -> tri.compare(nom(a), nom(b)).takeIf { it != 0 } ?: a.id.compareTo(b.id) } }
    }
    /** Triés par identifiant : le même réseau lu dans un autre ordre se dessine pareil. */
    val distants: List<Noeud> = parId.values.filter { it.sorte == Sorte.Distant }.sortedBy { it.id }

    private fun vlanDuNoeud(n: Noeud) = n.vlan.ifBlank { "autre" }

    /** L'indice de sa couleur (huit, comme le mur) ; -1 pour ce qui n'est pas un réseau. */
    fun couleur(v: String): Int = vlans.indexOf(v).let { if (it < 0) -1 else it % 8 }

    fun nom(n: Noeud?): String {
        if (n == null) return ""
        return noms[n.ip] ?: noms[n.mac] ?: noms[n.id] ?: n.nom.ifBlank { n.id }
    }

    fun nomDe(id: String): String = parId[id]?.let(::nom) ?: id

    /** Le réseau d'un nœud : le sien pour un appareil, « internet », « router », ou rien. */
    fun vlanDe(id: String): String {
        val n = parId[id] ?: return ""
        return when (n.sorte) { Sorte.Appareil -> vlanDuNoeud(n); Sorte.Distant -> "internet"; Sorte.Routeur -> "router" }
    }

    fun montre(id: String, caches: Set<String>, internet: Boolean): Boolean {
        val n = parId[id] ?: return false
        return when (n.sorte) { Sorte.Appareil -> vlanDuNoeud(n) !in caches; Sorte.Distant -> internet; Sorte.Routeur -> true }
    }
}

// ── La mise en page ────────────────────────────────────────────────────────────

enum class ModeSchema { Vlan, Arbre, Libre }

data class Pt(val x: Float, val y: Float)
data class Bloc(val x: Float, val y: Float, val w: Float, val h: Float)

/** Où est chaque chose, en unités du dessin (le zoom s'applique par-dessus). */
data class Disposition(
    val mode: ModeSchema,
    val pos: Map<String, Pt>,
    val blocs: Map<String, Bloc>,
    val moyeux: Map<String, Pt>,
    val busArbre: Float,
    val busY: Float = 74f,
)

private const val MARGE = 16f

/** La mise en page du mur, à l'identique : [gardees] (mode libre) l'emportent ; [caches] : les réseaux masqués. */
fun disposer(m: Modele, mode: ModeSchema, largeur: Float, hauteur: Float, internet: Boolean, caches: Set<String>, gardees: Map<String, Pt>): Disposition {
    val p = LinkedHashMap<String, Pt>()
    val b = LinkedHashMap<String, Bloc>()
    val moyeux = LinkedHashMap<String, Pt>()
    val net = internet && m.distants.isNotEmpty()
    val w = if (net && largeur < 640f) 640f else largeur
    val rw = if (net) 190f else 0f
    val aw = w - 2 * MARGE - if (net) rw + 14f else 0f
    val vis = m.vlans.filter { it !in caches }
    if (net) {
        val tx = w - MARGE - rw + 12f
        p["net:hub"] = Pt(tx, 44f)
        m.distants.forEachIndexed { i, r -> p[r.id] = Pt(tx + 24f, 92f + i * 26f) }
    }
    var bus = 0f
    if (mode == ModeSchema.Arbre) {
        p["router"] = Pt(MARGE + 26f, 44f)
        val colw = 175f; val x0 = MARGE + 270f
        val per = max(1, floor((MARGE + aw - x0) / colw).toInt())
        var y = 112f
        bus = MARGE + 250f
        for (v in vis) {
            val list = m.appareils.getValue(v)
            moyeux[v] = Pt(MARGE + 70f, y)
            list.forEachIndexed { j, d -> p[d.id] = Pt(x0 + (j % per) * colw, y + (j / per) * 26f) }
            y += max(1, ceil(list.size / per.toDouble()).toInt()) * 26f + 34f
        }
    } else {
        p["router"] = Pt(MARGE + aw / 2, 44f)
        val gap = 14f; val minw = 230f
        val cols = max(1, min(max(vis.size, 1), floor((aw + gap) / (minw + gap)).toInt()))
        val bw = (aw - (cols - 1) * gap) / cols
        var yy = 96f; var rowH = 0f
        vis.forEachIndexed { i, v ->
            val c = i % cols
            if (c == 0 && i > 0) { yy += rowH + gap; rowH = 0f }
            val list = m.appareils.getValue(v)
            val inner = if (list.size > 8 && bw >= 400f) 2 else 1
            val rows = max(1, ceil(list.size / inner.toDouble()).toInt())
            val bh = 34f + rows * 24f + 6f
            val bx = MARGE + c * (bw + gap)
            b[v] = Bloc(bx, yy, bw, bh)
            rowH = max(rowH, bh)
            list.forEachIndexed { j, d -> p[d.id] = Pt(bx + 24f + (j % inner) * (bw / inner), yy + 34f + (j / inner) * 24f + 10f) }
        }
    }
    if (mode == ModeSchema.Libre) {
        for (id in p.keys.toList()) gardees[id]?.let { p[id] = it }
        for (v in vis) {
            val list = m.appareils.getValue(v).mapNotNull { p[it.id] }
            if (list.isEmpty()) { val g = gardees["vlan:$v"]; val old = b[v]; if (g != null && old != null) b[v] = old.copy(x = g.x, y = g.y); continue }
            val x0 = list.minOf { it.x }; val y0 = list.minOf { it.y }; val x1 = list.maxOf { it.x }; val y1 = list.maxOf { it.y }
            b[v] = Bloc(x0 - 24f, y0 - 44f, max(230f, x1 - x0 + 190f), y1 - y0 + 60f)
        }
    }
    return Disposition(mode, p, b, moyeux, bus)
}

/** Ce qui est à l'écran, gardé (arrondi) : le passage en « libre » ne fait rien bouger. */
fun figer(d: Disposition): Map<String, Pt> = d.pos.mapValues { (_, p) -> Pt(p.x.roundToInt().toFloat(), p.y.roundToInt().toFloat()) }

/** Déplace un appareil, ou tout un réseau (« vlan:X ») et ses appareils, de (dx, dy) en unités du dessin. */
fun deplacer(gardees: Map<String, Pt>, d: Disposition, m: Modele, cible: String, dx: Float, dy: Float): Map<String, Pt> {
    val out = HashMap(gardees)
    fun bouge(id: String) { val p = out[id] ?: d.pos[id] ?: return; out[id] = Pt(p.x + dx, p.y + dy) }
    if (cible.startsWith("vlan:")) {
        val v = cible.removePrefix("vlan:")
        m.appareils[v]?.forEach { bouge(it.id) }
        d.blocs[v]?.let { out["vlan:$v"] = Pt(it.x + dx, it.y + dy) }
    } else bouge(cible)
    return out
}

/** Où un réseau rejoint OPNsense : le coin de son bloc, ou son moyeu dans l'arbre. */
fun ancre(d: Disposition, v: String): Pt? =
    if (d.mode == ModeSchema.Arbre) d.moyeux[v] else d.blocs[v]?.let { Pt(it.x - 6f, it.y + 13f) }

// ── La vue : zoom et déplacement ───────────────────────────────────────────────

/** Le dessin à l'écran : écran = dessin × k + (x, y). */
data class Vue(val k: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    fun zoom(f: Float, cx: Float, cy: Float): Vue {
        val nk = (k * f).coerceIn(0.25f, 4f)
        val g = nk / k
        return Vue(nk, cx - (cx - x) * g, cy - (cy - y) * g)
    }

    fun deplace(dx: Float, dy: Float) = copy(x = x + dx, y = y + dy)

    /** Le point du dessin sous un point de l'écran. */
    fun versDessin(sx: Float, sy: Float) = Pt((sx - x) / k, (sy - y) / k)
}

/** Tout tient à l'écran ; [seulementSiBesoin] : déjà dedans, la vue reste à 1. */
fun ajuster(d: Disposition, largeur: Float, hauteur: Float, seulementSiBesoin: Boolean): Vue {
    var x0 = Float.POSITIVE_INFINITY; var y0 = Float.POSITIVE_INFINITY; var x1 = Float.NEGATIVE_INFINITY; var y1 = Float.NEGATIVE_INFINITY
    fun grow(x: Float, y: Float) { x0 = min(x0, x); y0 = min(y0, y); x1 = max(x1, x); y1 = max(y1, y) }
    d.pos.values.forEach { grow(it.x - 20f, it.y - 20f); grow(it.x + 160f, it.y + 20f) }
    d.blocs.values.forEach { grow(it.x, it.y); grow(it.x + it.w, it.y + it.h) }
    if (!x0.isFinite()) return Vue()
    val k = minOf(1.6f, (largeur - 16f) / (x1 - x0), (hauteur - 16f) / (y1 - y0))
    if (seulementSiBesoin && k >= 1f && x0 >= 0f && y0 >= 0f && x1 <= largeur && y1 <= hauteur) return Vue()
    return Vue(k, (largeur - (x1 - x0) * k) / 2 - x0 * k, 8f - y0 * k)
}

// ── Les flux, les filtres ──────────────────────────────────────────────────────

/** Les flux dont les deux bouts se voient (réseaux masqués et internet compris). */
fun fluxMontres(m: Modele, d: Disposition, caches: Set<String>, internet: Boolean): List<Flux> =
    m.schema.flux.filter { m.montre(it.a, caches, internet) && m.montre(it.b, caches, internet) && it.a in d.pos && it.b in d.pos }

fun refusMontres(m: Modele, d: Disposition, caches: Set<String>, internet: Boolean): List<Refus> =
    m.schema.refus.filter { m.montre(it.a, caches, internet) && m.montre(it.b, caches, internet) && it.a in d.pos && it.b in d.pos }

/** Le nombre de refus de chaque bloc, dans son en-tête. */
fun refusParBloc(m: Modele, refus: List<Refus>, d: Disposition): Map<String, Int> {
    val out = LinkedHashMap<String, Int>()
    if (d.mode == ModeSchema.Arbre) return out
    for (r in refus) for (id in listOf(r.a, r.b)) { val v = m.vlanDe(id); if (v in d.blocs) out[v] = (out[v] ?: 0) + r.nombre }
    return out
}

/** L'épaisseur d'un flux selon son trafic (le plus gros : 3,2). */
fun epaisseur(octets: Double, plusGros: Double): Float {
    val maxB = max(plusGros, 1.0)
    return (0.8 + 2.4 * sqrt(ln(1 + octets) / ln(1 + maxB))).toFloat()
}

sealed interface Trace {
    /** Dans un même réseau : une courbe. */
    data class Courbe(val a: Pt, val c: Pt, val b: Pt) : Trace
    /** D'un réseau à l'autre : par le bord des blocs, jusqu'à OPNsense, puis de l'autre côté. */
    data class Ligne(val points: List<Pt>) : Trace
}

/** Le chemin d'un flux, comme le mur ; null si un bout n'est pas à l'écran. */
fun trace(a: String, b: String, m: Modele, d: Disposition): Trace? {
    val pa = d.pos[a] ?: return null
    val pb = d.pos[b] ?: return null
    val va = m.vlanDe(a); val vb = m.vlanDe(b)
    if (va == vb && va != "internet" && va != "router") return Trace.Courbe(pa, Pt((pa.x + pb.x) / 2 + 30f, (pa.y + pb.y) / 2), pb)
    val r = d.pos["router"] ?: return null
    val hub = d.pos["net:hub"]
    fun jambe(p: Pt, v: String): List<Pt> {
        if (v == "router") return listOf(p)
        if (v == "internet") return if (hub != null) listOf(p, Pt(hub.x, p.y), hub) else listOf(p)
        val an = ancre(d, v) ?: return listOf(p)
        if (d.mode == ModeSchema.Arbre) {
            val bus = d.busArbre
            return listOf(p, Pt(p.x - 13f, p.y), Pt(p.x - 13f, p.y - 13f), Pt(bus, p.y - 13f), Pt(bus, an.y), Pt(an.x + 12f, an.y))
        }
        return listOf(p, Pt(p.x - 13f, p.y), Pt(p.x - 13f, p.y - 12f), Pt(an.x, p.y - 12f), Pt(an.x, d.busY))
    }
    val ja = jambe(pa, va); val jb = jambe(pb, vb).reversed()
    return Trace.Ligne(ja + listOf(Pt(r.x, ja.last().y), r, Pt(r.x, jb.first().y)) + jb)
}

/** Les liens fixes : de OPNsense à chaque réseau (par le haut, ou le tronc de l'arbre), à internet et à ses opérateurs. */
fun liens(m: Modele, d: Disposition, caches: Set<String>): List<List<Pt>> {
    val r = d.pos["router"] ?: return emptyList()
    val out = mutableListOf<List<Pt>>()
    for (v in m.vlans) {
        if (v in caches) continue
        val an = ancre(d, v) ?: continue
        if (d.mode == ModeSchema.Arbre) {
            out += listOf(r, Pt(r.x, an.y), Pt(an.x - 11f, an.y))
            for (dv in m.appareils.getValue(v)) {
                val p = d.pos[dv.id] ?: continue
                out += listOf(Pt(an.x + 12f, an.y), Pt(d.busArbre, an.y), Pt(d.busArbre, p.y - 13f), Pt(p.x - 13f, p.y - 13f), Pt(p.x - 13f, p.y), Pt(p.x - 7f, p.y))
            }
        } else out += listOf(r, Pt(r.x, d.busY), Pt(an.x, d.busY), an, Pt(an.x + 6f, an.y))
    }
    return out
}

// ── La sélection ───────────────────────────────────────────────────────────────

/*
 * La sélection, comme le mur : "" (rien : OPNsense en fiche), "router", "net:hub" (internet),
 * "vlan:<réseau>", ou l'identifiant d'un nœud.
 */

/** Le flux a → b concerne-t-il la sélection ? */
fun implique(a: String, b: String, sel: String, m: Modele): Boolean {
    if (sel.isEmpty() || sel == "router" || a == sel || b == sel) return true
    if (sel.startsWith("vlan:")) { val v = sel.removePrefix("vlan:"); return m.vlanDe(a) == v || m.vlanDe(b) == v }
    if (sel == "net:hub") return m.vlanDe(a) == "internet" || m.vlanDe(b) == "internet"
    return false
}

/** Un nœud sans rapport avec la sélection se dessine pâle. */
fun estPale(id: String, sel: String, m: Modele): Boolean {
    if (sel.isEmpty() || sel == id || sel == "router") return false
    if (sel.startsWith("vlan:") && m.vlanDe(id) == sel.removePrefix("vlan:")) return false
    return m.schema.flux.none { (it.a == sel && it.b == id) || (it.b == sel && it.a == id) }
}

/** Ce qu'un toucher sur le dessin (en unités du dessin) désigne : un nœud, l'en-tête d'un bloc, sinon rien. */
fun touche(p: Pt, m: Modele, d: Disposition, k: Float): String? {
    val rayon = 18f / k.coerceAtLeast(0.25f)
    var best: String? = null; var bestD = Float.MAX_VALUE
    for ((id, q) in d.pos) {
        val dist = abs(q.x - p.x) + abs(q.y - p.y)
        if (dist < rayon && dist < bestD) { best = id; bestD = dist }
    }
    if (best != null) return best
    if (d.mode == ModeSchema.Arbre) return null
    for ((v, b) in d.blocs) if (p.x >= b.x && p.x <= b.x + b.w && p.y >= b.y && p.y <= b.y + 26f) return "vlan:$v"
    return null
}

// ── La recherche ───────────────────────────────────────────────────────────────

/** Le nœud répond-il à la recherche [q] (nom, nom donné ou adresse) ? OPNsense, jamais. */
fun correspond(m: Modele, n: Noeud, q: String): Boolean {
    val t = q.trim().lowercase()
    if (t.isEmpty() || n.sorte == Sorte.Routeur) return false
    return m.nom(n).lowercase().contains(t) || n.ip.contains(t)
}

/** Le premier nœud à l'écran qui répond à [q] (« Entrée » dans la recherche). */
fun premier(m: Modele, q: String, d: Disposition): String? = m.parId.values.firstOrNull { correspond(m, it, q) && it.id in d.pos }?.id

// ── La fiche ───────────────────────────────────────────────────────────────────

/** Une ligne de la fiche ; [va] : ce qu'un toucher choisit ; [vlan] : la pastille de sa couleur. */
data class LigneFiche(val gauche: String, val droite: String = "", val va: String? = null, val vlan: String? = null)
data class SectionFiche(val titre: String?, val lignes: List<LigneFiche> = emptyList(), val vide: String? = null, val alertes: List<String> = emptyList(), val pied: String? = null)
data class Fiche(val titre: String, val sous: List<String>, val sections: List<SectionFiche>)

private fun ports(p: List<String>) = if (p.isNotEmpty()) " · " + p.joinToString(", ") else ""

/** La fiche de la sélection, comme le panneau du mur. [flux] : ceux qui se voient. */
fun fiche(m: Modele, sel: String, flux: List<Flux>): Fiche {
    val refus = m.schema.refus
    fun koLigne(e: Refus) = LigneFiche(m.nomDe(e.a) + " → " + m.nomDe(e.b) + ports(e.ports) + (e.regles.firstOrNull()?.let { " · $it" } ?: ""), "×${e.nombre}")
    fun fluxLigne(e: Flux) = LigneFiche(m.nomDe(e.a) + " → " + m.nomDe(e.b) + ports(e.ports), human(e.octets))

    if (sel.startsWith("vlan:")) {
        val v = sel.removePrefix("vlan:")
        if (v in m.vlans) {
            val devs = m.appareils.getValue(v)
            val per = HashMap<String, Double>()
            flux.forEach { e -> listOf(e.a, e.b).forEach { if (m.vlanDe(it) == v) per[it] = (per[it] ?: 0.0) + e.octets } }
            val s = mutableListOf(SectionFiche("appareils", devs.sortedByDescending { per[it.id] ?: 0.0 }.map { dv ->
                val nom = m.nom(dv)
                LigneFiche(nom + if (dv.ip.isNotEmpty() && nom != dv.ip) "  ${dv.ip}" else "", human(per[dv.id] ?: 0.0), dv.id)
            }))
            val sort = flux.filter { m.vlanDe(it.a) == v && m.vlanDe(it.b) != v }.sortedByDescending { it.octets }.take(12)
            if (sort.isNotEmpty()) s += SectionFiche("vers les autres réseaux", sort.map(::fluxLigne))
            val ko = refus.filter { m.vlanDe(it.a) == v || m.vlanDe(it.b) == v }
            if (ko.isNotEmpty()) s += SectionFiche("refusé par le pare-feu", ko.take(12).map(::koLigne))
            val rl = reglesDe(m, v)
            if (rl.isNotEmpty()) s += SectionFiche("règles", rl.take(20).map(::regleLigne))
            return Fiche(v, listOf((m.passerelles[v]?.takeIf { it.isNotBlank() }?.let { "passerelle $it · " } ?: "") + "${devs.size} appareils"), s)
        }
    }
    if (sel == "net:hub") {
        val tot = LinkedHashMap<String, Double>()
        flux.forEach { e -> listOf(e.a, e.b).forEach { if (m.vlanDe(it) == "internet") tot[it] = (tot[it] ?: 0.0) + e.octets } }
        return Fiche("internet", emptyList(), listOf(SectionFiche("opérateurs", tot.keys.sortedByDescending { tot[it] }.map { LigneFiche(m.nomDe(it), human(tot.getValue(it)), it) })))
    }
    val n = m.parId[sel]
    if (n != null && n.sorte != Sorte.Routeur) return ficheNoeud(m, n, flux, refus, ::koLigne)

    // OPNsense : le trafic de chaque réseau vers les autres, réseau à réseau, ce qui est refusé, ce qui est à vérifier.
    val t = parReseau(m, flux)
    val lignes = m.vlans.map { v ->
        val x = t[v] ?: (0.0 to 0.0)
        LigneFiche(v + (m.passerelles[v]?.takeIf { it.isNotBlank() }?.let { "  $it" } ?: "") + " · ${m.appareils.getValue(v).size}", "↑${human(x.first)} ↓${human(x.second)}", "vlan:$v", v)
    } + listOfNotNull(t["internet"]?.let { LigneFiche("internet", "↑${human(it.first)} ↓${human(it.second)}", "net:hub") })
    val s = mutableListOf(SectionFiche("par réseau · trafic vers les autres", lignes))
    val paires = LinkedHashMap<String, Pair<Double, LinkedHashSet<String>>>()
    for (e in flux) {
        val va = m.vlanDe(e.a); val vb = m.vlanDe(e.b)
        if (va == vb) continue
        val k = "${nomReseau(va)} → ${nomReseau(vb)}"
        val p = paires[k] ?: (0.0 to LinkedHashSet())
        p.second.addAll(e.ports)
        paires[k] = (p.first + e.octets) to p.second
    }
    val cles = paires.keys.sortedByDescending { paires.getValue(it).first }.take(14)
    if (cles.isNotEmpty()) s += SectionFiche("entre réseaux", cles.map { k -> LigneFiche(k + ports(paires.getValue(k).second.take(3)), human(paires.getValue(k).first)) })
    if (refus.isNotEmpty()) s += SectionFiche("refusé par le pare-feu (journal)", refus.take(12).map(::koLigne))
    val sansNom = m.parId.values.count { it.sorte == Sorte.Appareil && m.nom(it) == it.ip }
    val notes = m.schema.notes + listOfNotNull(sansNom.takeIf { it > 0 }?.let { "$it appareil${if (it > 1) "s" else ""} sans nom" })
    if (m.schema.regles.isNotEmpty()) s += SectionFiche(null, pied = "${m.schema.regles.size} règles lues")
    if (notes.isNotEmpty()) s += SectionFiche("à vérifier", alertes = notes)
    return Fiche("OPNsense", emptyList(), s)
}

private fun nomReseau(v: String) = if (v == "router") "OPNsense" else v

/** Ce qui sort de chaque réseau, et ce qui y entre, depuis ou vers un autre. */
private fun parReseau(m: Modele, flux: List<Flux>): Map<String, Pair<Double, Double>> {
    val t = HashMap<String, Pair<Double, Double>>()
    for (e in flux) {
        val va = m.vlanDe(e.a); val vb = m.vlanDe(e.b)
        if (va == vb) continue
        t[va] = (t[va] ?: (0.0 to 0.0)).let { (it.first + e.octets) to it.second }
        t[vb] = (t[vb] ?: (0.0 to 0.0)).let { it.first to (it.second + e.octets) }
    }
    return t
}

private fun reglesDe(m: Modele, v: String): List<Regle> {
    val k = v.lowercase()
    return m.schema.regles.filter { r -> listOf(r.iface, r.src, r.dst, r.descr).any { it.lowercase().contains(k) } }
}

private fun regleLigne(r: Regle) = LigneFiche(
    (when (r.action) { "pass" -> "passe"; "block" -> "bloque"; else -> r.action }) + " · " +
        (if (r.descr.isNotEmpty()) r.descr + " · " else "") + r.src + " → " + r.dst + (if (r.port.isNotEmpty()) ":" + r.port else "") +
        (if (r.proto.isNotEmpty() && r.proto != "any") " " + r.proto else "") + (if (r.active) "" else " (inactive)"),
)

private fun ficheNoeud(m: Modele, n: Noeud, flux: List<Flux>, refus: List<Refus>, koLigne: (Refus) -> LigneFiche): Fiche {
    val info = mutableListOf<String>()
    if (n.ip.isNotEmpty()) info += n.ip
    if (n.mac.isNotEmpty()) info += n.mac
    if (n.sorte == Sorte.Appareil) info += "réseau " + n.vlan.ifBlank { "?" }
    if (n.wifi.isNotEmpty() && n.wifi != n.vlan) info += "wi-fi " + n.wifi + (n.signal?.let { " · ${it.roundToInt()} dBm" } ?: "")
    if (n.fabricant.isNotEmpty()) info += n.fabricant
    if (n.cc.isNotEmpty()) info += nomPays(n.cc)
    n.vpn?.let { vp ->
        val ago = vp.contactS
        info += if (vp.enLigne) "connecté au VPN, hors de la maison"
        else "VPN : pas connecté" + (ago?.let { " (dernier contact il y a " + (if (it < 3600) "${(it / 60).roundToInt()} min" else if (it < 86400) "${(it / 3600).roundToInt()} h" else "${(it / 86400).roundToInt()} j") + ")" } ?: "")
        if (vp.depuis.isNotEmpty()) info += "depuis " + vp.depuis + (if (vp.cc.isNotEmpty()) " · " + nomPays(vp.cc) else "") +
            (if (vp.operateur.isNotEmpty()) " · " + vp.operateur else "") + (if (vp.ou == "local") " (adresse privée : le réseau local ou un partage de connexion)" else "")
        if (vp.recu > 0 || vp.envoye > 0) info += "reçu ${human(vp.recu)} · envoyé ${human(vp.envoye)}"
    }
    val s = mutableListOf<SectionFiche>()
    val ko = refus.filter { it.a == n.id || it.b == n.id }
    if (ko.isNotEmpty()) s += SectionFiche("refusé par le pare-feu", ko.map(koLigne))
    val miens = flux.filter { it.a == n.id || it.b == n.id }.sortedByDescending { it.octets }
    s += SectionFiche("connexions", miens.map { e ->
        val autre = if (e.a == n.id) e.b else e.a
        LigneFiche((if (e.a == n.id) "→ " else "← ") + m.nomDe(autre) + ports(e.ports), human(e.octets), autre)
    }, vide = if (miens.isEmpty()) "aucune à travers le routeur" else null)
    return Fiche(m.nom(n), info, s)
}

/** « 12 appareils · 4 réseaux · 310 connexions ». */
fun resume(m: Modele, caches: Set<String>): String {
    val vis = m.vlans.filter { it !in caches }
    return "${vis.sumOf { m.appareils.getValue(it).size }} appareils · ${vis.size} réseaux · ${m.schema.etats} connexions"
}

/** Le nom d'un pays en français (« FR » → « France ») ; le code tel quel s'il n'est pas connu. */
fun nomPays(cc: String): String {
    if (cc.isBlank()) return ""
    val n = Locale("", cc.uppercase()).getDisplayCountry(Locale.FRENCH)
    return n.ifBlank { cc.uppercase() }
}
