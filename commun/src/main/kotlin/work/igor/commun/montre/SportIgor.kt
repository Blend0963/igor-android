package work.igor.commun.montre

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.longOrNull
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.explorer.CoursesFaites
import work.igor.commun.explorer.LecturesCarteSport
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.SeanceCarte
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Igor Sport (croquis 148, conception « Igor Sport » du 19 décembre 2026 dans l'atelier), côté téléphone : les
 * lectures des routes du cœur (site/montre-sport.ts) et la course contre le fantôme. Formes :
 *
 * GET  montre/casier      → {objets: [{id, nom, marque, place, sport, depuis, retire, km, heures, seances, departKm, departSeances,
 *                            departHeures, usurePct, palier}], sets} (les sets, l'équipement d'une séance : CasierSets.kt)
 * GET  montre/collection  → {sommets: [{id, nom, alt, lat, lon, seance, debut}], total, saison, aTraiter, enCours}
 * GET  montre/territoire  → {rayonKm, celluleM, pas: [dLat, dLon], sentiers, parcourues, pct, cellules: [[i, j]], enCours}
 * POST montre/fantome {points: [[lat, lon]] 2..2000} → {fantome: null | {seance, debut, dureeS, points: [[lat, lon, s]]}}
 * GET  montre/bilan?annee → {annee, parSport: [{sport, seances, km, montee, dureeS}], total, records: {plusLongueKm, plusGrandeMontee},
 *                           materiel: [{id, km, usurePct}], defis: [{sport, kmAn, fait}]} (croquis 145 C)
 * Le matériel s'écrit par `POST montre/reglages {materiel: [...]}` (la liste entière, 20 au plus).
 *
 * Règle de la santé : ces données ne vont qu'à la personne (jamais à Home Assistant, au mur ni à la mémoire).
 */

/** Le palier d'un objet du casier (en km, en heures pour une montre : < 100, ≥ 100, ≥ 500, ≥ 1 000). */
enum class Palier(val cle: String, val nom: String) {
    COMMUN("commun", "Commun"), RARE("rare", "Rare"), EPIQUE("epique", "Épique"), LEGENDAIRE("legendaire", "Légendaire");
    companion object { fun de(c: String?) = entries.firstOrNull { it.cle == c } ?: COMMUN }
}

/** Où l'objet se porte (les cases du casier), dans l'ordre du casier, de la tête aux pieds. */
enum class PlaceCasier(val cle: String, val nom: String, val picto: String) {
    TETE("tete", "Tête", "head-outline"), HAUT("haut", "Haut", "tshirt-crew-outline"), BAS("bas", "Bas", "human-handsdown"),
    MAINS("mains", "Mains", "hand-back-left-outline"), PIEDS("pieds", "Pieds", "shoe-sneaker"), MONTRE("montre", "Montre", "watch"),
    SAC("sac", "Sac", "bag-personal-outline"), BATONS("batons", "Bâtons", "ski-cross-country"), VELO("velo", "Vélo", "bike"),
    SKI("ski", "Ski", "ski"), BATEAU("bateau", "Bateau", "kayaking"), AUTRE("autre", "Autre", "dots-horizontal");
    companion object { fun de(c: String?) = entries.firstOrNull { it.cle == c } ?: AUTRE }
}

data class ObjetCasier(
    val id: String, val nom: String, val marque: String?, val place: PlaceCasier, val sport: Categorie, val retire: Boolean,
    val km: Double, val heures: Double, val seances: Int, val usurePct: Double?, val palier: Palier,
    /** Ce qu'il avait déjà fait avant Igor (matériel déjà utilisé), compté dans km, heures et séances ; null : neuf. */
    val departKm: Double? = null, val departSeances: Int? = null, val departHeures: Double? = null,
) {
    /** Ce qui compte pour lui : les heures d'une montre, les km du reste. */
    fun compteur(): String = if (place == PlaceCasier.MONTRE) "${heures.roundToInt()} h" else "${km.roundToInt()} km"
}

/** Un matériel tel que les réglages de la montre le gardent (l'écriture se fait liste entière). */
data class Materiel(
    val id: String, val nom: String, val sport: Categorie, val depuis: Long, val kmMax: Double?, val retire: Boolean,
    val marque: String?, val place: PlaceCasier,
    /** Matériel déjà utilisé (casier, partie 2) : km, séances et heures d'avant Igor ; null : neuf. */
    val departKm: Double? = null, val departSeances: Int? = null, val departHeures: Double? = null,
) {
    companion object {
        const val MAX = 20
        /** La forme d'un identifiant de matériel (règle du site, `ID_MATERIEL`). */
        val ID = Regex("^[a-z0-9_-]{1,40}$")
        /** Un identifiant neuf (`[a-z0-9_-]`, comme le site), qui n'est pas déjà pris. */
        fun nouvelId(pris: Set<String>): String {
            var i = System.currentTimeMillis().toString(36)
            while (i in pris) i += "x"
            return "m-$i".take(40)
        }
    }
}

data class SommetAtteint(val id: String, val nom: String, val alt: Int, val point: PointGeo, val seance: String, val debut: Long)
/** [objectif] : les sommets visés dans l'année (réglage objectifSommets du cœur, 0.98.1) ; null sans lui. */
data class CollectionSommets(val sommets: List<SommetAtteint>, val total: Int, val saison: Int, val aTraiter: Int, val enCours: Boolean, val objectif: Int? = null,
    val pistes: List<PisteDescendue> = emptyList())

/** Une piste de ski descendue (cœur 0.98.1) : sa première descente et le nombre de séances qui l'ont descendue. */
data class PisteDescendue(val id: String, val nom: String, val sorte: String, val niveau: String, val couleur: String, val seance: String, val debut: Long, val fois: Int)

data class Territoire(
    val rayonKm: Int, val celluleM: Int, val pasLat: Double, val pasLon: Double, val sentiers: Int, val parcourues: Int,
    val pct: Double, val cellules: List<Pair<Int, Int>>, val enCours: Boolean,
) {
    /** Le centre d'une cellule (i, j) : la grille du site (floor(lat / pas)). */
    fun centre(c: Pair<Int, Int>) = PointGeo((c.first + 0.5) * pasLat, (c.second + 0.5) * pasLon)
}

data class PointFantome(val lat: Double, val lon: Double, val s: Double)
data class FantomeSport(val seance: String, val debut: Long, val dureeS: Int, val points: List<PointFantome>)

object LecturesSport {
    fun casier(s: String): List<ObjetCasier>? = objet(s)?.let { o ->
        liste(o["objets"]).mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            ObjetCasier(
                id = x.texte("id") ?: return@mapNotNull null, nom = x.texte("nom") ?: return@mapNotNull null,
                marque = x.texte("marque")?.takeIf { it.isNotBlank() }, place = PlaceCasier.de(x.texte("place")),
                sport = Categorie.de(x.texte("sport")) ?: Categorie.Autre, retire = x.bool("retire") ?: false,
                km = x.reel("km") ?: 0.0, heures = x.reel("heures") ?: 0.0, seances = x.reel("seances")?.toInt() ?: 0,
                usurePct = x.reel("usurePct"), palier = Palier.de(x.texte("palier")),
                departKm = x.reel("departKm")?.takeIf { it >= 0 }, departSeances = x.reel("departSeances")?.toInt()?.takeIf { it >= 0 },
                departHeures = x.reel("departHeures")?.takeIf { it >= 0 },
            )
        }
    }

    fun materiel(reglages: String): List<Materiel> = objet(reglages)?.let { o ->
        liste(o["materiel"]).mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            Materiel(
                id = x.texte("id") ?: return@mapNotNull null, nom = x.texte("nom") ?: return@mapNotNull null,
                sport = Categorie.de(x.texte("sport")) ?: Categorie.Autre, depuis = x.reel("depuis")?.toLong() ?: 0,
                kmMax = x.reel("kmMax"), retire = x.bool("retire") ?: false,
                marque = x.texte("marque")?.takeIf { it.isNotBlank() }, place = PlaceCasier.de(x.texte("place")),
                departKm = x.reel("departKm")?.takeIf { it in 0.0..1_000_000.0 },
                departSeances = x.reel("departSeances")?.toInt()?.takeIf { it in 0..100_000 },
                departHeures = x.reel("departHeures")?.takeIf { it in 0.0..100_000.0 },
            )
        }
    } ?: emptyList()

    fun collection(s: String): CollectionSommets? = objet(s)?.let { o ->
        val l = liste(o["sommets"]).mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            SommetAtteint(
                x.texte("id") ?: return@mapNotNull null, x.texte("nom") ?: return@mapNotNull null,
                x.reel("alt")?.roundToInt() ?: return@mapNotNull null,
                PointGeo(x.reel("lat") ?: return@mapNotNull null, x.reel("lon") ?: return@mapNotNull null),
                x.texte("seance") ?: "", x.reel("debut")?.toLong() ?: 0,
            )
        }
        val pistes = liste(o["pistes"]).take(500).mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            PisteDescendue(
                x.texte("id")?.takeIf { it.length <= 24 } ?: return@mapNotNull null, x.texte("nom")?.take(60) ?: "",
                x.texte("sorte")?.take(20) ?: "", x.texte("niveau")?.take(20) ?: "",
                x.texte("couleur")?.takeIf { Regex("^#[0-9A-Fa-f]{6}$").matches(it) } ?: "#888888",
                x.texte("seance") ?: "", x.reel("debut")?.toLong() ?: 0, x.reel("fois")?.toInt()?.coerceAtLeast(1) ?: 1,
            )
        }
        CollectionSommets(l, o.reel("total")?.toInt() ?: l.size, o.reel("saison")?.toInt() ?: 0, o.reel("aTraiter")?.toInt() ?: 0, o.bool("enCours") ?: false,
            o.reel("objectif")?.toInt()?.takeIf { it in 1..1000 }, pistes)
    }

    fun territoire(s: String): Territoire? = objet(s)?.let { o ->
        val pas = liste(o["pas"]).mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.doubleOrNull }
        if (pas.size != 2 || pas.any { it <= 0 }) return null
        val cellules = liste(o["cellules"]).mapNotNull { e ->
            val a = (e as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.longOrNull?.toInt() } ?: return@mapNotNull null
            if (a.size == 2 && a[0] != null && a[1] != null) a[0]!! to a[1]!! else null
        }
        Territoire(o.reel("rayonKm")?.toInt() ?: 20, o.reel("celluleM")?.toInt() ?: 150, pas[0], pas[1],
            o.reel("sentiers")?.toInt() ?: 0, o.reel("parcourues")?.toInt() ?: 0, o.reel("pct") ?: 0.0, cellules, o.bool("enCours") ?: false)
    }

    fun fantome(s: String): FantomeSport? {
        val f = objet(s)?.get("fantome") as? JsonObject ?: return null
        val pts = liste(f["points"]).mapNotNull { e ->
            val a = (e as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.doubleOrNull } ?: return@mapNotNull null
            if (a.size == 3 && a.all { it != null && it.isFinite() }) PointFantome(a[0]!!, a[1]!!, a[2]!!) else null
        }
        if (pts.size < 2) return null
        return FantomeSport(f.texte("seance") ?: "", f.reel("debut")?.toLong() ?: 0, f.reel("dureeS")?.toInt() ?: pts.last().s.toInt(), pts)
    }

    /** Le gain d'une séance dans la réponse de `territoire?seance=` ; absent : null. */
    fun gain(s: String): GainTerritoire? {
        val g = objet(s)?.get("seance") as? JsonObject ?: return null
        val n = g.reel("nouvelles")?.toInt()?.takeIf { it >= 0 } ?: return null
        return GainTerritoire(n, g.reel("gagnePct")?.takeIf { it >= 0 } ?: 0.0)
    }

    /** Le mot d'Igor (`/montre/mot`) ; un texte vide ou absent : null (Igor n'a rien à dire). */
    fun mot(s: String): MotIgor? {
        val o = objet(s) ?: return null
        val t = o.texte("texte")?.trim()?.take(600)?.takeIf { it.isNotEmpty() } ?: return null
        val sources = liste(o["sources"]).mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.take(40) }.take(6)
        return MotIgor(t, sources, o.texte("date")?.take(10))
    }

    /** Le bilan de l'année (`/montre/bilan`) ; null si la réponse n'en est pas un. Un sport inconnu compte dans « Autre ». */
    fun bilan(s: String): BilanMontre? {
        val o = objet(s) ?: return null
        val annee = o.reel("annee")?.toInt()?.takeIf { it in 2000..2100 } ?: return null
        fun ligne(x: JsonObject, sport: Categorie) = LigneBilan(sport, x.reel("seances")?.toInt()?.coerceAtLeast(0) ?: 0,
            x.reel("km")?.coerceAtLeast(0.0) ?: 0.0, x.reel("montee")?.roundToInt()?.coerceAtLeast(0) ?: 0, x.reel("dureeS")?.toLong()?.coerceAtLeast(0) ?: 0)
        val par = liste(o["parSport"]).mapNotNull { e -> (e as? JsonObject)?.let { ligne(it, Categorie.de(it.texte("sport")) ?: Categorie.Autre) } }.take(20)
        val total = (o["total"] as? JsonObject)?.let { ligne(it, Categorie.Autre) } ?: return null
        val rec = o["records"] as? JsonObject
        val materiel = liste(o["materiel"]).mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            val id = x.texte("id")?.takeIf { Materiel.ID.matches(it) } ?: return@mapNotNull null
            MaterielBilan(id, x.reel("km")?.coerceAtLeast(0.0) ?: 0.0, x.reel("usurePct")?.takeIf { it >= 0 })
        }.take(Materiel.MAX)
        val defis = liste(o["defis"]).mapNotNull { e ->
            val x = e as? JsonObject ?: return@mapNotNull null
            val cle = x.texte("sport") ?: return@mapNotNull null
            val nom = if (cle == "tout") "Tout" else Categorie.de(cle)?.nom ?: return@mapNotNull null
            val kmAn = x.reel("kmAn")?.takeIf { it > 0 } ?: return@mapNotNull null
            DefiBilan(nom, kmAn, x.reel("fait")?.coerceAtLeast(0.0) ?: 0.0)
        }.take(6)
        return BilanMontre(annee, par, total, rec?.reel("plusLongueKm")?.coerceAtLeast(0.0) ?: 0.0,
            rec?.reel("plusGrandeMontee")?.roundToInt()?.coerceAtLeast(0) ?: 0, materiel, defis)
    }

    private fun objet(s: String): JsonObject? = runCatching { Json.parseToJsonElement(s) as? JsonObject }.getOrNull()
    private fun liste(e: JsonElement?): List<JsonElement> = (e as? JsonArray) ?: emptyList()
    private fun JsonObject.texte(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.reel(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
}

/** Le client des routes d'Igor Sport (porte signée de l'appareil). */
class ClientSport(private val porte: Porte) {
    private val base = ClientMontre.BASE

    suspend fun casier(): List<ObjetCasier> = lis("$base/casier", LecturesSport::casier)
    suspend fun collection(): CollectionSommets = lis("$base/collection", LecturesSport::collection)
    /** null : la maison n'a pas de position (404 « position inconnue »). */
    suspend fun territoire(): Territoire? {
        val r = porte.appel("GET", "$base/territoire", null)
        if (r.status == 404) return null
        if (r.status != 200) throw ClientMontre.refus(r)
        return LecturesSport.territoire(r.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }
    /** Les cellules du territoire que cette séance a parcourues la première ; null : inconnue, ou sans maison. */
    suspend fun gainSeance(id: String): GainTerritoire? {
        if (!ClientMontre.ID.matches(id)) return null
        val r = porte.appel("GET", "$base/territoire?seance=$id", null)
        if (r.status == 404) return null
        if (r.status != 200) throw ClientMontre.refus(r)
        return LecturesSport.gain(r.body)
    }

    /** Le mot d'Igor : `sujet` matin, seance ou semaine ; null quand il n'a rien à dire ou que le site ne le connaît pas. */
    suspend fun mot(sujet: String, id: String? = null): MotIgor? {
        if (sujet !in setOf("matin", "seance", "semaine") || (id != null && !ClientMontre.ID.matches(id))) return null
        val r = porte.appel("GET", "$base/mot?sujet=$sujet" + (id?.let { "&id=$it" } ?: ""), null)
        if (r.status == 404) return null
        if (r.status != 200) throw ClientMontre.refus(r)
        return LecturesSport.mot(r.body)
    }

    /** Le bilan d'une année (2000 à 2100) ; null hors bornes ou d'un site qui ne le connaît pas (404). */
    suspend fun bilan(annee: Int): BilanMontre? {
        if (annee !in 2000..2100) return null
        val r = porte.appel("GET", "$base/bilan?annee=$annee", null)
        if (r.status == 404) return null
        if (r.status != 200) throw ClientMontre.refus(r)
        return LecturesSport.bilan(r.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    suspend fun materiel(): List<Materiel> {
        val r = porte.appel("GET", "$base/reglages", null)
        if (r.status != 200) throw ClientMontre.refus(r)
        return LecturesSport.materiel(r.body)
    }

    /** Écrit la liste entière du matériel (20 au plus) ; le reste des réglages ne bouge pas. */
    suspend fun ecrisMateriel(l: List<Materiel>) {
        val corps = buildJsonObject {
            putJsonArray("materiel") {
                for (m in l.take(Materiel.MAX)) add(buildJsonObject {
                    put("id", m.id); put("nom", m.nom.take(40)); put("sport", m.sport.cle); put("depuis", m.depuis)
                    if (m.kmMax != null) put("kmMax", m.kmMax) else put("kmMax", JsonNull)
                    put("retire", m.retire)
                    if (m.marque != null) put("marque", m.marque.take(40)) else put("marque", JsonNull)
                    put("place", m.place.cle)
                    m.departKm?.let { put("departKm", it.coerceIn(0.0, 1_000_000.0)) }
                    m.departSeances?.let { put("departSeances", it.coerceIn(0, 100_000)) }
                    m.departHeures?.let { put("departHeures", it.coerceIn(0.0, 100_000.0)) }
                })
            }
        }.toString()
        val r = porte.appel("POST", "$base/reglages", corps.toByteArray())
        if (r.status != 200) throw ClientMontre.refus(r)
    }

    /** L'objectif de sommets de l'année (1 à 1 000) ; null le retire. Le reste des réglages ne bouge pas. */
    suspend fun ecrisObjectif(n: Int?) {
        val corps = buildJsonObject { if (n != null) put("objectifSommets", n.coerceIn(1, 1000)) else put("objectifSommets", JsonNull) }.toString()
        val r = porte.appel("POST", "$base/reglages", corps.toByteArray())
        if (r.status != 200) throw ClientMontre.refus(r)
    }

    /**
     * Le logo d'une marque (igor-geo, d'après Wikidata et Wikimedia Commons, par la porte de la carte) : un PNG de
     * 512 Ko au plus, sinon null (marque inconnue, porte sans octets, réponse qui n'est pas un PNG).
     */
    suspend fun logo(marque: String): ByteArray? {
        val nom = marque.trim().take(60).takeIf { it.length >= 2 } ?: return null
        val p = porte as? work.igor.commun.PorteOctets ?: return null
        val a = p.octets("/site/app/geo/marque/logo?nom=" + java.net.URLEncoder.encode(nom, "UTF-8"))
        if (a.status != 200 || a.bytes.size > 512 * 1024 || a.bytes.size < 8) return null
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        return a.bytes.takeIf { b -> png.indices.all { b[it] == png[it] } }
    }

    /** Votre meilleur passage sur ce tracé (2 000 points au plus, pris régulièrement), ou null. */
    suspend fun fantome(trace: List<PointGeo>): FantomeSport? {
        if (trace.size < 2) return null
        val pts = if (trace.size <= 2000) trace else (0 until 2000).map { trace[(it.toLong() * (trace.size - 1) / 1999).toInt()] }
        val corps = buildJsonObject { putJsonArray("points") { for (p in pts) addJsonArray { add(p.lat); add(p.lon) } } }.toString()
        val r = porte.appel("POST", "$base/fantome", corps.toByteArray())
        if (r.status != 200) throw ClientMontre.refus(r)
        return LecturesSport.fantome(r.body)
    }

    /** Mes séances pour la carte Igor Sport « façon jeu » (croquis 156). */
    suspend fun seancesCarte(): List<SeanceCarte> = lis("$base/seances-carte", LecturesCarteSport::seancesCarte)
    /** Les courses des tuiles déjà faites ; `enCours` : le site en lit encore. */
    suspend fun coursesFaites(): CoursesFaites = lis("$base/courses-faites", LecturesCarteSport::coursesFaites)

    private suspend fun <T> lis(chemin: String, f: (String) -> T?): T {
        val r = porte.appel("GET", chemin, null)
        if (r.status != 200) throw ClientMontre.refus(r)
        return f(r.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }
}

/**
 * La course contre le fantôme : votre meilleur passage rejoué à son rythme sur son tracé. [ou] : où il est après
 * `s` secondes ; [ecart] : à l'endroit où vous êtes, combien de secondes il vous a pris (positif : il est devant).
 */
object Course {
    /** Plus loin que ça du tracé du fantôme, l'écart ne veut rien dire. */
    const val RAYON_M = 60.0
    /** Sous cet écart, « au coude à coude ». */
    const val EGALITE_S = 3.0

    fun ou(f: FantomeSport, s: Double): PointGeo {
        val p = f.points
        if (s <= p.first().s) return PointGeo(p.first().lat, p.first().lon)
        for (i in 1 until p.size) {
            if (p[i].s >= s) {
                val a = p[i - 1]; val b = p[i]
                val k = if (b.s > a.s) (s - a.s) / (b.s - a.s) else 1.0
                return PointGeo(a.lat + (b.lat - a.lat) * k, a.lon + (b.lon - a.lon) * k)
            }
        }
        return PointGeo(p.last().lat, p.last().lon)
    }

    fun ecart(f: FantomeSport, ici: PointGeo, ecouleS: Double): Double? {
        var meilleur = -1; var dMin = Double.MAX_VALUE
        f.points.forEachIndexed { i, p ->
            val d = work.igor.commun.Geo.distanceM(ici.lat, ici.lon, p.lat, p.lon)
            if (d < dMin) { dMin = d; meilleur = i }
        }
        if (meilleur < 0 || dMin > RAYON_M) return null
        return ecouleS - f.points[meilleur].s
    }

    fun texte(ecartS: Double): String {
        if (abs(ecartS) < EGALITE_S) return "Au coude à coude"
        val d = abs(ecartS).roundToInt()
        val t = if (d < 60) "$d s" else "${d / 60} min %02d".format(d % 60)
        return if (ecartS > 0) "Fantôme : $t devant" else "Vous menez de $t"
    }
}

/** Ce qu'une séance a ajouté au territoire : [nouvelles] cellules, soit [pct] % des sentiers autour de la maison. */
data class GainTerritoire(val nouvelles: Int, val pct: Double)

/** Le mot d'Igor, écrit d'après les seules mesures de la montre ([sources]). */
/** Le bilan d'une année : ce que la montre a mesuré, additionné par le cœur ; rien d'inventé. */
data class BilanMontre(
    val annee: Int, val parSport: List<LigneBilan>, val total: LigneBilan,
    val plusLongueKm: Double, val plusGrandeMontee: Int,
    val materiel: List<MaterielBilan>, val defis: List<DefiBilan>,
)
data class LigneBilan(val sport: Categorie, val seances: Int, val km: Double, val montee: Int, val dureeS: Long)
data class MaterielBilan(val id: String, val km: Double, val usurePct: Double?)
data class DefiBilan(val nom: String, val kmAn: Double, val fait: Double) {
    /** La part du défi faite, de 0 à 1. */
    val part: Double get() = (fait / kmAn).coerceIn(0.0, 1.0)
}

data class MotIgor(val texte: String, val sources: List<String>, val date: String?)
