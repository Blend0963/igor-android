package work.igor.connect.contrat

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Le passage en JSON du contrat : `{"v":1,"type":"…",…}`. Les lectures ne lèvent jamais : une version plus récente, un
 * type inconnu ou une forme fausse rendent null. Les textes trop longs sont tronqués ; un flux boiteux (colonnes de
 * longueurs différentes, trop de points) rend la séance illisible (null).
 */
object Wire {
    const val TITRE_MAX = 200
    const val TEXTE_MAX = 1_000
    const val APP_MAX = 100
    const val REPONSES_MAX = 8
    const val REPONSE_MAX = 60

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        classDiscriminator = "type"
    }

    fun encode(m: DeConnect): String = avecVersion(json.encodeToJsonElement(DeConnect.serializer(), m).jsonObject)
    fun encode(m: VersConnect): String = avecVersion(json.encodeToJsonElement(VersConnect.serializer(), m).jsonObject)
    fun encode(f: Fichier): String = avecType("fichier", json.encodeToJsonElement(Fichier.serializer(), f).jsonObject)
    fun encode(j: Jour): String = avecType("jour", json.encodeToJsonElement(Jour.serializer(), j).jsonObject)
    fun encode(n: Nuit): String = avecType("nuit", json.encodeToJsonElement(Nuit.serializer(), n).jsonObject)
    fun encode(s: Seance): String = avecType("seance", json.encodeToJsonElement(Seance.serializer(), s).jsonObject)

    fun decodeDeConnect(s: String): DeConnect? = lis(s, null, DeConnect.serializer())?.let(::borneDe)
    fun decodeVersConnect(s: String): VersConnect? = lis(s, null, VersConnect.serializer())?.let(::borne)
    fun decodeFichier(s: String): Fichier? = lis(s, "fichier", Fichier.serializer())
    fun decodeJour(s: String): Jour? = lis(s, "jour", Jour.serializer())?.takeIf { it.points.size <= Jour.MAX_POINTS }?.let(::borneJour)
    fun decodeNuit(s: String): Nuit? = lis(s, "nuit", Nuit.serializer())
    fun decodeSeance(s: String): Seance? = lis(s, "seance", Seance.serializer())
        ?.takeIf { it.flux.valide() }
        ?.let { if (it.sport in SPORTS) it else it.copy(sport = "autre") }
        ?.let(::borneSeance)

    /** Le nom du profil de la montre : sans contrôle ni invisible, [Seance.NOM_PROFIL_MAX] caractères au plus, null si vide. */
    fun nomProfil(nom: String?): String? {
        if (nom == null) return null
        val n = nom.replace(Regex("[\\r\\n\\t]"), " ").replace(INVISIBLES, "").replace(Regex("\\s+"), " ").trim()
        val cp = n.codePoints().limit(Seance.NOM_PROFIL_MAX.toLong()).toArray()
        return String(cp, 0, cp.size).trim().ifEmpty { null }
    }

    /** Les champs facultatifs d'une séance : une clé de type mal formée et des numéros FIT hors bornes sont oubliés. */
    private fun borneSeance(s: Seance) = s.copy(
        activite = s.activite?.takeIf { Activites.CLE.matches(it) },
        sportFit = s.sportFit?.takeIf { it in 0..255 },
        sousSportFit = s.sousSportFit?.takeIf { it in 0..255 },
        nomProfil = nomProfil(s.nomProfil),
    )

    /** Les détections d'un jour : bornées en nombre, une détection impossible (durée, clé, heure) est sautée. */
    private fun borneJour(j: Jour) = j.copy(
        detections = j.detections.filter {
            it.debut in 0L..T_MAX && it.dureeS in 1..Detection.DUREE_MAX_S && Activites.CLE.matches(it.type)
        }.take(Jour.MAX_DETECTIONS),
    )

    private fun avecVersion(o: JsonObject): String = JsonObject(mapOf("v" to JsonPrimitive(VERSION)) + o).toString()

    private fun avecType(type: String, o: JsonObject): String = buildJsonObject {
        put("v", JsonPrimitive(VERSION))
        put("type", JsonPrimitive(type))
        o.forEach { (k, v) -> put(k, v) }
    }.toString()

    /** [type] : le type attendu pour une donnée (sa classe n'est pas polymorphe) ; null pour les messages. */
    private fun <T> lis(s: String, type: String?, serializer: KSerializer<T>): T? = try {
        val o = json.parseToJsonElement(s) as? JsonObject
        val v = (o?.get("v") as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        if (o == null || v != VERSION) null
        else if (type != null) {
            if ((o["type"] as? JsonPrimitive)?.content != type) null
            else json.decodeFromJsonElement(serializer, JsonObject(o - "v" - "type"))
        } else json.decodeFromJsonElement(serializer, JsonObject(o - "v"))
    } catch (_: Exception) {
        null
    }

    /** Une heure plausible (jusqu'en 2100), en ms : (t / 1000) tient dans un Int pour le FIT. */
    private const val T_MAX = 4_102_444_800_000L

    /** Une heure de météo aux valeurs physiques : températures de -90 à 60 °C, vent jusqu'à 500 km/h. */
    private fun borneTemps(x: Temps) = x.copy(
        t = x.t.coerceIn(0L, T_MAX),
        temp = x.temp.coerceIn(-90.0, 60.0),
        ressentie = x.ressentie?.coerceIn(-90.0, 60.0),
        ventKmh = x.ventKmh?.coerceIn(0.0, 500.0),
        ventDir = x.ventDir?.coerceIn(0, 360),
        humidite = x.humidite?.coerceIn(0, 100),
        pluieProba = x.pluieProba?.coerceIn(0, 100),
    )

    private val UUID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
    private val INVISIBLES = Regex("[\\p{Cc}\\p{Cf}\\u2028\\u2029]")

    /** Le nom d'un parcours pour la montre : sans contrôle ni invisible, 15 caractères au plus, « Parcours » si vide. */
    fun nomParcours(nom: String): String {
        val n = nom.replace(INVISIBLES, "").replace(Regex("\\s+"), " ").trim()
        val cp = n.codePoints().limit(EnvoyerParcours.NOM_MAX.toLong()).toArray()
        return String(cp, 0, cp.size).trim().ifEmpty { "Parcours" }
    }

    private fun borneDe(m: DeConnect): DeConnect? = when (m) {
        is ParcoursEtat -> if (!UUID.matches(m.id)) null else m.copy(
            pourcent = m.pourcent.coerceIn(0, 100),
            raison = m.raison?.let { if (it in RaisonParcours.TOUTES) it else RaisonParcours.INVALIDE },
        )
        is ImportEtat -> if (!UUID.matches(m.id)) null
            else m.copy(raison = m.raison?.let { if (it in RaisonImport.TOUTES) it else RaisonImport.INVALIDE })
        is EnvoiMontreEtat -> BornesMontreFin.borneDe(m)
        else -> m
    }

    private fun borne(m: VersConnect): VersConnect? = when (m) {
        is EnvoyerParcours -> if (!UUID.matches(m.id) || m.points !in 2..EnvoyerParcours.POINTS_MAX) null
            else m.copy(nom = nomParcours(m.nom))
        // Le nom, le type et la taille sont vérifiés par Connect, qui répond alors par un refus (ImportEtat).
        is ImporterFit -> if (!UUID.matches(m.id)) null else m
        is Notifier -> m.copy(
            app = m.app.take(APP_MAX),
            titre = m.titre.take(TITRE_MAX),
            texte = m.texte.take(TEXTE_MAX),
            reponses = m.reponses.take(REPONSES_MAX).map { it.take(REPONSE_MAX) },
        )
        is Meteo -> m.copy(
            lieu = m.lieu.take(TITRE_MAX),
            t = m.t.coerceIn(0L, T_MAX),
            maintenant = borneTemps(m.maintenant),
            heures = m.heures.take(Meteo.HEURES_MAX).map(::borneTemps),
            jours = m.jours.take(Meteo.JOURS_MAX).map { j ->
                j.copy(min = j.min.coerceIn(-90.0, 60.0), max = j.max.coerceIn(-90.0, 60.0), pluieProba = j.pluieProba?.coerceIn(0, 100))
            },
        )
        is Musique -> m.copy(
            titre = m.titre?.take(TITRE_MAX),
            artiste = m.artiste?.take(TITRE_MAX),
            album = m.album?.take(TITRE_MAX),
            dureeS = m.dureeS?.coerceIn(0, 86_400),
            positionS = m.positionS?.coerceIn(0, 86_400),
            volume = m.volume?.coerceIn(0, 100),
        )
        is EnvoyerPoints, is ChercherMontre, is EnvoyerAlarmes, is AgendaMontre, is PositionTelephone -> BornesMontreFin.borne(m)
        else -> m
    }
}
