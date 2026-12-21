package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * La lecture des réponses d'igor-geo : tolérante (un champ absent ou faux donne une valeur vide, jamais une erreur),
 * stricte sur les positions (hors bornes : l'élément est laissé de côté).
 */
object Lecture {
    // --- lieux ---
    fun lieuxTuile(e: JsonElement): LieuxTuile {
        val o = e.obj()
        return LieuxTuile(o.bool("complete"), o.arr("f").mapNotNull { r ->
            val a = r as? JsonArray ?: return@mapNotNull null
            if (a.size < 7) return@mapNotNull null
            val id = a[0].str() ?: return@mapNotNull null
            val p = point(a[2].num(), a[1].num()) ?: return@mapNotNull null
            Lieu(id, p, a[3].str().orEmpty(), a[4].str().orEmpty(), a[5].str().orEmpty(), a[6].num()?.toInt() ?: 5)
        })
    }

    fun lieuInfo(e: JsonElement): Lieu? = lieu(e.obj()["place"])

    fun lieuxProches(e: JsonElement): List<Lieu> = e.obj().arr("places").mapNotNull(::lieu)

    private val CLES_LIEU = setOf("id", "lat", "lon", "class", "subclass", "name", "rank", "d")

    private fun lieu(e: JsonElement?): Lieu? {
        val o = e as? JsonObject ?: return null
        val id = o.s("id") ?: return null
        val p = point(o.n("lat"), o.n("lon")) ?: return null
        val infos = o.filterKeys { it !in CLES_LIEU }.mapNotNull { (k, v) -> texte(v)?.let { k to it } }.toMap()
        return Lieu(id, p, o.s("class").orEmpty(), o.s("subclass").orEmpty(), o.s("name").orEmpty(), o.n("rank")?.toInt() ?: 5, infos, o.n("d")?.toInt())
    }

    fun ficheLieu(e: JsonElement): FicheLieu {
        val o = e.obj()
        val f = o["fsq"] as? JsonObject ?: JsonObject(emptyMap())
        val w = o["web"] as? JsonObject ?: JsonObject(emptyMap())
        val k = o["keys"] as? JsonObject ?: JsonObject(emptyMap())
        return FicheLieu(
            note = f.n("rating"), prix = f.s("price"), horaires = f.s("hours"), ouvert = (f["open_now"] as? JsonPrimitive)?.booleanOrNull,
            telephone = f.s("tel"), site = f.s("website"), categorie = f.s("category"), photo = f.s("photo"),
            resume = w.s("answer")?.takeIf { it.isNotBlank() },
            sources = w.arr("results").mapNotNull { r -> (r as? JsonObject)?.let { Source(it.s("title").orEmpty(), it.s("url") ?: return@mapNotNull null, it.s("text").orEmpty()) } },
            cleFoursquare = k.bool("foursquare"), cleTavily = k.bool("tavily"),
        )
    }

    // --- itinéraires ---
    fun itineraires(e: JsonElement): Itineraires {
        val o = e.obj()
        val source = o.s("source")
        val routes = o.arr("routes").ifEmpty { listOfNotNull(o["route"]) }.mapNotNull { itineraire(it, source) }
        return Itineraires(o.bool("enabled"), o.bool("ok"), o.s("error"), routes, source)
    }

    private fun itineraire(e: JsonElement, source: String?): Itineraire? {
        val o = e as? JsonObject ?: return null
        val trace = ligne(o["coords"])
        if (trace.size < 2) return null
        return Itineraire(
            trace = trace, distanceM = o.n("distance") ?: 0.0, dureeS = o.n("duration") ?: 0.0, retardS = o.n("delay") ?: 0.0,
            peageEur = o.n("toll_eur"), mode = o.s("mode") ?: "car", source = o.s("source") ?: source,
            etapes = o.arr("steps").mapNotNull { s ->
                val x = s as? JsonObject ?: return@mapNotNull null
                Etape(x.n("at") ?: 0.0, lonLat(x["loc"]), x.s("maneuver").orEmpty(), x.s("text").orEmpty(), x.s("road").orEmpty(),
                    x.arr("refs").mapNotNull { it.str() }, x.s("exit").orEmpty(), x.s("to").orEmpty(), x.n("angle"), x.s("junction").orEmpty())
            },
            troncons = o.arr("legs").mapNotNull { l ->
                val x = l as? JsonObject ?: return@mapNotNull null
                val m = x.n("distance")?.takeIf { it.isFinite() && it >= 0 } ?: return@mapNotNull null
                val t = x.n("duration")?.takeIf { it.isFinite() && it >= 0 } ?: return@mapNotNull null
                TronconEtape(m, t)
            },
            bouchons = o.arr("jams").mapNotNull { j ->
                val x = j as? JsonObject ?: return@mapNotNull null
                Troncon(x.n("start")?.toInt() ?: 0, x.n("end")?.toInt() ?: 0, x.n("level")?.toInt() ?: 0, x.n("delay")?.toInt() ?: 0, x.s("kind").orEmpty())
            },
            limites = o.arr("limits").mapNotNull { l ->
                val x = l as? JsonObject ?: return@mapNotNull null
                val v = x.n("v")?.toInt()?.takeIf { it in 5..200 } ?: return@mapNotNull null
                LimiteTroncon(x.n("start")?.toInt() ?: return@mapNotNull null, x.n("end")?.toInt() ?: return@mapNotNull null, v)
            },
            voies = o.arr("lanes").mapNotNull { l ->
                val x = l as? JsonObject ?: return@mapNotNull null
                val vs = x.arr("lanes").mapNotNull { v -> (v as? JsonObject)?.let { Voie(it.arr("dirs").mapNotNull { d -> d.str() }, it.s("follow").orEmpty()) } }
                if (vs.isEmpty()) null else VoiesTroncon(x.n("start")?.toInt() ?: return@mapNotNull null, x.n("end")?.toInt() ?: return@mapNotNull null, vs)
            },
            peages = portions(o["tolls"]), tunnels = portions(o["tunnels"]), ferries = portions(o["ferries"]), zfe = portions(o["lez"]),
            correspondances = o.arr("legs").mapNotNull { l ->
                (l as? JsonObject)?.let { Correspondance(it.s("mode").orEmpty(), it.s("dep").orEmpty(), it.s("kind").orEmpty(), it.s("name").orEmpty()) }
            },
            transports = detailTransports(o),
            garesPeage = o.arr("toll_gares").take(20).mapNotNull { g ->
                val x = g as? JsonObject ?: return@mapNotNull null
                val eur = x.n("eur")?.takeIf { it.isFinite() && it in 0.0..1000.0 } ?: return@mapNotNull null
                val lat = x.n("lat")?.takeIf { it.isFinite() && it in -90.0..90.0 } ?: return@mapNotNull null
                val lon = x.n("lon")?.takeIf { it.isFinite() && it in -180.0..180.0 } ?: return@mapNotNull null
                GarePeage(eur, PointGeo(lat, lon), x.s("nom").orEmpty().trim().take(40))
            },
            entreesPeage = o.arr("toll_entrees").take(20).mapNotNull { g ->
                val x = g as? JsonObject ?: return@mapNotNull null
                val lat = x.n("lat")?.takeIf { it.isFinite() && it in -90.0..90.0 } ?: return@mapNotNull null
                val lon = x.n("lon")?.takeIf { it.isFinite() && it in -180.0..180.0 } ?: return@mapNotNull null
                EntreePeage(PointGeo(lat, lon), x.s("nom").orEmpty().trim().take(40))
            },
        )
    }

    /**
     * Le détail d'un trajet en transports (igor-geo 0.85) : seulement si ses étapes portent leurs arrêts ou leur tracé
     * (un igor-geo plus ancien ne les donne pas : null, l'affichage d'avant). Un résumé absent est refait des étapes.
     */
    private fun detailTransports(o: JsonObject): DetailTransports? {
        val legs = o.arr("legs").mapNotNull { it as? JsonObject }
        if (legs.isEmpty() || legs.none { it["departure"] is JsonObject || it["coords"] is JsonArray }) return null
        val etapes = legs.map(::etapeTransport)
        val aPied = etapes.filter { it.aPied }
        val lignes = o.arr("lines").mapNotNull { l ->
            val x = l as? JsonObject ?: return@mapNotNull null
            LigneDuTrajet(x.s("mode").orEmpty(), x.s("kind").orEmpty(), x.s("line").orEmpty(), couleur(x.s("color"), ""), couleur(x.s("text_color"), ""))
        }.ifEmpty { etapes.filter { !it.aPied }.map { LigneDuTrajet(it.mode, it.sorte, it.ligne, it.couleur, it.couleurTexte) } }
        val marcheS = o.n("walk_s") ?: aPied.sumOf { it.dureeS }
        return DetailTransports(
            dep = o.s("dep")?.ifBlank { null } ?: etapes.first().depart.heure, arr = o.s("arr")?.ifBlank { null } ?: etapes.last().arrivee.heure,
            depInstant = o.s("dep_time").orEmpty(), arrInstant = o.s("arr_time").orEmpty(), trajetS = o.n("trip_s"),
            correspondances = o.n("transfers")?.toInt() ?: (etapes.count { !it.aPied } - 1).coerceAtLeast(0),
            marcheS = marcheS, marcheM = o.n("walk_m") ?: aPied.sumOf { it.distanceM },
            marcheMin = o.n("walk_min")?.toInt() ?: Math.round(marcheS / 60).toInt(),
            lignes = lignes, etapes = etapes,
        )
    }

    private fun etapeTransport(x: JsonObject): EtapeTransport {
        val inter = x.arr("intermediate").mapNotNull { (it as? JsonObject)?.let(::arretTrajet) }
        return EtapeTransport(
            mode = x.s("mode").orEmpty(), sorte = x.s("kind").orEmpty(), ligne = x.s("line").orEmpty(), nom = x.s("name").orEmpty(),
            direction = x.s("headsign").orEmpty(), couleur = couleur(x.s("color"), ""), couleurTexte = couleur(x.s("text_color"), ""),
            depart = (x["departure"] as? JsonObject)?.let(::arretTrajet) ?: ArretTrajet(x.s("from").orEmpty(), null, x.s("dep").orEmpty()),
            arrivee = (x["arrival"] as? JsonObject)?.let(::arretTrajet) ?: ArretTrajet(x.s("to").orEmpty(), null, x.s("arr").orEmpty()),
            intermediaires = inter, arretsTraverses = maxOf(x.n("stops")?.toInt() ?: 0, inter.size),
            dureeS = x.n("duration") ?: 0.0, distanceM = x.n("distance") ?: 0.0, trace = ligne(x["coords"]), traceApprochee = x.bool("coords_approx"),
        )
    }

    private fun arretTrajet(a: JsonObject) = ArretTrajet(
        a.s("name").orEmpty(), point(a.n("lat"), a.n("lon")), a.s("hhmm").orEmpty(), a.s("time").orEmpty(), a.s("platform").orEmpty(), a.n("delay")?.toInt() ?: 0,
    )

    /** [[début, fin], …] → portions (indices de la trace). */
    private fun portions(e: JsonElement?): List<Portion> = (e as? JsonArray).orEmpty().mapNotNull { p ->
        val a = p as? JsonArray ?: return@mapNotNull null
        if (a.size < 2) return@mapNotNull null
        Portion(a[0].num()?.toInt() ?: return@mapNotNull null, a[1].num()?.toInt() ?: return@mapNotNull null)
    }

    // --- transports ---
    fun departs(e: JsonElement): Departs {
        val o = e.obj()
        val stop = o["stop"] as? JsonObject
        return Departs(
            actif = o.bool("enabled"), ok = o.bool("ok"), erreur = o.s("error"),
            arret = stop?.s("id")?.let { Arret(it, stop.s("name").orEmpty()) },
            departs = o.arr("departures").mapNotNull { d ->
                val x = d as? JsonObject ?: return@mapNotNull null
                Depart(x.s("mode").orEmpty(), x.s("line").orEmpty(), couleur(x.s("color")), couleur(x.s("text_color"), "#FFFFFF"), x.s("direction").orEmpty(),
                    x.s("time").orEmpty(), x.n("min")?.toInt() ?: 0, x.bool("realtime"), x.n("delay")?.toInt() ?: 0, x.s("headsign").orEmpty(),
                    x.n("at")?.toLong()?.takeIf { it > 0 })
            },
            perturbations = o.arr("disruptions").mapNotNull { it.str() },
            source = o.s("source"),
            lignes = o.arr("lines").mapNotNull { l ->
                val x = l as? JsonObject ?: return@mapNotNull null
                val n = x.s("line").orEmpty().takeIf { it.isNotBlank() } ?: return@mapNotNull null
                LigneArret(x.s("mode").orEmpty(), n, couleur(x.s("color")), couleur(x.s("text_color"), "#FFFFFF"))
            },
        )
    }

    fun lignesTransport(e: JsonElement): LignesTransport {
        val o = e.obj()
        val d = o["data"] as? JsonObject ?: JsonObject(emptyMap())
        return LignesTransport(
            enAttente = o.bool("pending"),
            lignes = d.arr("lines").mapNotNull { f ->
                val (g, p) = feature(f) ?: return@mapNotNull null
                LigneTransport(p.s("id").orEmpty(), p.s("mode").orEmpty(), p.s("ref").orEmpty(), couleur(p.s("colour")), p.s("name").orEmpty(), p.s("net").orEmpty(), lignes(g))
            },
            stations = d.arr("stations").mapNotNull { f ->
                val (g, p) = feature(f) ?: return@mapNotNull null
                val pos = lonLat((g as? JsonObject)?.get("coordinates")) ?: return@mapNotNull null
                val ls = runCatching { Json.parseToJsonElement(p.s("lines") ?: "[]") as? JsonArray }.getOrNull().orEmpty().mapNotNull { l ->
                    val a = l as? JsonArray ?: return@mapNotNull null
                    if (a.size < 3) null else LigneDeStation(a[0].str().orEmpty(), a[1].str().orEmpty(), couleur(a[2].str()))
                }
                Station(pos, p.s("mode").orEmpty(), couleur(p.s("colour")), p.s("badge").orEmpty(), p.s("refs").orEmpty(), ls)
            },
        )
    }

    // --- sentiers ---
    fun sentiers(e: JsonElement): SentiersTuile {
        val o = e.obj()
        val g = o["geojson"] as? JsonObject ?: JsonObject(emptyMap())
        return SentiersTuile(o.bool("pending"), o.bool("outside"), g.arr("features").mapNotNull { f ->
            val (geo, p) = feature(f) ?: return@mapNotNull null
            Sentier(p.s("id").orEmpty(), p.s("name").orEmpty(), p.s("ref").orEmpty(), p.s("net").orEmpty(), p.s("colour").orEmpty(), lignes(geo), p.s("osmc").orEmpty().take(60))
        })
    }

    /** Les pistes de ski d'un carré (croquis 148) : une sorte inconnue est oubliée ; la couleur vient de [Pistes]. */
    fun pistes(e: JsonElement): PistesTuile {
        val o = e.obj()
        val g = o["geojson"] as? JsonObject ?: JsonObject(emptyMap())
        return PistesTuile(o.bool("pending"), g.arr("features").mapNotNull { f ->
            val (geo, p) = feature(f) ?: return@mapNotNull null
            val sorte = Pistes.sorte(p.s("sorte")) ?: return@mapNotNull null
            val traces = lignes(geo).takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            Piste(p.s("id").orEmpty().take(24), p.s("nom").orEmpty().take(60), sorte, Pistes.niveau(p.s("niveau")), p.s("remontee").orEmpty().take(20), traces)
        })
    }

    fun sentierInfo(e: JsonElement): SentierInfo? {
        val t = e.obj()["trail"] as? JsonObject ?: return null
        val infos = t.filterKeys { it !in setOf("id", "km_seen", "network_label") }.mapNotNull { (k, v) -> texte(v)?.let { k to it } }.toMap()
        return SentierInfo(t.s("id").orEmpty(), t.s("network_label").orEmpty(), t.n("km_seen"), infos)
    }

    fun profil(e: JsonElement): Profil? {
        val o = e.obj()
        if (!o.bool("ok")) return null
        return Profil(o.arr("z").mapNotNull { it.num() }, o.n("up") ?: 0.0, o.n("down") ?: 0.0)
    }

    // --- trajets ---
    fun trajets(e: JsonElement): List<Trajet> = e.obj().arr("trips").mapNotNull(::trajet)

    fun trajet(e: JsonElement): Trajet? {
        val o = e as? JsonObject ?: return null
        val cle = o.s("key") ?: return null
        val obd = (o["obd"] as? JsonObject)?.mapNotNull { (k, v) -> texte(v)?.let { k to it } }?.toMap().orEmpty()
        return Trajet(
            cle, o.s("source").orEmpty(), o.n("started_at")?.toLong() ?: 0, o.n("ended_at")?.toLong() ?: 0,
            o.n("distance_m") ?: 0.0, o.n("duration_s") ?: 0.0, lonLat(o["start"]), lonLat(o["end"]), obd,
            trace = ligne((o["geometry"] as? JsonObject)?.get("coordinates")),
            instants = o.arr("times").mapNotNull { (it as? JsonPrimitive)?.longOrNull },
            vitesses = o.arr("speeds").map { it.num() },
        )
    }

    // --- voiture ---
    fun voitureGaree(e: JsonElement): VoitureGaree? {
        val o = e.obj()
        if (!o.bool("ok")) return null
        val p = point(o.n("lat"), o.n("lon")) ?: return null
        return VoitureGaree(p, o.s("since").orEmpty(), o.n("age_s")?.toLong() ?: 0, o.bool("moving"), o.s("tracker").orEmpty())
    }

    fun destination(e: JsonElement): Destination? = destinationDe(e.obj()["parsed"])

    private fun destinationDe(e: JsonElement?): Destination? {
        val o = e as? JsonObject ?: return null
        val p = point(o.n("lat"), o.n("lon")) ?: return null
        return Destination(p, o.s("name").orEmpty(), o.arr("via").mapNotNull(::destinationDe), o.arr("avoid").mapNotNull { it.str() })
    }

    // --- souvenirs ---
    fun souvenirs(e: JsonElement): Souvenirs {
        val o = e.obj()
        return Souvenirs(o.bool("enabled"), o.arr("photos").mapNotNull { x ->
            val p = x as? JsonObject ?: return@mapNotNull null
            val id = p.n("id")?.toLong() ?: return@mapNotNull null
            Souvenir(id, point(p.n("lat"), p.n("lon")) ?: return@mapNotNull null, p.n("taken")?.toLong() ?: 0, p.s("name").orEmpty())
        }, o.n("total")?.toInt() ?: 0, o.n("placed")?.toInt() ?: 0, o.n("to_read")?.toInt() ?: 0)
    }

    // --- état des services ---
    fun etatServices(e: JsonElement): EtatServices {
        val o = e.obj()
        val cles = (o["keys"] as? JsonObject)?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.booleanOrNull?.let { k to it } }?.toMap().orEmpty()
        val services = (o["services"] as? JsonObject)?.mapNotNull { (k, v) ->
            val x = v as? JsonObject ?: return@mapNotNull null
            k to EtatService(x.bool("ok"), x.s("detail").orEmpty(), x.n("at") ?: 0.0, x.n("calls")?.toInt() ?: 0, x.n("fails")?.toInt() ?: 0)
        }?.toMap().orEmpty()
        return EtatServices(cles, services)
    }

    // --- outils ---
    private val COULEUR = Regex("^#[0-9A-Fa-f]{6}$")

    /** Une couleur « #RRGGBB » ; autre chose (un nom, une injection) donne la couleur de repli. */
    fun couleur(s: String?, repli: String = "#7D8796"): String = s?.takeIf(COULEUR::matches)?.uppercase() ?: repli

    private fun point(lat: Double?, lon: Double?): PointGeo? =
        if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0 || lat.isNaN() || lon.isNaN()) null else PointGeo(lat, lon)

    /** [lon, lat] → point. */
    private fun lonLat(e: JsonElement?): PointGeo? {
        val a = e as? JsonArray ?: return null
        if (a.size < 2) return null
        return point(a[1].num(), a[0].num())
    }

    private fun ligne(e: JsonElement?): List<PointGeo> = (e as? JsonArray).orEmpty().mapNotNull(::lonLat)

    private fun lignes(geometrie: JsonElement?): List<List<PointGeo>> {
        val g = geometrie as? JsonObject ?: return emptyList()
        val c = g["coordinates"]
        return when (g.s("type")) {
            "LineString" -> listOf(ligne(c))
            "MultiLineString" -> (c as? JsonArray).orEmpty().map(::ligne)
            else -> emptyList()
        }.filter { it.size >= 2 }
    }

    private fun feature(f: JsonElement): Pair<JsonElement?, JsonObject>? {
        val o = f as? JsonObject ?: return null
        return o["geometry"] to (o["properties"] as? JsonObject ?: JsonObject(emptyMap()))
    }

    private fun texte(v: JsonElement): String? = when (v) {
        is JsonNull -> null
        is JsonPrimitive -> v.content
        else -> null
    }

    private fun JsonElement.obj(): JsonObject = this as? JsonObject ?: JsonObject(emptyMap())
    private fun JsonObject.arr(k: String): List<JsonElement> = (this[k] as? JsonArray).orEmpty()
    private fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonObject.n(k: String): Double? = this[k]?.num()
    private fun JsonObject.bool(k: String): Boolean = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false
    private fun JsonElement.str(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonElement.num(): Double? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull && !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
}
