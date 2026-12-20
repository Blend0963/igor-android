package work.igor.commun.montre

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import work.igor.commun.explorer.PointGeo
import work.igor.connect.contrat.Activites
import work.igor.connect.contrat.Detection
import work.igor.connect.contrat.Nuit
import work.igor.connect.contrat.Phase
import work.igor.connect.contrat.PointJour
import work.igor.connect.contrat.SPORTS
import work.igor.connect.contrat.Seance
import work.igor.connect.contrat.TypePhase
import work.igor.connect.contrat.Wire
import java.time.LocalDate

/*
 * Les lectures du site pour la montre (routes du lot G), en un seul fichier. Chaque lecteur est strict sur la forme
 * générale (un objet JSON, sinon null) et tolérant sur les champs : un champ absent ou faux devient null (ou une liste
 * vide), un élément de liste illisible est sauté, jamais une exception. Les champs inconnus sont ignorés. Les zones,
 * les records, la charge et les portions viennent du site : le téléphone ne les recalcule pas.
 *
 * Les formes (JSON simple, sans "ok" ; une erreur est {"ok":false,"error":"<mot>"}) :
 *
 * GET montre/resume?de=AAAA-MM-JJ&a=AAAA-MM-JJ   (de ≤ a, 93 jours au plus)
 *   { de, a,
 *     jours: [{ date, repos, pas, calories, bpmMin, bpmMax, bpmMoy, stressMoy, energieMin, energieMax, energieFin,
 *               spo2Min, spo2Moy, respirationMoy, points: [{ t, bpm, stress, energie, spo2, respiration, pas }] }],  (un point par 5 min)
 *     nuits: [{ id, debut, fin, score, dureeMin, profondMin, legerMin, paradoxalMin, eveilMin, phases: [{ debut, fin, type }] }],
 *     charge: { j7, j28, ratio },                         (ratio = j7/(j28/4) ou null)
 *     objectifs: { pas: { objectif, fait, date } | null, kmSemaine: { objectif, fait, debut } | null },
 *     semaine: [{ date, pas, repos, sommeilMin }] }        (7 entrées finissant à a)
 *
 * GET montre/detections?de=AAAA-MM-JJ&a=AAAA-MM-JJ  →  { de, a, detections: [{ debut, dureeS, type }], apercus: [{ id, debut, dureeS, poulsMoy }] }
 *   les activités détectées SEULES par la montre (Move IQ), sans celles qui recouvrent une séance, et les aperçus santé ;
 *   un site d'avant répond 404 : rien de détecté.
 *
 * GET montre/seances?avant=<ms>&n=<1..50>  →  { seances: [Resume], suite: <ms> | null, records: [Record] }   (sans les aperçus santé)
 *   Resume = { id, sport, activite, nomProfil, nom, categorie, debut, dureeS, distanceM, dPlus, dMoins, calories, poulsMoy, poulsMax, cadenceMoy, fitId, gps,
 *              allureMoyS, apercu: [[lat,lon]] (≤ 64), meilleurs: { "1000", "5000", "10000" } (secondes ou null),
 *              zonesS: [5 nombres], zonesMax, meteo: { temp, condition, vent, pluie, source } | null }
 *   Record = { sport, distanceM: { valeur, seance } | null, dureeS: (idem), dPlus: (idem), temps: { "1000": (idem), "5000", "10000" } }
 *
 * GET montre/seance/<id>  →  Resume + { tours: [{ debut, dureeS, distanceM }], flux: { t, lat, lon, alt, bpm, cadence, vitesse, temp },
 *   portions: [{ id, longueurM, debut: [lat,lon], fin: [lat,lon], passages: [{ seance, tempsS, de, a }], meilleur: <un passage> }] }
 *
 * GET montre/reglages  →  { seuilHaut, seuilBas, minutes, zonesMax?, objectifPas?, objectifKmSemaine? }  (défauts 110, 40, 10)
 * POST montre/reglages : changement strict (null retire un champ) ; rend les réglages obtenus.
 * POST montre/seance/<id>/nom  { nom: texte | null, categorie: <Categorie.cle> | null } → { ok, nom, categorie }
 */

data class JourResume(
    val date: String,
    val repos: Int? = null, val pas: Int? = null, val calories: Int? = null,
    val bpmMin: Int? = null, val bpmMax: Int? = null, val bpmMoy: Int? = null,
    val stressMoy: Int? = null,
    val energieMin: Int? = null, val energieMax: Int? = null, val energieFin: Int? = null,
    val spo2Min: Int? = null, val spo2Moy: Int? = null,
    val respirationMoy: Double? = null,
    val points: List<PointJour> = emptyList(),
    /** La forme selon la montre (VO2max, âge de forme, charges, récupération) ; null si elle n'en a rien dit. */
    val forme: FormeJour? = null,
)

/** Ce que la montre dit de la forme un jour donné : ses propres calculs, jamais refaits par Igor. */
data class FormeJour(
    val vo2max: Double? = null, val vo2maxVelo: Double? = null, val ageForme: Int? = null,
    val chargeAigue: Int? = null, val chargeChronique: Int? = null, val recuperationH: Int? = null,
) {
    val vide: Boolean get() = listOf(vo2max, vo2maxVelo, ageForme, chargeAigue, chargeChronique, recuperationH).all { it == null }

    companion object {
        /** La forme la plus récente que la montre a donnée parmi [jours] ; null sans aucune. */
        fun derniere(jours: List<JourResume>): FormeJour? = jours.sortedByDescending { it.date }.firstNotNullOfOrNull { it.forme?.takeIf { f -> !f.vide } }
    }
}

/** Une nuit et ses durées comptées par le site (minutes) ; [minutes] : par phase, celles que le site a données. */
data class NuitResume(
    val nuit: Nuit,
    val dureeMin: Int? = null,
    val minutes: Map<TypePhase, Int> = emptyMap(),
)

data class Charge(val j7: Int?, val j28: Int?, val ratio: Double? = null)
data class Objectifs(val pas: Int?, val kmSemaine: Double?, val pasFaits: Int?, val kmFaits: Double?)
data class JourSemaine(val date: String, val pas: Int? = null, val repos: Int? = null, val sommeilMin: Int? = null)
data class ResumeMontre(
    val jours: List<JourResume>,
    val nuits: List<NuitResume>,
    val charge: Charge? = null,
    val objectifs: Objectifs? = null,
    val semaine: List<JourSemaine> = emptyList(),
)

data class Meteo(val temp: Double?, val condition: String?, val vent: Double?, val pluie: Double?)

data class SeanceResume(
    val id: String, val sport: String, val debut: Long, val dureeS: Int,
    val distanceM: Double? = null, val dPlus: Double? = null, val dMoins: Double? = null, val calories: Int? = null,
    val poulsMoy: Int? = null, val poulsMax: Int? = null, val cadenceMoy: Int? = null,
    val fitId: String? = null, val gps: Boolean? = null, val allureMoyS: Int? = null,
    val apercu: List<PointGeo> = emptyList(),
    /** Les meilleurs temps de la séance, par distance en mètres (1000, 5000, 10000), en secondes. */
    val meilleurs: Map<Int, Int> = emptyMap(),
    /** Le temps passé dans chaque zone (5 nombres, en secondes), compté par le site ; vide sinon. */
    val zonesS: List<Int> = emptyList(),
    val zonesMax: Int? = null,
    val meteo: Meteo? = null,
    /** Le nom choisi par la personne (demande 9) ; null : le titre est celui du sport. */
    val nom: String? = null,
    /** La catégorie choisie, sinon celle du sport de la montre. */
    val categorie: Categorie = Categorie.deSport(sport),
    /** Le type d'activité (clé du catalogue [Activites]) ; null d'un site d'avant : celui du sport. */
    val activite: String? = null,
    /** Le nom du profil de la montre (« Squash », un profil personnalisé), s'il est connu. */
    val nomProfil: String? = null,
    /** Le Training Effect aérobie calculé par la montre (0 à 5), s'il est dans la séance. */
    val teAerobie: Double? = null,
) {
    /** Le type à montrer : celui de la séance, sinon celui de son sport (une séance d'un site d'avant). */
    val type: Activites.Type get() = Activites.type(activite ?: Activites.duSport(sport))
}

/** Une activité que la montre a détectée seule (rien n'a été lancé) : à part des séances. */
data class DetectionSite(val debut: Long, val dureeS: Int, val type: String)
/** Un aperçu santé lancé sur la montre : ni une séance de sport, ni une détection. */
data class ApercuSante(val id: String, val debut: Long, val dureeS: Int, val poulsMoy: Int? = null)
data class Detections(val detections: List<DetectionSite> = emptyList(), val apercus: List<ApercuSante> = emptyList())

/** Une valeur de record et la séance qui la porte. */
data class ValeurRecord(val valeur: Double, val seance: String?)
data class Record(
    val sport: String,
    val distanceM: ValeurRecord? = null,
    val dureeS: ValeurRecord? = null,
    val dPlus: ValeurRecord? = null,
    /** Les meilleurs temps (secondes), par distance en mètres. */
    val temps: Map<Int, ValeurRecord> = emptyMap(),
)
data class ListeSeances(val seances: List<SeanceResume>, val records: List<Record> = emptyList(), val suite: Long? = null)

data class Passage(val seance: String, val tempsS: Int, val de: Long? = null, val a: Long? = null)
data class Portion(
    val id: String, val longueurM: Double?, val debut: PointGeo?, val fin: PointGeo?,
    val passages: List<Passage>, val meilleur: Passage?,
) {
    fun passage(seance: String): Passage? = passages.filter { it.seance == seance }.minByOrNull { it.tempsS }
}
data class SeanceDetail(val seance: Seance, val resume: SeanceResume, val portions: List<Portion> = emptyList())

/** Les réglages de la montre gardés sur le site : zones, seuils d'alerte, objectifs. */
data class ReglagesSite(
    val zonesMax: Int? = null,
    val seuilHaut: Int = 110,
    val seuilBas: Int = 40,
    val minutes: Int = 10,
    val objectifPas: Int? = null,
    val objectifKmSemaine: Double? = null,
    /** « Retour à la maison sur le mur » (M2) : le tracé d'une séance finie près de la maison, montré aux tablettes. */
    val murRetour: Boolean = false,
    /** Le mot d'Igor du matin lu à voix haute à l'ouverture de Santé ; éteint par défaut. */
    val motMatinVoix: Boolean = false,
) {
    fun seuils() = Seuils(seuilHaut, seuilBas, minutes)

    /** Pour POST montre/reglages : changement strict, un champ à null est retiré du site. */
    fun json(): String = buildJsonObject {
        put("seuilHaut", seuilHaut); put("seuilBas", seuilBas); put("minutes", minutes)
        put("zonesMax", zonesMax); put("objectifPas", objectifPas); put("objectifKmSemaine", objectifKmSemaine)
        put("murRetour", murRetour); put("motMatinVoix", motMatinVoix)
    }.toString()
}

object LecturesSite {
    /** Au-delà, une réponse n'est pas lue (une séance réduite fait moins de 1 Mo). */
    const val MAX_OCTETS = 8 * 1024 * 1024

    fun resume(s: String): ResumeMontre? {
        val o = objet(s) ?: return null
        val obj = o["objectifs"] as? JsonObject
        val pas = obj?.get("pas") as? JsonObject
        val km = obj?.get("kmSemaine") as? JsonObject
        return ResumeMontre(
            jours = liste(o["jours"]).mapNotNull { jour(it as? JsonObject) },
            nuits = liste(o["nuits"]).mapNotNull { nuit(it as? JsonObject) },
            charge = (o["charge"] as? JsonObject)?.let { Charge(it.entier("j7"), it.entier("j28"), it.reel("ratio")) },
            objectifs = obj?.let { Objectifs(pas?.entier("objectif"), km?.reel("objectif"), pas?.entier("fait"), km?.reel("fait")) },
            semaine = liste(o["semaine"]).take(31).mapNotNull { e ->
                val x = e as? JsonObject ?: return@mapNotNull null
                val d = x.date("date") ?: return@mapNotNull null
                JourSemaine(d, x.entier("pas"), x.entier("repos"), x.entier("sommeilMin"))
            },
        )
    }

    fun seances(s: String): ListeSeances? {
        val o = objet(s) ?: return null
        return ListeSeances(
            seances = liste(o["seances"]).take(50).mapNotNull { resumeSeance(it as? JsonObject) },
            records = liste(o["records"]).take(20).mapNotNull { record(it as? JsonObject) },
            suite = o.long("suite"),
        )
    }

    fun seance(s: String): SeanceDetail? {
        val o = objet(s) ?: return null
        val resume = resumeSeance(o) ?: return null
        val flux = o["flux"] as? JsonObject ?: return null
        // La séance du contrat, refaite avec ses seuls champs : Wire vérifie le flux (listes de même longueur, bornes).
        val propre = buildJsonObject {
            put("v", 1); put("type", "seance")
            put("id", resume.id); put("sport", resume.sport); put("debut", resume.debut); put("dureeS", resume.dureeS)
            resume.distanceM?.let { put("distanceM", it) }; resume.dPlus?.let { put("dPlus", it) }; resume.dMoins?.let { put("dMoins", it) }
            resume.calories?.let { put("calories", it) }; resume.poulsMoy?.let { put("poulsMoy", it) }
            resume.poulsMax?.let { put("poulsMax", it) }; resume.cadenceMoy?.let { put("cadenceMoy", it) }
            put("tours", JsonArray(liste(o["tours"]).take(500).mapNotNull { e ->
                val x = e as? JsonObject ?: return@mapNotNull null
                val d = x.long("debut") ?: return@mapNotNull null
                val du = x.entier("dureeS") ?: return@mapNotNull null
                buildJsonObject { put("debut", d); put("dureeS", du); x.reel("distanceM")?.let { put("distanceM", it) } }
            }))
            put("flux", flux)
            resume.fitId?.let { put("fitId", it) }
        }
        val seance = Wire.decodeSeance(propre.toString()) ?: return null
        return SeanceDetail(seance, resume, liste(o["portions"]).take(50).mapNotNull { portion(it as? JsonObject) })
    }

    /** La réponse de `GET montre/detections` : 200 détections et 50 aperçus au plus, les mal formés oubliés. */
    fun detections(s: String): Detections? {
        val o = objet(s) ?: return null
        return Detections(
            detections = liste(o["detections"]).take(200).mapNotNull { e ->
                val x = e as? JsonObject ?: return@mapNotNull null
                val d = x.long("debut")?.takeIf { it >= 0 } ?: return@mapNotNull null
                val du = x.entier("dureeS")?.takeIf { it in 1..Detection.DUREE_MAX_S } ?: return@mapNotNull null
                val t = x.texte("type")?.takeIf { Activites.CLE.matches(it) } ?: return@mapNotNull null
                DetectionSite(d, du, t)
            },
            apercus = liste(o["apercus"]).take(50).mapNotNull { e ->
                val x = e as? JsonObject ?: return@mapNotNull null
                val id = x.texte("id")?.takeIf { ClientMontre.ID.matches(it) } ?: return@mapNotNull null
                val d = x.long("debut") ?: return@mapNotNull null
                ApercuSante(id, d, x.entier("dureeS")?.takeIf { it >= 0 } ?: 0, x.entier("poulsMoy")?.takeIf { it in 25..240 })
            },
        )
    }

    fun reglages(s: String): ReglagesSite? {
        val brut = objet(s) ?: return null
        val o = brut["reglages"] as? JsonObject ?: brut
        val d = ReglagesSite()
        return ReglagesSite(
            zonesMax = o.entier("zonesMax")?.takeIf { it in 100..240 },
            seuilHaut = o.entier("seuilHaut")?.takeIf { it in 60..220 } ?: d.seuilHaut,
            seuilBas = o.entier("seuilBas")?.takeIf { it in 20..80 } ?: d.seuilBas,
            minutes = o.entier("minutes")?.takeIf { it in 1..120 } ?: d.minutes,
            objectifPas = o.entier("objectifPas")?.takeIf { it in 1..200_000 },
            objectifKmSemaine = o.reel("objectifKmSemaine")?.takeIf { it > 0 && it <= 2_000 },
            murRetour = o.nombre("murRetour")?.booleanOrNull ?: d.murRetour,
            motMatinVoix = o.nombre("motMatinVoix")?.booleanOrNull ?: d.motMatinVoix,
        )
    }

    // --- les morceaux ---

    private fun jour(o: JsonObject?): JourResume? {
        o ?: return null
        val date = o.date("date") ?: return null
        return JourResume(
            date = date, repos = o.entier("repos"), pas = o.entier("pas"), calories = o.entier("calories"),
            bpmMin = o.entier("bpmMin"), bpmMax = o.entier("bpmMax"), bpmMoy = o.entier("bpmMoy"),
            stressMoy = o.entier("stressMoy"),
            energieMin = o.entier("energieMin"), energieMax = o.entier("energieMax"), energieFin = o.entier("energieFin"),
            spo2Min = o.entier("spo2Min"), spo2Moy = o.entier("spo2Moy"), respirationMoy = o.reel("respirationMoy"),
            points = liste(o["points"]).take(5_000).mapNotNull { p ->
                val x = p as? JsonObject ?: return@mapNotNull null
                val t = x.long("t") ?: return@mapNotNull null
                PointJour(t, x.entier("bpm"), x.entier("stress"), x.entier("energie"), x.entier("spo2"), x.reel("respiration"), x.entier("pas"))
            }.sortedBy { it.t },
            forme = (o["forme"] as? JsonObject)?.let { f ->
                FormeJour(f.reel("vo2max")?.takeIf { it in 10.0..100.0 }, f.reel("vo2maxVelo")?.takeIf { it in 10.0..100.0 },
                    f.entier("ageForme")?.takeIf { it in 5..120 }, f.entier("chargeAigue")?.takeIf { it >= 0 },
                    f.entier("chargeChronique")?.takeIf { it >= 0 }, f.entier("recuperationH")?.takeIf { it in 0..240 })
            }?.takeIf { !it.vide },
        )
    }

    private fun nuit(o: JsonObject?): NuitResume? {
        o ?: return null
        val id = o.texte("id") ?: return null
        val debut = o.long("debut") ?: return null
        val fin = o.long("fin")?.takeIf { it >= debut } ?: return null
        val phases = liste(o["phases"]).take(2_000).mapNotNull { p ->
            val x = p as? JsonObject ?: return@mapNotNull null
            val type = TypePhase.entries.firstOrNull { it.name == x.texte("type") } ?: return@mapNotNull null
            val d = x.long("debut") ?: return@mapNotNull null
            val f = x.long("fin")?.takeIf { it >= d } ?: return@mapNotNull null
            Phase(d, f, type)
        }.sortedBy { it.debut }
        val minutes = listOf(TypePhase.Profond to "profondMin", TypePhase.Leger to "legerMin", TypePhase.Paradoxal to "paradoxalMin", TypePhase.Eveil to "eveilMin")
            .mapNotNull { (t, k) -> o.entier(k)?.takeIf { it >= 0 }?.let { t to it } }.toMap()
        return NuitResume(Nuit(id.take(100), debut, fin, phases, o.entier("score")), o.entier("dureeMin")?.takeIf { it >= 0 }, minutes)
    }

    private fun resumeSeance(o: JsonObject?): SeanceResume? {
        o ?: return null
        val id = o.texte("id")?.takeIf { ClientMontre.ID.matches(it) } ?: return null
        val debut = o.long("debut") ?: return null
        val meilleurs = (o["meilleurs"] as? JsonObject)?.let { m -> DISTANCES.mapNotNull { d -> m.entier(d.toString())?.takeIf { it > 0 }?.let { d to it } }.toMap() }.orEmpty()
        val zones = liste(o["zonesS"]).map { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.doubleOrNull?.takeIf { v -> v.isFinite() && v >= 0 }?.toInt() }
        val sport = o.texte("sport")?.takeIf { it in SPORTS } ?: "autre"
        return SeanceResume(
            id = id, sport = sport, debut = debut, dureeS = o.entier("dureeS")?.takeIf { it >= 0 } ?: 0,
            distanceM = o.reel("distanceM"), dPlus = o.reel("dPlus"), dMoins = o.reel("dMoins"), calories = o.entier("calories"),
            poulsMoy = o.entier("poulsMoy"), poulsMax = o.entier("poulsMax"), cadenceMoy = o.entier("cadenceMoy"),
            fitId = o.texte("fitId")?.takeIf { ClientMontre.ID.matches(it) },
            teAerobie = o.reel("teAerobie")?.takeIf { it in 0.0..5.0 },
            gps = (o["gps"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull,
            allureMoyS = o.entier("allureMoyS")?.takeIf { it > 0 },
            apercu = liste(o["apercu"]).take(64).mapNotNull(::point),
            meilleurs = meilleurs,
            zonesS = if (zones.size == 5 && zones.all { it != null }) zones.filterNotNull() else emptyList(),
            zonesMax = o.entier("zonesMax")?.takeIf { it in 100..240 },
            meteo = (o["meteo"] as? JsonObject)?.let { Meteo(it.reel("temp"), it.texte("condition")?.take(60), it.reel("vent"), it.reel("pluie")) },
            nom = Categorie.nettoyerNom(o.texte("nom")?.take(400)),
            categorie = Categorie.de(o.texte("categorie")) ?: Categorie.deSport(sport),
            activite = o.texte("activite")?.takeIf { Activites.CLE.matches(it) },
            nomProfil = Wire.nomProfil(o.texte("nomProfil")?.take(400)),
        )
    }

    /** La réponse de `POST montre/seance/<id>/nom` : le nom et la catégorie obtenus ; null si elle est illisible. */
    fun etiquette(s: String): Pair<String?, Categorie>? {
        val o = objet(s) ?: return null
        val c = Categorie.de(o.texte("categorie")) ?: return null
        return Categorie.nettoyerNom(o.texte("nom")?.take(400)) to c
    }

    private fun valeurRecord(e: JsonElement?): ValeurRecord? {
        val x = e as? JsonObject ?: return null
        val v = x.reel("valeur") ?: return null
        return ValeurRecord(v, x.texte("seance")?.takeIf { ClientMontre.ID.matches(it) })
    }

    private fun record(o: JsonObject?): Record? {
        o ?: return null
        val sport = o.texte("sport")?.takeIf { it in SPORTS } ?: return null
        val temps = (o["temps"] as? JsonObject)?.let { t -> DISTANCES.mapNotNull { d -> valeurRecord(t[d.toString()])?.let { d to it } }.toMap() }.orEmpty()
        return Record(sport, valeurRecord(o["distanceM"]), valeurRecord(o["dureeS"]), valeurRecord(o["dPlus"]), temps)
    }

    private fun passage(e: JsonElement?): Passage? {
        val x = e as? JsonObject ?: return null
        val s = x.texte("seance")?.takeIf { ClientMontre.ID.matches(it) } ?: return null
        val t = x.entier("tempsS")?.takeIf { it >= 0 } ?: return null
        return Passage(s, t, x.long("de"), x.long("a"))
    }

    private fun portion(o: JsonObject?): Portion? {
        o ?: return null
        val id = o.texte("id")?.take(100) ?: return null
        val passages = liste(o["passages"]).take(500).mapNotNull(::passage)
        return Portion(id, o.reel("longueurM"), point(o["debut"]), point(o["fin"]), passages, passage(o["meilleur"]))
    }

    private fun point(e: JsonElement?): PointGeo? {
        val a = e as? JsonArray ?: return null
        val la = (a.getOrNull(0) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
        val lo = (a.getOrNull(1) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
        return if (la == null || lo == null || la !in -90.0..90.0 || lo !in -180.0..180.0) null else PointGeo(la, lo)
    }

    /** Les distances des meilleurs temps et des records, en mètres. */
    val DISTANCES = listOf(1000, 5000, 10000)

    private val DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    private fun objet(s: String): JsonObject? =
        if (s.length > MAX_OCTETS) null else try { Json.parseToJsonElement(s) as? JsonObject } catch (_: Exception) { null }

    private fun liste(e: JsonElement?): List<JsonElement> = (e as? JsonArray) ?: emptyList()

    private fun JsonObject.nombre(k: String): JsonPrimitive? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }
    private fun JsonObject.long(k: String): Long? = nombre(k)?.longOrNull ?: nombre(k)?.doubleOrNull?.takeIf { it.isFinite() }?.toLong()
    private fun JsonObject.entier(k: String): Int? = long(k)?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
    private fun JsonObject.reel(k: String): Double? = nombre(k)?.doubleOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.texte(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.date(k: String): String? = texte(k)?.takeIf { DATE.matches(it) && runCatching { LocalDate.parse(it) }.isSuccess }
}
