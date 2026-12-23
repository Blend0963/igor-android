package work.igor.commun.explorer

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

/** Une station de ski (croquis 188) : un domaine nommé d'OpenStreetMap ; [boite] : ses deux coins, sud-ouest et nord-est. */
data class StationSki(val id: String, val nom: String, val point: PointGeo, val alpin: Int, val fond: Int, val boite: List<PointGeo>)

data class ListeStations(val enAttente: Boolean, val stations: List<StationSki>)

/** Le dénivelé (en descendant) et la pente moyenne d'une piste. */
data class MesurePiste(val deniveleM: Int, val pentePct: Int)

/**
 * Une station à la fois (croquis 188) : une épingle par station, puis son domaine seul, trié par couleur. Ce que la carte
 * dessine est écrit ici (GeoJSON), les calques dans [StyleDepartsSport]. Rien sur l'ouverture des pistes : OpenStreetMap ne la dit pas.
 */
object StationsSki {
    const val EN_VUE_MAX = 40
    /** La vue se partage en cases, ce nombre en hauteur : chacune montre sa plus grande station avant qu'une autre en montre deux. */
    private const val CASES = 9
    /** « À moins de 2 h » : une estimation, la distance à vol d'oiseau × 1,3 à 70 km/h. */
    const val PROCHE_MIN = 120.0
    const val REESSAI_MS = 15_000L
    const val CHARGEMENT = "Les stations de ski se préparent…"
    const val LARGEUR = 4.0
    const val LARGEUR_TRIEE = 5.0
    private const val GRIS = "rgba(150,165,195,0.26)"
    private const val PREFIXE_IMAGE = "sport-station-"
    private val IDENT = Regex("^[wr][0-9]{1,12}$")

    private fun JsonObject.t(n: String) = (this[n] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.d(n: String) = (this[n] as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.i(n: String) = (this[n] as? JsonPrimitive)?.intOrNull

    /** La réponse de `stations` ; null si ce n'en est pas une (un igor-geo d'avant). */
    fun lis(e: JsonElement): ListeStations? {
        val o = e as? JsonObject ?: return null
        if ((o["ok"] as? JsonPrimitive)?.booleanOrNull != true) return null
        val l = o["stations"] as? JsonArray ?: return null
        return ListeStations((o["pending"] as? JsonPrimitive)?.booleanOrNull == true, l.mapNotNull { x ->
            val s = x as? JsonObject ?: return@mapNotNull null
            val b = (s["boite"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull }?.takeIf { it.size == 4 } ?: return@mapNotNull null
            StationSki(
                s.t("id")?.takeIf(IDENT::matches) ?: return@mapNotNull null, s.t("nom")?.take(60)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null,
                PointGeo(s.d("lat") ?: return@mapNotNull null, s.d("lon") ?: return@mapNotNull null), s.i("alpin") ?: 0, s.i("fond") ?: 0,
                listOf(PointGeo(b[1], b[0]), PointGeo(b[3], b[2])),
            )
        })
    }

    private fun pistes(n: Int) = if (n > 1) "$n pistes" else "$n piste"

    fun sousTitre(s: StationSki): String = if (s.alpin == 0) "fond seulement" else pistes(s.alpin) + if (s.fond > 0) " · fond" else ""

    fun minutes(ici: PointGeo, s: StationSki): Double = Sentiers.distanceM(ici, s.point) / 1000 * 1.3 / 70 * 60

    fun montrees(l: List<StationSki>, fond: Boolean, proche: Boolean, ici: PointGeo?): List<StationSki> =
        l.filter { (!fond || it.fond > 0) && (!proche || ici == null || minutes(ici, it) <= PROCHE_MIN) }

    /** « Ski en station » dans les Sorties : la plus proche d'abord, ou celle qui a le plus de pistes ([grandes], ou sans lieu). */
    fun autourDe(l: List<StationSki>, ici: PointGeo?, grandes: Boolean, fond: Boolean): List<StationSki> =
        montrees(l, fond, false, null).let { m -> if (grandes || ici == null) m.sortedByDescending { it.alpin + it.fond } else m.sortedBy { Sentiers.distanceM(ici, it.point) } }

    /**
     * Celles que l'on regarde, [EN_VUE_MAX] au plus : chacune a son image (son nom), donc pas la France entière d'un coup.
     * Réparties sur la vue : sans cela, les Alpes prenaient toutes les places et le Massif central semblait vide.
     */
    fun enVue(l: List<StationSki>, sud: Double, ouest: Double, nord: Double, est: Double): List<StationSki> {
        val vues = l.filter { it.point.lat in sud..nord && it.point.lon in ouest..est }.sortedByDescending { it.alpin + it.fond }
        if (vues.size <= EN_VUE_MAX) return vues
        // Des cases fixes sur le terrain (un pas en puissance de deux) : glisser la carte ne change pas les stations choisies.
        val pas = 2.0.pow(floor(log2((nord - sud).coerceIn(1e-4, 180.0) / CASES)))
        val rangs = HashMap<Pair<Int, Int>, Int>()
        return vues.map { s -> s to rangs.merge(floor(s.point.lat / pas).toInt() to floor(s.point.lon / (1.4 * pas)).toInt(), 1, Int::plus)!! }
            .sortedBy { it.second }.take(EN_VUE_MAX).map { it.first }
    }

    /** La liste à garder sur le téléphone, telle que [lis] la relit : au lancement suivant, les stations sont là tout de suite. */
    fun ecris(l: List<StationSki>): String = buildJsonObject {
        put("ok", true)
        putJsonArray("stations") { for (s in l) addJsonObject {
            put("id", s.id); put("nom", s.nom); put("lat", s.point.lat); put("lon", s.point.lon); put("alpin", s.alpin); put("fond", s.fond)
            putJsonArray("boite") { add(s.boite.first().lon); add(s.boite.first().lat); add(s.boite.last().lon); add(s.boite.last().lat) }
        } }
    }.toString()

    /** Chercher une station par son nom, sans se soucier des accents ; celles qui commencent ainsi d'abord. */
    fun cherche(l: List<StationSki>, q: String): List<StationSki> {
        fun plat(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
        val v = plat(q).takeIf { it.length >= 2 } ?: return emptyList()
        return l.filter { v in plat(it.nom) }.sortedWith(compareBy({ !plat(it.nom).startsWith(v) }, { -(it.alpin + it.fond) })).take(5)
    }

    /* ----- le domaine d'une station ----- */

    /** Les morceaux d'une même piste (même nom, même sorte, même couleur) réunis et mis bout à bout ; les autres tels quels. */
    fun reunit(l: List<Piste>): List<Piste> =
        l.groupBy { if (it.nom.isBlank() || it.sorte == Piste.Sorte.REMONTEE) "#${it.id}" else "${it.nom.trim().lowercase()}|${it.sorte}|${it.niveau}" }
            .values.map { g -> if (g.size == 1) g[0] else g[0].copy(traces = boutABout(g.flatMap { it.traces })) }

    private fun boutABout(l: List<List<PointGeo>>): List<List<PointGeo>> {
        val reste = l.filter { it.size >= 2 }.toMutableList()
        val faits = mutableListOf<List<PointGeo>>()
        while (reste.isNotEmpty()) {
            var t = reste.removeAt(0)
            while (true) {
                val i = reste.indexOfFirst { it.first() == t.last() || it.last() == t.first() }
                if (i < 0) break
                val m = reste.removeAt(i)
                t = if (m.first() == t.last()) t + m.drop(1) else m + t.drop(1)
            }
            faits += t
        }
        return faits
    }

    private fun Piste.descend() = sorte != Piste.Sorte.REMONTEE

    /**
     * Combien de pistes parmi celles que [choix] retient : celles qui ont un nom. Les morceaux sans nom (liaisons, variantes)
     * sont dessinés mais pas comptés, sauf si presque aucune piste du domaine n'a de nom (moins d'un quart), ou aucune de
     * celles retenues. La même règle qu'igor-geo pour les épingles (stations.py, compte).
     */
    private fun compte(l: List<Piste>, choix: (Piste) -> Boolean): Int {
        val toutes = l.filter { it.descend() }
        val prises = toutes.filter(choix)
        val nommees = prises.count { it.nom.isNotBlank() }
        return if (nommees == 0 || 4 * toutes.count { it.nom.isNotBlank() } < toutes.size) prises.size else nommees
    }

    /** Combien de pistes de chaque couleur, dans l'ordre vertes, bleues, rouges, noires ; aucune : la couleur n'y est pas. */
    fun comptes(l: List<Piste>): Map<Piste.Niveau, Int> =
        listOf(Piste.Niveau.VERT, Piste.Niveau.BLEU, Piste.Niveau.ROUGE, Piste.Niveau.NOIR).associateWith { n -> compte(l) { it.niveau == n } }.filterValues { it > 0 }

    fun garde(p: Piste, filtre: Set<Piste.Niveau>): Boolean = p.descend() && (filtre.isEmpty() || p.niveau in filtre)

    /** Le mot de la barre du bas : « 82 pistes · 24 remontées », ou « 27 pistes montrées » quand on trie. */
    fun resume(l: List<Piste>, filtre: Set<Piste.Niveau>): String {
        val n = compte(l) { garde(it, filtre) }
        if (filtre.isNotEmpty()) return pistes(n) + if (n > 1) " montrées" else " montrée"
        val r = l.count { !it.descend() }
        return pistes(n) + if (r > 0) " · $r remontée" + (if (r > 1) "s" else "") else ""
    }

    /**
     * Le domaine à dessiner : les pistes gardées par [filtre] (vide : toutes) à leur couleur, les autres en gris pâle, les
     * remontées fines et grises, et le nom de chaque piste gardée. [choisie] : une piste est touchée, elle est dessinée à
     * part ([TracesSport.geojson]) ; ici, il ne reste que les remontées. [seules] : un départ est touché, les autres pistes pâlissent.
     */
    fun domaine(l: List<Piste>, filtre: Set<Piste.Niveau>, choisie: String? = null, seules: Set<String>? = null): String = collection {
        fun vue(p: Piste) = garde(p, filtre) && (seules == null || p.id in seules)
        val pale = filtre.isNotEmpty() || seules != null
        // Le gris d'abord : une piste gardée passe par-dessus.
        for (p in l.sortedBy { if (!it.descend()) 0 else if (!vue(it)) 1 else 2 }) {
            if (choisie != null && p.descend()) continue
            val gardee = vue(p)
            val t = TracesSport.piste(p)
            for (tr in p.traces.filter { it.size >= 2 }) trait(p.id) {
                tr to when {
                    !p.descend() -> props("rgba(236,231,222,${if (choisie != null) 0.3 else if (pale) 0.32 else 0.5})", "remontee", 1.6)
                    !gardee -> props(GRIS, "gris", 2.5)
                    else -> props(t.couleur, t.motif.cle, if (pale) LARGEUR_TRIEE else LARGEUR, t.lisere, t.lisereDp)
                }
            }
            val nom = p.nom.trim()
            if (gardee && nom.isNotEmpty()) p.traces.maxByOrNull { it.size }?.let { tr -> tr.getOrNull(tr.size / 2) }?.let { m ->
                point(m) { put("id", p.id); put("nom", nom); put("nomme", 1); put("toujours", if (filtre.isEmpty()) 0 else 1) }
            }
        }
    }

    private fun props(couleur: String, motif: String, largeur: Double, lisere: String = "rgba(0,0,0,0)", lisereDp: Double = 0.0): JsonObjectBuilder.() -> Unit = {
        put("couleur", couleur); put("motif", motif); put("largeur", largeur); put("lisere", lisere); put("lisereDp", lisereDp)
    }
    private fun collection(contenu: kotlinx.serialization.json.JsonArrayBuilder.() -> Unit): String =
        buildJsonObject { put("type", "FeatureCollection"); putJsonArray("features", contenu) }.toString()
    private fun kotlinx.serialization.json.JsonArrayBuilder.trait(id: String, f: () -> Pair<List<PointGeo>, JsonObjectBuilder.() -> Unit>) {
        val (tr, p) = f()
        addJsonObject {
            put("type", "Feature")
            putJsonObject("geometry") { put("type", "LineString"); putJsonArray("coordinates") { tr.forEach { q -> addJsonArray { add(q.lon); add(q.lat) } } } }
            putJsonObject("properties") { put("id", id); p() }
        }
    }
    private fun kotlinx.serialization.json.JsonArrayBuilder.point(q: PointGeo, p: JsonObjectBuilder.() -> Unit) = addJsonObject {
        put("type", "Feature")
        putJsonObject("geometry") { put("type", "Point"); putJsonArray("coordinates") { add(q.lon); add(q.lat) } }
        putJsonObject("properties", p)
    }

    /* ----- les épingles ----- */

    /** Les épingles : l'image porte le nom et le mot dessous ([imageDe]) ; quand deux se gênent, la plus grande station reste. */
    fun epingles(l: List<StationSki>): String = collection {
        for (s in l) point(s.point) { put("id", s.id); put("image", "$PREFIXE_IMAGE${s.nom}\n${sousTitre(s)}"); put("rang", -(s.alpin + s.fond)) }
    }

    /** Le nom et le mot d'une image de station ; null pour un autre nom d'image. */
    fun imageDe(nom: String): Pair<String, String>? =
        if (nom.startsWith(PREFIXE_IMAGE) && '\n' in nom) nom.removePrefix(PREFIXE_IMAGE).split('\n', limit = 2).let { it[0] to it[1] } else null

    /** Le dénivelé et la pente d'une piste de [longueurM] ; on la descend, quel que soit le sens où elle est tracée. */
    fun mesure(altitudes: List<Double>, longueurM: Double): MesurePiste? {
        if (altitudes.size < 2 || longueurM <= 0) return null
        val d = abs(altitudes.first() - altitudes.last())
        return MesurePiste(d.roundToInt(), (d / longueurM * 100).roundToInt())
    }
}

/** Une ligne de la légende (croquis 188) : le tracé tel que la carte le dessine, son nom, et à droite un mot, une pastille ou la marque peinte. */
data class LigneLegende(val nom: String, val trace: TraceChoisi, val texte: String = "", val pastille: String? = null, val marque: MarqueBalise? = null,
                        val fait: Boolean = false, val remontee: Boolean = false)

/** La légende du sport affiché, jamais une longue liste de tout. */
object LegendeSport {
    fun lignes(f: FamilleSport?): List<LigneLegende> {
        fun course(x: FamilleSport, balise: String? = null, vtt: Boolean = false) = TracesSport.course(x, emptyList(), vtt, balise)
        fun piste(n: Piste.Niveau, s: Piste.Sorte = Piste.Sorte.ALPIN) = TracesSport.piste(Piste("", "", s, n, "", emptyList()))
        val seance = LigneLegende("Ma séance", TracesSport.seance(emptyList()), "or")
        fun fait(x: FamilleSport) = LigneLegende("Déjà fait", TraceChoisi(emptyList(), x.couleur), "liseré or", fait = true)
        return when (f) {
            FamilleSport.SKI -> listOf(Piste.Niveau.VERT to "très facile", Piste.Niveau.BLEU to "facile", Piste.Niveau.ROUGE to "difficile", Piste.Niveau.NOIR to "très difficile")
                .map { (n, mot) -> LigneLegende("Piste ${n.mot}", piste(n), mot, pastille = Pistes.couleur(Piste.Sorte.ALPIN, n)) } + listOf(
                LigneLegende("Ski de fond", piste(Piste.Niveau.BLEU, Piste.Sorte.FOND), "points, couleur de la piste"),
                LigneLegende("Ski de rando", piste(Piste.Niveau.AUCUN, Piste.Sorte.RANDO), "tirets violets"),
                LigneLegende("Remontée", piste(Piste.Niveau.AUCUN, Piste.Sorte.REMONTEE), "pointillés gris", remontee = true),
            )
            FamilleSport.RANDO -> listOf("GR" to "gr", "GR de Pays" to "grp", "PR" to "pr", "Autre balisage" to "bleu")
                .map { (nom, b) -> LigneLegende(nom, course(f, b), marque = TracesSport.marque(f, b)) } +
                listOf(LigneLegende("Balisage inconnu", course(f), "couleur du sport"), fait(f), seance)
            FamilleSport.VELO -> listOf(LigneLegende("Véloroute", course(f, "route"), "itinéraire balisé"), LigneLegende("VTT", course(f, "vtt"), "tirets"), fait(f), seance)
            FamilleSport.COURSE, FamilleSport.KAYAK -> listOf(LigneLegende(f.nom, course(f), "couleur du sport"), fait(f), seance)
            null -> FamilleSport.entries.map { LigneLegende(it.nom, TraceChoisi(emptyList(), it.couleur)) } + listOf(fait(FamilleSport.COURSE), seance)
        }
    }

    fun sousTitre(f: FamilleSport?): String = when (f) {
        null -> "Toutes les disciplines · touchez-en une pour la sienne"
        FamilleSport.SKI -> "Ski · les couleurs des pistes en France"
        else -> "${f.nom} · touchez un autre sport pour la sienne"
    }
}
