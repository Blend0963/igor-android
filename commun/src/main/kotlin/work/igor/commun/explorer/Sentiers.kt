package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Les points d'un profil à demander (POST elevation), le long de la ligne, et leur distance au départ. */
data class Echantillons(val points: List<PointGeo>, val distancesM: List<Double>, val longueurM: Double)

/** Le profil prêt à dessiner : x et y entre 0 et 1 (y = 1 en haut), l'altitude la plus basse et la plus haute. */
data class Courbe(val x: List<Float>, val y: List<Float>, val bas: Double, val haut: Double)

/** « Partir avant 13 h 50 pour finir de jour (coucher 16 h 52). » ; [aTemps] faux : la nuit tombe avant la fin. */
data class JourRestant(val texte: String, val aTemps: Boolean)

/**
 * La randonnée (inventaire § 14) : le calque des sentiers balisés (trails?t=10/x/y), la fiche (trails/info), le
 * profil (elevation), la durée (4 km/h, plus 300 m de montée par heure), « Partir avant HH h MM » d'après le coucher
 * du soleil ([Soleil], calculé ici).
 */
object Sentiers {
    const val ZOOM = 10
    const val MAX_CARREAUX = 9
    const val ZOOM_MIN = 9.5
    const val REESSAI_MS = 31_000L
    /** L'altitude de l'IGN par igor-geo : 150 points au plus ; le site en demande 100 au plus, un tous les 40 m. */
    const val POINTS_MAX = 100

    fun reseau(net: String): String = when (net) {
        "iwn" -> "itinéraire international"
        "nwn" -> "GR · grande randonnée"
        "rwn" -> "GRP · grande randonnée de pays"
        "lwn" -> "PR · promenade et randonnée"
        else -> "sentier balisé"
    }

    /** Le nom du sentier s'écrit le long de lui à partir de ce zoom (le site : 12). */
    const val ZOOM_NOMS = 12.0
    /** Ce que la carte dit pendant qu'igor-geo télécharge les sentiers d'un carré (le site : le même mot, une fois par minute). */
    const val CHARGEMENT = "Sentiers balisés : chargement des environs…"
    const val ECART_MOT_MS = 60_000L
    const val HORS_FRANCE = "Sentiers balisés : seulement en France pour l'instant."
    const val TROP_HAUT = "Sentiers balisés : zoomez pour les voir."

    /** Les couleurs dites par leur nom dans OpenStreetMap (« colour=red »), comme le site les lit. */
    private val NOMMEES = mapOf(
        "red" to "#FF0000", "blue" to "#0000FF", "green" to "#008000", "yellow" to "#FFFF00", "orange" to "#FFA500", "purple" to "#800080",
        "black" to "#000000", "white" to "#FFFFFF", "brown" to "#A52A2A", "pink" to "#FFC0CB", "gray" to "#808080", "grey" to "#808080",
    )

    /**
     * La couleur que le sentier déclare (« #c0392b », « red »), sinon celle de son balisage ([osmc], « red:white:red_bar » :
     * le premier champ, cas fréquent des GR et PR français), sinon celle de son réseau : rouge pour les GR et les GRP,
     * jaune pour les PR, mauve pour les autres (le site).
     */
    fun couleur(net: String, colour: String, osmc: String = ""): String {
        nommee(colour)?.let { return it }
        osmc.substringBefore(':', "").takeIf { ':' in osmc }?.let { nommee(it) }?.let { return it }
        return when (net) { "iwn", "nwn", "rwn" -> "#E5323B"; "lwn" -> "#F2C14E"; else -> "#C06CD8" }
    }

    /** « #c0392b » ou un nom d'OpenStreetMap (« red ») en #RRGGBB ; null sinon. */
    private fun nommee(c: String): String? = Lecture.couleur(c.trim(), "").ifEmpty { null } ?: NOMMEES[c.trim().lowercase()]

    /** Le liseré sous le sentier : blanc pour les GR (rouge sur blanc), jaune pour les GRP, sombre pour les autres. */
    fun lisere(net: String): String = when (net) { "iwn", "nwn" -> "#FFFFFF"; "rwn" -> "#F2C14E"; else -> "rgba(7,8,10,0.45)" }

    /** La largeur du trait selon le zoom (le site : 1,6 au zoom 10, 4,5 au zoom 16). */
    fun largeur(zoom: Double): Float = (1.6 + (4.5 - 1.6) * ((zoom - 10) / 6).coerceIn(0.0, 1.0)).toFloat()

    /** Ce qui s'écrit le long du sentier, de près : son numéro (« GR 34 »), sinon son nom. */
    fun texte(s: Sentier, zoom: Double): String? = if (zoom < ZOOM_NOMS) null else s.ref.ifBlank { s.nom }.takeIf { it.isNotBlank() }

    /**
     * Ce que l'on dit des sentiers à l'utilisateur : rien si tout est là ; sinon pourquoi rien ne se montre encore.
     * [erreur] : le refus d'igor-geo, dit tel quel.
     */
    fun mot(zoom: Double, carres: Int, enAttente: Boolean, horsFrance: Boolean, erreur: String?): String? = when {
        zoom < ZOOM_MIN -> TROP_HAUT
        erreur != null -> "Sentiers balisés : $erreur"
        enAttente -> CHARGEMENT
        carres > 0 && horsFrance -> HORS_FRANCE
        else -> null
    }

    private val COULEURS = mapOf("red" to "rouge", "white" to "blanc", "yellow" to "jaune", "blue" to "bleu", "green" to "vert", "orange" to "orange",
        "purple" to "violet", "black" to "noir", "brown" to "marron")

    /** Le balisage d'OpenStreetMap (osmc:symbol « red:white:red_bar ») en mots. */
    fun balisage(sym: String): String {
        val p = sym.split(':')
        val fg = p.getOrElse(2) { "" }.split('_')
        val out = mutableListOf<String>()
        COULEURS[fg[0]]?.let { out += it + when (fg.getOrNull(1)) { null -> ""; "bar" -> " (barre)"; else -> " (${fg[1]})" } }
        COULEURS[p.getOrElse(1) { "" }.split('_')[0]]?.let { out += "sur $it" }
        val p3 = p.getOrElse(3) { "" }; val p4 = p.getOrElse(4) { "" }
        if (p3.isNotEmpty() || p4.isNotEmpty()) out += "« " + (if (p3.isNotEmpty() && p3 !in COULEURS) p3 else p4) + " »"
        val s = out.joinToString(" ").replace(Regex("«\\s*»"), "").trim()
        return if (s.isEmpty()) sym else s.replaceFirstChar { it.uppercase() }
    }

    fun heures(km: Double, monteeM: Double): Double = km / 4 + monteeM / 300

    fun duree(heures: Double): String {
        val min = (heures * 60).roundToLong()
        val h = min / 60; val m = min % 60
        return when { h == 0L -> "$m min"; m == 0L -> "$h h"; else -> "$h h ${m.toString().padStart(2, '0')}" }
    }

    private val HM = DateTimeFormatter.ofPattern("H 'h' mm")

    /** Le jour qui reste pour [heures] de marche, partie maintenant ; null si le soleil est déjà couché (ou pas de coucher). */
    fun jourRestant(heures: Double, ou: PointGeo, maintenant: Long, zone: ZoneId = ZoneId.systemDefault()): JourRestant? {
        val date = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val j = Soleil.jour(date, ou) as? JourSolaire.Normal ?: return null
        if (j.coucher <= maintenant) return null
        fun hm(t: Long) = HM.format(Instant.ofEpochMilli(t).atZone(zone))
        val dernier = j.coucher - (heures * 3_600_000).toLong()
        return if (dernier < maintenant) JourRestant("La nuit tombe à ${hm(j.coucher)} : pas le temps de le faire en entier avant.", false)
        else JourRestant("Partir avant ${hm(dernier)} pour finir de jour (coucher ${hm(j.coucher)}).", true)
    }

    fun distanceM(a: PointGeo, b: PointGeo) = work.igor.commun.Geo.distanceM(a.lat, a.lon, b.lat, b.lon)

    fun longueurM(ligne: List<PointGeo>) = ligne.zipWithNext { a, b -> distanceM(a, b) }.sum()

    /** Les points du profil : le long de la plus longue ligne, un tous les 40 m, entre 2 et 100. */
    fun echantillons(lignes: List<List<PointGeo>>): Echantillons {
        val l = lignes.filter { it.size >= 2 }.maxByOrNull(::longueurM) ?: return Echantillons(emptyList(), emptyList(), 0.0)
        val cum = DoubleArray(l.size)
        for (i in 1 until l.size) cum[i] = cum[i - 1] + distanceM(l[i - 1], l[i])
        val total = cum.last()
        val n = (total / 40).roundToInt().coerceIn(2, POINTS_MAX)
        val pts = ArrayList<PointGeo>(n); val at = ArrayList<Double>(n)
        var j = 0
        for (k in 0 until n) {
            val veut = total * k / (n - 1)
            while (j < l.size - 2 && cum[j + 1] < veut) j++
            val f = if (cum[j + 1] > cum[j]) ((veut - cum[j]) / (cum[j + 1] - cum[j])).coerceIn(0.0, 1.0) else 0.0
            pts += PointGeo(l[j].lat + (l[j + 1].lat - l[j].lat) * f, l[j].lon + (l[j + 1].lon - l[j].lon) * f)
            at += veut
        }
        return Echantillons(pts, at, total)
    }

    /** Le corps de POST elevation : {points: [[lon, lat], …]}. */
    fun demandeAltitudes(e: Echantillons): JsonObject = buildJsonObject {
        put("points", buildJsonArray { e.points.forEach { p -> add(buildJsonArray { add(JsonPrimitive(p.lon)); add(JsonPrimitive(p.lat)) }) } })
    }

    fun courbe(altitudes: List<Double>): Courbe {
        if (altitudes.isEmpty()) return Courbe(emptyList(), emptyList(), 0.0, 0.0)
        val bas = altitudes.min(); val haut = altitudes.max()
        val etendue = maxOf(30.0, haut - bas)
        val n = altitudes.size
        return Courbe(List(n) { if (n == 1) 0f else it.toFloat() / (n - 1) }, altitudes.map { ((it - bas) / etendue).toFloat() }, bas, haut)
    }

    /** La tolérance d'un toucher (12 dp), en mètres. */
    fun tolerance(zoom: Double, lat: Double): Double = 12 * Carreaux.metresParDp(zoom, lat)

    /** Le sentier le plus proche d'un toucher, s'il passe à moins de [toleranceM]. */
    fun touche(p: PointGeo, sentiers: List<Sentier>, toleranceM: Double): Sentier? {
        var meilleur: Sentier? = null
        var d = toleranceM
        for (s in sentiers) for (l in s.traces) for (i in 0 until l.size - 1) {
            val x = distanceAuSegment(p, l[i], l[i + 1])
            if (x <= d) { d = x; meilleur = s }
        }
        return meilleur
    }

    /** Distance d'un point à un segment, sur un plan local (assez juste à quelques centaines de mètres). */
    fun distanceAuSegment(p: PointGeo, a: PointGeo, b: PointGeo): Double {
        val k = 111_320.0
        val c = cos(Math.toRadians(p.lat))
        val ax = (a.lon - p.lon) * k * c; val ay = (a.lat - p.lat) * k
        val bx = (b.lon - p.lon) * k * c; val by = (b.lat - p.lat) * k
        val dx = bx - ax; val dy = by - ay
        val l2 = dx * dx + dy * dy
        val t = if (l2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / l2).coerceIn(0.0, 1.0)
        val x = ax + t * dx; val y = ay + t * dy
        return Math.sqrt(x * x + y * y)
    }

    private fun nombre(s: String?): Double? = s?.replace(',', '.')?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }

    private fun km(x: Double) = if (x == Math.floor(x)) x.toLong().toString() else x.toString().replace('.', ',')

    /** La longueur déclarée (« distance ») en km, ou null. */
    fun km(i: SentierInfo): Double? = nombre(i.infos["distance"])

    /** Les lignes de la fiche : Longueur, Itinéraire, Dénivelé, Balisage, Entretien, Site. */
    fun rangees(i: SentierInfo): List<Pair<String, String>> {
        val f = i.infos
        val r = mutableListOf<Pair<String, String>>()
        r += "Longueur" to (km(i)?.let { "${km(it)} km" } ?: i.kmVus?.let { "au moins ${km(Math.round(it * 10) / 10.0)} km" } ?: "?")
        val de = f["from"].orEmpty(); val a = f["to"].orEmpty()
        if (de.isNotBlank() || a.isNotBlank()) r += "Itinéraire" to listOf(de, a).filter { it.isNotBlank() }.joinToString(" → ") + if (f["roundtrip"] == "yes") " (boucle)" else ""
        val up = f["ascent"]?.takeIf { it.isNotBlank() }; val down = f["descent"]?.takeIf { it.isNotBlank() }
        if (up != null || down != null) r += "Dénivelé" to listOfNotNull(up?.let { "+$it m" }, down?.let { "−$it m" }).joinToString(" / ")
        f["osmc:symbol"]?.takeIf { it.isNotBlank() }?.let { r += "Balisage" to balisage(it) }
        f["operator"]?.takeIf { it.isNotBlank() }?.let { r += "Entretien" to it }
        f["website"]?.takeIf { it.isNotBlank() }?.let { r += "Site" to it.replace(Regex("^https?://(www\\.)?"), "").trimEnd('/') }
        return r
    }

    /** La montée déclarée (« ascent »), en mètres, ou 0. */
    fun montee(i: SentierInfo?): Double = nombre(i?.infos?.get("ascent")) ?: 0.0

    /**
     * Ce qu'on demande à Igor pour préparer une randonnée (le site : hikeIgor), avec les lieux connus le long du tracé :
     * personne n'a rien tapé (un bouton), tout va dans le contexte, que le site traite comme des données.
     */
    fun preparation(nom: String, km: Double, montee: Double, heureLocale: String, coucher: String?, lieux: List<Lieu>): DemandePhrase {
        val h = heures(km, montee)
        val tete = DemandePhrase.VOUVOIEMENT + "Prépare-moi cette randonnée : « ${nom.take(60)} », ${"%.1f".format(java.util.Locale.FRANCE, km)} km, D+ ${montee.roundToInt()} m, environ ${duree(h)} de marche. " +
            "Il est $heureLocale" + (coucher?.let { ", coucher du soleil $it" } ?: "") + ".\n" +
            "Réponds en quatre phrases courtes : la difficulté, l'heure limite de départ pour rentrer avant la nuit, l'eau et les toilettes, ce qu'il ne faut pas manquer.\n" +
            "Le long du tracé (données de la carte) :\n"
        val lignes = lieux.take(40).map { l ->
            listOfNotNull(l.nom.ifBlank { null }?.take(80), l.sousClasse.ifBlank { l.classe }.take(40), l.distanceM?.let { "à $it m du tracé" }).joinToString(" | ")
        }
        val autour = StringBuilder()
        for (l in lignes) {
            if (tete.length + autour.length + l.length + 1 > DemandePhrase.CONTEXTE_MAX) break
            if (autour.isNotEmpty()) autour.append('\n')
            autour.append(l)
        }
        return DemandePhrase(null, (tete + autour.ifEmpty { "(rien de connu)" }).take(DemandePhrase.CONTEXTE_MAX), FormatPhrase.TEXTE)
    }

    /** Une douzaine de points du tracé (places/near?p=…;…), « lat,lon;lat,lon ». */
    fun pointsAutour(lignes: List<List<PointGeo>>, n: Int = 12): String {
        val tous = lignes.flatten()
        if (tous.isEmpty()) return ""
        val pas = maxOf(1, tous.size / n)
        return tous.filterIndexed { i, _ -> i % pas == 0 }.take(n).joinToString(";") { "%.5f,%.5f".format(java.util.Locale.ROOT, it.lat, it.lon) }
    }

    /** Ce qu'Igor cherche autour d'une randonnée : l'eau, les toilettes, les vues… (le site : hikeIgor). */
    const val LIEUX_RANDO = "drinking_water,toilets,viewpoint,picnic_site,parking,restaurant,cafe,bakery,campsite,attraction,castle,monument,ruins"
}

/**
 * Un tracé gardé (GPX importé ou sentier gardé) (le site : igor-gpx) : son [nom] (modifiable), sa [couleur] (une des
 * huit de [TracesGardees.COULEURS]), [visible] affiché ou masqué sur la carte.
 */
data class TraceGpx(
    val nom: String,
    val lignes: List<List<PointGeo>>,
    /** Les points nommés (wpt) : position et nom. */
    val reperes: List<Pair<PointGeo, String>>,
    val km: Double,
    val montee: Double,
    val couleur: String = Gpx.COULEUR,
    val visible: Boolean = true,
)

/**
 * La lecture d'un fichier GPX (le site : gpsGpxParse) : traces (trk/trkseg/trkpt) et routes (rte/rtept), un point tous
 * les 5 m au plus, les repères (wpt), la longueur et la montée. Un seul balayage du texte, balise après balise, sans
 * analyseur XML ni motif « tout caractère » : le temps reste proportionnel à la taille, même pour un fichier piégé
 * (balises jamais fermées) ; aucune entité n'est jamais résolue (ni fichier ni réseau) ; un fichier trop gros est
 * refusé, et les points, repères, lignes et balises lues sont plafonnés.
 */
object Gpx {
    const val TAILLE_MAX = 6_000_000
    const val POINTS_MAX = 50_000
    const val REPERES_MAX = 200
    const val LIGNES_MAX = 500
    const val BALISES_MAX = 1_000_000
    /** Le texte d'un nom ou d'une altitude : au-delà, ignoré. */
    private const val TEXTE_MAX = 2_000
    /** Les attributs d'un point : au-delà, le point est laissé. */
    private const val ATTRIBUTS_MAX = 2_000
    const val COULEUR = "#FF8A1F"

    private val LAT = Regex("\\blat\\s*=\\s*[\"']([^\"']{0,40})[\"']")
    private val LON = Regex("\\blon\\s*=\\s*[\"']([^\"']{0,40})[\"']")

    private fun clair(s: String): String = s
        .replace(Regex("&#(\\d{1,6});")) { m -> m.groupValues[1].toIntOrNull()?.takeIf { it in 32..0x10FFFF }?.let { String(Character.toChars(it)) } ?: "" }
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&")
        .replace(Regex("\\s+"), " ").trim()

    private fun point(attr: String): PointGeo? {
        if (attr.length > ATTRIBUTS_MAX) return null
        val la = LAT.find(attr)?.groupValues?.get(1)?.trim()?.toDoubleOrNull() ?: return null
        val lo = LON.find(attr)?.groupValues?.get(1)?.trim()?.toDoubleOrNull() ?: return null
        if (!la.isFinite() || !lo.isFinite() || la !in -90.0..90.0 || lo !in -180.0..180.0) return null
        return PointGeo(Math.round(la * 1e6) / 1e6, Math.round(lo * 1e6) / 1e6)
    }

    /** La fin d'une balise ouvrante ou fermante (le « > » hors guillemets), ou -1 si elle ne se ferme pas. */
    private fun finBalise(t: String, debut: Int): Int {
        var i = debut + 1
        while (i < t.length) {
            when (t[i]) {
                '>' -> return i
                '"', '\'' -> { val f = t.indexOf(t[i], i + 1); if (f < 0) return -1; i = f + 1 }
                else -> i++
            }
        }
        return -1
    }

    fun lis(texte: String, fichier: String?): TraceGpx? {
        if (texte.length > TAILLE_MAX) return null
        val lignes = mutableListOf<List<PointGeo>>()
        val reperes = mutableListOf<Pair<PointGeo, String>>()
        var m = 0.0
        var montee = 0.0
        var points = 0
        var nomTrace: String? = null
        // L'état du balayage : la ligne ouverte (trkseg, rte), le point ouvert (trkpt, rtept, wpt), le texte lu (ele, name).
        var ligne: MutableList<PointGeo>? = null
        var dernierE: Double? = null
        var dansPoint = false
        var sorte = ""
        var ici: PointGeo? = null
        var ele: Double? = null
        var nomPoint: String? = null
        var capture: String? = null
        val tampon = StringBuilder()

        fun garde(debut: Int, fin: Int) {
            if (capture == null || fin <= debut) return
            val place = TEXTE_MAX - tampon.length
            if (place > 0) tampon.append(texte, debut, minOf(fin, debut + place))
        }

        fun finPoint() {
            val q = ici
            val e = ele
            val s = sorte
            dansPoint = false; ici = null; ele = null
            val n = nomPoint; nomPoint = null
            if (capture == "ele" || capture == "nom-point") capture = null
            if (q == null) return
            if (s == "wpt") { if (reperes.size < REPERES_MAX) reperes += q to (n.orEmpty().take(40)); return }
            val l = ligne ?: return
            if (points >= POINTS_MAX) return
            if (e != null) { dernierE?.let { if (e > it) montee += e - it }; dernierE = e }
            val avant = l.lastOrNull()
            if (avant != null) { val d = Sentiers.distanceM(avant, q); if (d < 5) return; m += d }
            l += q
            points++
        }

        fun finLigne() {
            if (dansPoint) finPoint()
            val l = ligne
            if (l != null && l.size > 1 && lignes.size < LIGNES_MAX) lignes += l
            ligne = null; dernierE = null
        }

        var i = 0
        var balises = 0
        while (i < texte.length) {
            val lt = texte.indexOf('<', i)
            if (lt < 0) break
            garde(i, lt)
            if (++balises > BALISES_MAX) break
            if (texte.startsWith("<!--", lt)) {
                val f = texte.indexOf("-->", lt + 4); if (f < 0) break; i = f + 3; continue
            }
            if (texte.startsWith("<![CDATA[", lt)) {
                val f = texte.indexOf("]]>", lt + 9); if (f < 0) break
                garde(lt + 9, f); i = f + 3; continue
            }
            if (texte.startsWith("<!", lt)) {
                // Une déclaration (DOCTYPE) : sautée, son sous-ensemble [ … ] compris ; rien n'y est lu ni résolu.
                val gt = texte.indexOf('>', lt); if (gt < 0) break
                val crochet = texte.indexOf('[', lt)
                i = if (crochet in lt until gt) {
                    val f = texte.indexOf(']', crochet); if (f < 0) break
                    val g = texte.indexOf('>', f); if (g < 0) break
                    g + 1
                } else gt + 1
                continue
            }
            if (texte.startsWith("<?", lt)) {
                val f = texte.indexOf("?>", lt + 2); if (f < 0) break; i = f + 2; continue
            }
            val gt = finBalise(texte, lt)
            if (gt < 0) break
            i = gt + 1
            val fermante = lt + 1 < gt && texte[lt + 1] == '/'
            val auto = !fermante && texte[gt - 1] == '/'
            val a = lt + if (fermante) 2 else 1
            var b = a
            while (b < gt && b - a <= 64 && !texte[b].isWhitespace() && texte[b] != '/' && texte[b] != '>') b++
            val nom = texte.substring(a, b).substringAfterLast(':').lowercase()
            if (fermante) when (nom) {
                "ele" -> if (capture == "ele") {
                    ele = tampon.toString().trim().toDoubleOrNull()?.takeIf { it.isFinite() }; capture = null
                }
                "name" -> when (capture) {
                    "nom-point" -> { nomPoint = clair(tampon.toString()); capture = null }
                    "nom" -> { if (nomTrace == null) nomTrace = clair(tampon.toString()).takeIf { it.isNotBlank() }; capture = null }
                }
                "trkpt", "rtept", "wpt" -> if (dansPoint) finPoint()
                "trkseg", "rte" -> finLigne()
            } else when (nom) {
                "trkseg", "rte" -> { finLigne(); if (!auto) ligne = mutableListOf() }
                "trkpt", "rtept", "wpt" -> {
                    if (dansPoint) finPoint()
                    dansPoint = true; sorte = nom; ici = point(texte.substring(b, if (auto) gt - 1 else gt)); ele = null; nomPoint = null
                    if (auto) finPoint()
                }
                "ele" -> if (dansPoint && !auto) { capture = "ele"; tampon.setLength(0) }
                "name" -> if (!auto) { capture = if (dansPoint) "nom-point" else "nom"; tampon.setLength(0) }
            }
        }
        finLigne()
        if (lignes.isEmpty()) return null
        // Le nom du fichier (métadonnées ou trace), pas celui d'un repère ni d'un point.
        val nom = nomTrace ?: (fichier ?: "Tracé").replace(Regex("\\.gpx$", RegexOption.IGNORE_CASE), "")
        return TraceGpx(nom.take(60), lignes, reperes, Math.round(m / 10) / 100.0, montee)
    }
}

/**
 * Les tracés gardés sur l'appareil (le site : localStorage igor-gpx) : huit au plus, un nom une fois. Le fichier
 * d'avant (sans couleur ni « visible ») se relit : couleur par défaut (l'orange), affiché.
 */
object TracesGardees {
    const val MAX = 8
    const val NOM_MAX = 60

    /** Les huit couleurs d'un tracé, dans la palette d'Igor ; la première est celle des tracés d'avant. */
    val COULEURS = listOf(
        Gpx.COULEUR, PaletteExplorer.CYAN, PaletteExplorer.VERT, PaletteExplorer.VIOLET,
        PaletteExplorer.ROUGE, PaletteExplorer.BLEU, PaletteExplorer.AMBRE, PaletteExplorer.TEXTE,
    )

    /** La première couleur qu'aucun tracé de [liste] n'a (la première si toutes sont prises). */
    fun couleurLibre(liste: List<TraceGpx>): String = COULEURS.firstOrNull { c -> liste.none { it.couleur == c } } ?: COULEURS.first()

    /**
     * Garde [t] : un nouveau prend la première couleur libre, affiché ; un tracé du même nom est remplacé (sa couleur
     * gardée, réaffiché).
     */
    fun ajoute(liste: List<TraceGpx>, t: TraceGpx): List<TraceGpx> {
        val autres = liste.filter { it.nom != t.nom }
        val couleur = liste.firstOrNull { it.nom == t.nom }?.couleur ?: couleurLibre(autres.takeLast(MAX - 1))
        return (autres + t.copy(couleur = couleur, visible = true)).takeLast(MAX)
    }

    /**
     * Renomme [t] : le nom nettoyé (espaces, 60 caractères) ; vide, rien ne change ; pris par un autre tracé, suivi
     * d'un numéro (« Boucle 2 »). Rend la liste et le tracé renommé.
     */
    fun renomme(liste: List<TraceGpx>, t: TraceGpx, nom: String): Pair<List<TraceGpx>, TraceGpx> {
        val propre = nom.replace(Regex("\\s+"), " ").trim().take(NOM_MAX)
        if (propre.isEmpty() || propre == t.nom || t !in liste) return liste to t
        val pris = liste.filter { it != t }.map { it.nom }.toSet()
        var n = propre; var k = 2
        while (n in pris) { val suffixe = " $k"; n = propre.take(NOM_MAX - suffixe.length) + suffixe; k++ }
        val nouveau = t.copy(nom = n)
        return liste.map { if (it == t) nouveau else it } to nouveau
    }

    /** Change un tracé de [liste] (sa couleur, affiché ou non) ; rend la liste et le tracé changé. */
    fun change(liste: List<TraceGpx>, t: TraceGpx, couleur: String = t.couleur, visible: Boolean = t.visible): Pair<List<TraceGpx>, TraceGpx> {
        if (t !in liste) return liste to t
        val nouveau = t.copy(couleur = couleur.takeIf { it in COULEURS } ?: t.couleur, visible = visible)
        return liste.map { if (it == t) nouveau else it } to nouveau
    }

    fun enTexte(l: List<TraceGpx>): String = buildJsonArray {
        for (t in l) add(buildJsonObject {
            put("nom", t.nom); put("km", t.km); put("montee", t.montee); put("couleur", t.couleur); put("visible", t.visible)
            put("lignes", buildJsonArray { t.lignes.forEach { ln -> add(buildJsonArray { ln.forEach { p -> add(buildJsonArray { add(JsonPrimitive(p.lon)); add(JsonPrimitive(p.lat)) }) } }) } })
            put("reperes", buildJsonArray { t.reperes.forEach { (p, n) -> add(buildJsonArray { add(JsonPrimitive(p.lon)); add(JsonPrimitive(p.lat)); add(JsonPrimitive(n)) }) } })
        })
    }.toString()

    fun lis(texte: String?): List<TraceGpx> {
        if (texte.isNullOrBlank()) return emptyList()
        val a = runCatching { Json.parseToJsonElement(texte) as? JsonArray }.getOrNull() ?: return emptyList()
        fun pt(e: Any?): PointGeo? {
            val x = e as? JsonArray ?: return null
            val lon = (x.getOrNull(0) as? JsonPrimitive)?.doubleOrNull ?: return null
            val lat = (x.getOrNull(1) as? JsonPrimitive)?.doubleOrNull ?: return null
            return if (lat in -90.0..90.0 && lon in -180.0..180.0) PointGeo(lat, lon) else null
        }
        return a.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val nom = (o["nom"] as? JsonPrimitive)?.content ?: return@mapNotNull null
            // Les mêmes bornes qu'à l'import d'un GPX (relecture du 10 décembre) : le fichier n'en dépasse jamais.
            var points = 0
            val lignes = (o["lignes"] as? JsonArray).orEmpty().take(Gpx.LIGNES_MAX).map { ln ->
                (ln as? JsonArray).orEmpty().asSequence().take((Gpx.POINTS_MAX - points).coerceAtLeast(0)).mapNotNull(::pt).toList().also { points += it.size }
            }.filter { it.size >= 2 }
            if (lignes.isEmpty()) return@mapNotNull null
            val reperes = (o["reperes"] as? JsonArray).orEmpty().take(Gpx.REPERES_MAX).mapNotNull { r -> pt(r)?.let { it to ((r as JsonArray).getOrNull(2) as? JsonPrimitive)?.content.orEmpty().take(40) } }
            val couleur = (o["couleur"] as? JsonPrimitive)?.content?.takeIf { it in COULEURS } ?: Gpx.COULEUR
            val visible = (o["visible"] as? JsonPrimitive)?.booleanOrNull ?: true
            TraceGpx(nom.take(NOM_MAX), lignes, reperes, (o["km"] as? JsonPrimitive)?.doubleOrNull ?: 0.0, (o["montee"] as? JsonPrimitive)?.doubleOrNull ?: 0.0, couleur, visible)
        }.takeLast(MAX)
    }
}
