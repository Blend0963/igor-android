package work.igor.commun.meteo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.meteo.LectureMeteo.entier
import work.igor.commun.meteo.LectureMeteo.instant
import work.igor.commun.meteo.LectureMeteo.nombre
import work.igor.commun.meteo.LectureMeteo.texte

/*
 * Les « moments » du widget vivant (conception « météo et widgets », § 4.3) : l'événement `moment` du flux et
 * `GET /site/app/moment` portent le même objet `{v: 1, a, liste: [...] ≤ 5}`. Lu strictement : version 1, instant, liste
 * présents ; un moment illisible (niveau inconnu, sans phrase…) est écarté ; textes nettoyés et coupés aux bornes du
 * contrat ; une action dont `ouvre` n'est pas permis est écartée. Pur.
 *
 * Version 2 (conception « widget vivant v2 », contrat figé) : `meteo` (la météo du téléphone, calculée par le site) et
 * `cases` (4 places au plus, une case large en prend deux) s'ajoutent. Une valeur hors bornes devient nulle, une case illisible est écartée ;
 * un paquet v1 reste lu, sans météo ni cases (même si elles y sont).
 */

enum class NiveauMoment(val cle: String) {
    SECURITE("securite"), ALERTE("alerte"), SAVOIR("savoir"), LOISIRS("loisirs"), JOURNEE("journee");
    companion object { fun de(s: String?) = entries.firstOrNull { it.cle == s } }
}

/** Ce qu'ouvre un bouton du widget vivant : rien d'autre que des pages (aucun appel de service depuis le widget). */
sealed interface OuvreMoment {
    val texte: String
    data object Meteo : OuvreMoment { override val texte = "meteo" }
    data object Agenda : OuvreMoment { override val texte = "agenda" }
    data object Conversation : OuvreMoment { override val texte = "conversation" }
    data object Demander : OuvreMoment { override val texte = "demander" }
    data class Tableau(val nom: String) : OuvreMoment { override val texte get() = "tableau/$nom" }

    companion object {
        private val TABLEAU = Regex("^tableau/([a-z0-9-]{1,60})$")
        fun lis(s: String?): OuvreMoment? = when (s) {
            null -> null
            "meteo" -> Meteo
            "agenda" -> Agenda
            "conversation" -> Conversation
            "demander" -> Demander
            else -> TABLEAU.matchEntire(s)?.let { Tableau(it.groupValues[1]) }
        }
    }
}

data class ActionMoment(val label: String, val ouvre: OuvreMoment)

data class Moment(
    val id: String, val niveau: NiveauMoment, val sujet: String, val phrase: String,
    /** Une sous-chaîne de [phrase] à colorer, ou null. */
    val mot: String?, val source: String, val depuis: Long, val actions: List<ActionMoment>,
)

/** Où est calculée la météo du paquet v2 : la position grossière du téléphone, sinon la maison. */
enum class LieuMeteoMoment(val cle: String) {
    ICI("ici"), MAISON("maison");
    companion object { fun de(s: String?) = entries.firstOrNull { it.cle == s } }
}

/** Une heure de la bande météo : l'heure (0..23), la température, la pluie (mm), le ciel (code WMO, null si inconnu) et le jour. */
data class HeureMoment(val h: Int, val t: Double, val pluie: Double, val code: Int? = null, val jour: Boolean = true)

/** La vigilance de la bande (jaune, orange ou rouge ; la verte n'est pas une vigilance). */
data class VigilanceMoment(val couleur: CouleurVigilance, val texte: String)

data class MeteoMoment(
    val t: Double?, val condition: String?, val lieu: LieuMeteoMoment, val heures: List<HeureMoment>,
    val vent: Double?, val vigilance: VigilanceMoment?,
)

enum class TypeCase(val cle: String) {
    RDV("rdv"), MEDIA("media"), JAUGE("jauge"), MAISON("maison"), APPAREIL("appareil"), PILES("piles"),
    MESSAGES("messages"), BATTERIE("batterie"), VIGILANCE("vigilance");
    companion object { fun de(s: String?) = entries.firstOrNull { it.cle == s } }
}

enum class TonCase(val cle: String) {
    CALME("calme"), LOISIRS("loisirs"), SAVOIR("savoir"), ALERTE("alerte");
    companion object { fun de(s: String?) = entries.firstOrNull { it.cle == s } }
}

/** La jauge d'un capteur en écart : sa valeur, son normal, son unité, ses bornes (min < max) et une petite courbe. */
data class JaugeCase(val valeur: Double, val normal: Double, val unite: String, val min: Double, val max: Double, val courbe: List<Double>)

data class CaseMoment(
    val id: String, val type: TypeCase, val ton: TonCase, val titre: String, val texte: String, val large: Boolean,
    val apparu: Long, val ouvre: OuvreMoment?, val jauge: JaugeCase? = null, val avancement: Double? = null,
)

/** [v] : la version lue (1 ou 2) ; [meteo] et [cases] n'existent qu'en v2. */
data class MomentListe(val a: Long, val liste: List<Moment>, val meteo: MeteoMoment? = null, val cases: List<CaseMoment> = emptyList(), val v: Int = 1)

object Moments {
    const val MAX = 5
    const val PHRASE_MAX = 90
    const val SOURCE_MAX = 40
    const val LABEL_MAX = 24
    private val SUJET = Regex("^[\\p{L}\\p{N}_-]{1,20}$")
    private val SUJETS_LOISIRS = setOf("loisirs", "homelab")

    fun lis(s: String): MomentListe? = LectureMeteo.objet(s)?.let(::lis)

    const val CASES_MAX = 4
    const val HEURES_MAX = 12
    const val CONDITION_MAX = 30
    const val VIGILANCE_MAX = 60
    const val ID_CASE_MAX = 40
    const val TITRE_CASE_MAX = 24
    const val TEXTE_CASE_MAX = 40
    const val UNITE_MAX = 6
    const val COURBE_MAX = 12

    fun lis(o: JsonObject): MomentListe? {
        val v = o.entier("v")?.toInt()?.takeIf { it == 1 || it == 2 } ?: return null
        val a = o.instant("a") ?: return null
        val l = o["liste"] as? JsonArray ?: return null
        val liste = l.asSequence().mapNotNull { (it as? JsonObject)?.let(::moment) }.take(MAX).toList()
        if (v == 1) return MomentListe(a, liste)
        return MomentListe(a, liste, (o["meteo"] as? JsonObject)?.let(::meteo), cases(o["cases"] as? JsonArray), 2)
    }

    private fun meteo(o: JsonObject): MeteoMoment? {
        val lieu = LieuMeteoMoment.de(o.texte("lieu", 6)) ?: return null
        val heures = (o["heures"] as? JsonArray).orEmpty().asSequence().mapNotNull { e ->
            val h = e as? JsonObject ?: return@mapNotNull null
            val heure = h.entierStrict("h")?.takeIf { it in 0..23 } ?: return@mapNotNull null
            val t = h.nombre("t", -90.0, 60.0) ?: return@mapNotNull null
            val pluie = h.nombre("pluie", 0.0, 500.0) ?: return@mapNotNull null
            val jour = (h["jour"] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull() ?: true
            HeureMoment(heure, t, pluie, h.entierStrict("code")?.takeIf { it in 0..99 }, jour)
        }.take(HEURES_MAX).toList()
        val vigilance = (o["vigilance"] as? JsonObject)?.let { g ->
            val c = CouleurVigilance.de(g.texte("couleur", 6))?.takeIf { it != CouleurVigilance.VERTE } ?: return@let null
            VigilanceMoment(c, g.texte("texte", VIGILANCE_MAX)?.takeIf { it.isNotEmpty() } ?: return@let null)
        }
        return MeteoMoment(o.nombre("t", -90.0, 60.0), o.texte("condition", CONDITION_MAX)?.takeIf { it.isNotEmpty() }, lieu, heures,
            o.nombre("vent", 0.0, 500.0), vigilance)
    }

    /** Quatre places au plus : une case large en prend deux (une seule large ; une seconde redevient petite). */
    private fun cases(a: JsonArray?): List<CaseMoment> {
        val vus = HashSet<String>()
        var large = false
        var places = 0
        val sortie = mutableListOf<CaseMoment>()
        for (c0 in a.orEmpty().asSequence().mapNotNull { (it as? JsonObject)?.let(::case) }.filter { vus.add(it.id) }.take(16)) {
            val c = if (c0.large && large) c0.copy(large = false) else c0
            val p = if (c.large) 2 else 1
            if (places + p > CASES_MAX) continue
            if (c.large) large = true
            places += p
            sortie += c
        }
        return sortie
    }

    private fun case(o: JsonObject): CaseMoment? {
        val id = o.texte("id", ID_CASE_MAX)?.takeIf { it.isNotEmpty() } ?: return null
        val type = TypeCase.de(o.texte("type", 12)) ?: return null
        val ton = TonCase.de(o.texte("ton", 10)) ?: return null
        val titre = o.texte("titre", TITRE_CASE_MAX)?.takeIf { it.isNotEmpty() } ?: return null
        // `ouvre` d'une case : l'agenda, la météo ou la conversation (contrat livré) ; « tableau/… » n'est pas suivi.
        val ouvre = OuvreMoment.lis(o.texte("ouvre", 80))?.takeIf { it in OUVRE_CASE }
        val large = (o["large"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: false
        return CaseMoment(id, type, ton, titre, o.texte("texte", TEXTE_CASE_MAX) ?: "", large, o.instant("apparu") ?: 0, ouvre,
            // La jauge n'appartient qu'à une case « jauge », l'avancement qu'à une case « media ».
            if (type == TypeCase.JAUGE) (o["jauge"] as? JsonObject)?.let(::jauge) else null,
            if (type == TypeCase.MEDIA) o.nombre("avancement", 0.0, 1.0) else null)
    }

    private val OUVRE_CASE: Set<OuvreMoment> = setOf(OuvreMoment.Agenda, OuvreMoment.Meteo, OuvreMoment.Conversation)

    private fun jauge(o: JsonObject): JaugeCase? {
        val min = o.nombre("min", -1e9, 1e9) ?: return null
        val max = o.nombre("max", -1e9, 1e9)?.takeIf { it > min } ?: return null
        val valeur = o.nombre("valeur", -1e9, 1e9) ?: return null
        val normal = o.nombre("normal", -1e9, 1e9) ?: return null
        val courbe = (o["courbe"] as? JsonArray).orEmpty().mapNotNull { e ->
            (e as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() && it in -1e9..1e9 }
        }.take(COURBE_MAX)
        return JaugeCase(valeur, normal, o.texte("unite", UNITE_MAX) ?: "", min, max, courbe)
    }

    /** Un entier écrit sans partie décimale (7, pas 7.5 ni "7"). */
    private fun JsonObject.entierStrict(k: String): Int? = (get(k) as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toIntOrNull()

    private fun moment(o: JsonObject): Moment? {
        val id = o.texte("id", 80)?.takeIf { it.isNotEmpty() } ?: return null
        val niveau = NiveauMoment.de(o.texte("niveau", 10)) ?: return null
        val sujet = o.texte("sujet", 20)?.lowercase()?.takeIf { SUJET.matches(it) } ?: return null
        val phrase = o.texte("phrase", PHRASE_MAX)?.takeIf { it.isNotEmpty() } ?: return null
        val mot = o.texte("mot", PHRASE_MAX)?.takeIf { it.isNotEmpty() && phrase.contains(it) }
        val actions = (o["actions"] as? JsonArray).orEmpty().mapNotNull { e ->
            val a = e as? JsonObject ?: return@mapNotNull null
            val label = a.texte("label", LABEL_MAX)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            ActionMoment(label, OuvreMoment.lis(a.texte("ouvre", 80)) ?: return@mapNotNull null)
        }.take(2)
        return Moment(id, niveau, sujet, phrase, mot, o.texte("source", SOURCE_MAX) ?: "", o.instant("depuis") ?: 0, actions)
    }

    /** Le widget « Igor · loisirs et homelab » : les sujets `loisirs` et `homelab` seulement, dans l'ordre du site. */
    fun loisirsEtHomelab(l: MomentListe) = l.copy(liste = l.liste.filter { it.sujet in SUJETS_LOISIRS })

    /** L'objet réécrit (pour le cache des widgets), relu par [lis] à l'identique. */
    fun ecris(l: MomentListe): String = JsonObject(mapOf(
        "v" to JsonPrimitive(l.v), "a" to JsonPrimitive(l.a),
        "meteo" to (l.meteo?.let(::ecrisMeteo) ?: JsonNull),
        "cases" to JsonArray(l.cases.map(::ecrisCase)),
        "liste" to JsonArray(l.liste.map { m ->
            JsonObject(mapOf(
                "id" to JsonPrimitive(m.id), "niveau" to JsonPrimitive(m.niveau.cle), "sujet" to JsonPrimitive(m.sujet),
                "phrase" to JsonPrimitive(m.phrase), "mot" to (m.mot?.let(::JsonPrimitive) ?: JsonNull),
                "source" to JsonPrimitive(m.source), "depuis" to JsonPrimitive(m.depuis),
                "actions" to JsonArray(m.actions.map { a -> JsonObject(mapOf("label" to JsonPrimitive(a.label), "ouvre" to JsonPrimitive(a.ouvre.texte))) }),
            ))
        }),
    )).toString()

    private fun ecrisMeteo(m: MeteoMoment) = JsonObject(mapOf(
        "t" to (m.t?.let(::JsonPrimitive) ?: JsonNull), "condition" to (m.condition?.let(::JsonPrimitive) ?: JsonNull),
        "lieu" to JsonPrimitive(m.lieu.cle),
        "heures" to JsonArray(m.heures.map { JsonObject(mapOf("h" to JsonPrimitive(it.h), "t" to JsonPrimitive(it.t), "pluie" to JsonPrimitive(it.pluie),
            "code" to (it.code?.let(::JsonPrimitive) ?: JsonNull), "jour" to JsonPrimitive(it.jour))) }),
        "vent" to (m.vent?.let(::JsonPrimitive) ?: JsonNull),
        "vigilance" to (m.vigilance?.let { JsonObject(mapOf("couleur" to JsonPrimitive(it.couleur.cle), "texte" to JsonPrimitive(it.texte))) } ?: JsonNull),
    ))

    private fun ecrisCase(c: CaseMoment) = JsonObject(buildMap {
        put("id", JsonPrimitive(c.id)); put("type", JsonPrimitive(c.type.cle)); put("ton", JsonPrimitive(c.ton.cle))
        put("titre", JsonPrimitive(c.titre)); put("texte", JsonPrimitive(c.texte)); put("large", JsonPrimitive(c.large))
        put("apparu", JsonPrimitive(c.apparu)); put("ouvre", c.ouvre?.let { JsonPrimitive(it.texte) } ?: JsonNull)
        c.jauge?.let { j ->
            put("jauge", JsonObject(mapOf("valeur" to JsonPrimitive(j.valeur), "normal" to JsonPrimitive(j.normal), "unite" to JsonPrimitive(j.unite),
                "min" to JsonPrimitive(j.min), "max" to JsonPrimitive(j.max), "courbe" to JsonArray(j.courbe.map(::JsonPrimitive)))))
        }
        c.avancement?.let { put("avancement", JsonPrimitive(it)) }
    })
}
