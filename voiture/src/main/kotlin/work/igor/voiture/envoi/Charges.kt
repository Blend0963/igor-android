package work.igor.voiture.envoi

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.voiture.Defauts
import work.igor.voiture.Effacement
import work.igor.voiture.EtatLiaison
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Trajet
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

/*
 * Ce que l'autoradio envoie au site d'Igor (plan 7, § 1.2). Le site relaie ces charges à la maison telles quelles
 * (sans `v`, avec `ts` = `at`) : les blocs `pids`, `diag` et `trip` sont ceux d'obd2mqtt (`WebhookPayload`), champ
 * pour champ, écrits à la main pour que les nombres gardent la même forme (« 850 », « 12.5 »).
 * Les bornes du site sont appliquées ici, avant l'envoi : rien ne part qui serait refusé pour sa forme.
 */

/** Ce qui ne doit pas se perdre : un élément de la file (`POST /site/app/voiture/file`). */
data class Element(val id: String, val sorte: Sorte, val a: Long, val heureDouteuse: Boolean, val donnees: JsonObject)

enum class Sorte(val mot: String) {
    Trajet("trajet"), Defauts("defauts"), Effacement("effacement"), Geste("geste"),
    /** Le kilométrage recalé sur l'autoradio (`{km}`), que le site règle dans Home Assistant. */
    Kilometrage("kilometrage"),
    /** Le plein saisi sur l'autoradio (`{litres, prix_litre?, km}`), que le site donne au script de la maison (croquis 147). */
    Plein("plein");

    companion object { fun de(mot: String?): Sorte? = entries.firstOrNull { it.mot == mot } }
}

/** Les gestes du carnet (liste fermée du contrat). « Reprendre » est la reprise d'un trajet : le carnet ne le propose pas. */
enum class Geste(val mot: String) {
    Plein("plein"), Vidange("vidange"), FiltreGasoil("filtre-gasoil"), FiltreAir("filtre-air"),
    Distribution("distribution"), Controle("controle"), Reprendre("reprendre");

    companion object { fun de(mot: String?): Geste? = entries.firstOrNull { it.mot == mot } }
}

/** L'heure de l'autoradio peut être fausse (hors ligne, pile vide) : on le dit au site au lieu de le cacher. */
object Heures {
    /** Avant le 1er décembre 2025, l'horloge n'a pas été mise à l'heure. */
    const val PLANCHER = 1_764_547_200_000L
    private const val ECART_MAX = 10 * 60_000L

    /** [heureDuSite] : l'heure du site au même instant, quand on la connaît (le `at` d'un carnet tout juste reçu). */
    fun douteuse(a: Long, heureDuSite: Long? = null): Boolean =
        a < PLANCHER || (heureDuSite != null && kotlin.math.abs(a - heureDuSite) > ECART_MAX)
}

object Charges {
    /** Le plafond du site pour un corps (12 Ko). */
    const val CORPS_MAX = 12 * 1024
    const val MESURES_MAX = 96
    const val CODES_MAX = 40
    const val MONITEURS_MAX = 20
    private const val VALEUR_MAX = 1e7
    private val CODE = Regex("^[PCBU][0-9A-F]{4}$")
    private val ID = Regex("^[0-9a-f]{32}$")

    /** (longueur des descriptions, longueur des noms de moniteurs) : on raccourcit jusqu'à tenir dans 12 Ko. */
    private val NIVEAUX = listOf(200 to 80, 80 to 80, 30 to 40, 0 to 20, 0 to 0)

    /**
     * Le direct (`POST /site/app/voiture/mesures`) : tout l'état d'un coup, donc une demande perdue est remplacée par
     * la suivante. Hors lecture, `available:false` et aucune mesure (les capteurs passent « indisponible » à la
     * maison) ; les défauts et le trajet restent joints, comme dans obd2mqtt.
     */
    fun mesures(etat: EtatVoiture, appareil: String, a: Long): ByteArray {
        val disponible = etat.liaison == EtatLiaison.Lecture
        val tete = buildString {
            append("{\"v\":1,\"at\":").append(a)
            append(",\"available\":").append(disponible)
            append(",\"device\":").append(texte(nomAppareil(appareil)))
            append(",\"pids\":{")
            if (disponible) {
                etat.mesures.entries
                    .filter { it.key in 0..0xFFFF && it.value.valeur.isFinite() && kotlin.math.abs(it.value.valeur) <= VALEUR_MAX }
                    .sortedBy { it.key }.take(MESURES_MAX)
                    .joinTo(this, ",") { (pid, m) -> "\"${pidHex(pid)}\":${nombre(m.valeur)}" }
            }
            append("}")
        }
        val trajet = (etat.trajet ?: etat.dernierTrajet)?.let { ",\"trip\":" + trajet(it) } ?: ""
        for ((description, nom) in NIVEAUX) {
            val diag = etat.defauts?.let { ",\"diag\":" + defauts(it, description, nom) } ?: ""
            val corps = (tete + diag + trajet + "}").toByteArray()
            if (corps.size <= CORPS_MAX) return corps
        }
        return (tete + trajet + "}").toByteArray()
    }

    /** Le corps d'un élément de la file ; c'est aussi sous cette forme qu'il est gardé sur l'appareil. */
    fun element(e: Element): ByteArray = buildString {
        append("{\"v\":1,\"id\":").append(texte(e.id))
        append(",\"kind\":\"").append(e.sorte.mot).append("\"")
        append(",\"at\":").append(e.a)
        append(",\"heure_douteuse\":").append(e.heureDouteuse)
        append(",\"data\":").append(e.donnees.toString())
        append("}")
    }.toByteArray()

    /** Relit un élément gardé ; null s'il est abîmé (il est alors oublié, jamais envoyé tel quel). */
    fun lisElement(json: String): Element? = try {
        val o = Json.parseToJsonElement(json) as? JsonObject
        val id = (o?.get("id") as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { ID.matches(it) }
        val sorte = Sorte.de((o?.get("kind") as? JsonPrimitive)?.takeIf { it.isString }?.content)
        val a = (o?.get("at") as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
        val donnees = o?.get("data") as? JsonObject
        if (id == null || sorte == null || a == null || a < 0 || donnees == null) null
        else Element(id, sorte, a, (o["heure_douteuse"] as? JsonPrimitive)?.booleanOrNull ?: false, donnees)
    } catch (_: Exception) { null }

    /**
     * Le trajet en cours (ou le dernier fini), cumulé : le « trip » d'obd2mqtt, mêmes champs, mêmes arrondis.
     * Un nombre illisible vaut `null`.
     */
    fun trajet(t: Trajet): String {
        fun n(valeur: Double?, decimales: Int) =
            valeur?.takeIf { it.isFinite() }?.let { nombre("%.${decimales}f".format(Locale.ROOT, it).toDouble()) } ?: "null"
        return buildString {
            append("{\"id\":${t.id},\"active\":${t.active}")
            append(",\"start\":${t.startMs},\"end\":${t.endMs}")
            append(",\"distance_km\":${n(t.distanceKm, 2)}")
            append(",\"duration_min\":${n(t.durationSeconds / 60, 1)}")
            append(",\"driving_min\":${n(t.drivingSeconds / 60, 1)}")
            append(",\"idle_min\":${n(t.idleSeconds / 60, 1)}")
            append(",\"engine_min\":${n(t.engineSeconds / 60, 1)}")
            append(",\"paused\":${t.paused}")
            append(",\"avg_kmh\":${n(t.averageSpeedKmh, 1)}")
            append(",\"max_kmh\":${n(t.maxSpeedKmh, 0)}")
            append(",\"max_rpm\":${n(t.maxRpm, 0)}")
            append(",\"max_coolant\":${n(t.maxCoolantC, 0)}")
            append(",\"fuel_l\":${n(t.fuelLitres, 2)}")
            append(",\"l100\":${n(t.litresPer100Km, 1)}")
            append(",\"fuel_lh\":${n(t.fuelRateLh, 2)}")
            append(",\"fuel_l100_now\":${n(t.fuelL100, 1)}")
            append(",\"eco_score\":${t.ecoScore}")
            append(",\"harsh_accel\":${t.harshAccelerations},\"harsh_brake\":${t.harshBrakings}")
            append(",\"over_rev\":${t.overRevs},\"cold_over_rev\":${t.coldOverRevs}")
            append(",\"crank_v\":${n(t.crankVoltage, 1)}")
            append(",\"t0_100\":${n(t.zeroTo100Seconds, 1)}")
            append(",\"t80_120\":${n(t.eightyTo120Seconds, 1)}")
            append("}")
        }
    }

    /** Les défauts : le « diag » d'obd2mqtt. Les codes mal formés ne partent pas ; les textes sont bornés. */
    fun defauts(d: Defauts, descriptionMax: Int = 200, nomMax: Int = 80): String = buildString {
        fun codes(liste: List<work.igor.voiture.CodeDefaut>) = liste.filter { CODE.matches(it.code) }.take(CODES_MAX)
            .joinToString(",", "[", "]") { "{\"code\":${texte(it.code)},\"description\":${texte(coupe(it.description, descriptionMax))}}" }
        val moniteurs = if (nomMax > 0) d.moniteurs.take(MONITEURS_MAX) else emptyList()
        append("{\"mil\":${d.voyant ?: "null"}")
        append(",\"codes\":").append(codes(d.codes))
        append(",\"pending\":").append(codes(d.enAttente))
        append(",\"incomplete_monitors\":[")
        moniteurs.filterNot { it.complet }.joinTo(this, ",") { texte(coupe(it.nom, nomMax)) }
        append("],\"monitors\":[")
        moniteurs.joinTo(this, ",") { "{\"name\":${texte(coupe(it.nom, nomMax))},\"complete\":${it.complet}}" }
        append("],\"ts\":${d.a.coerceAtLeast(0)}")
        d.effacement?.let {
            append(",\"last_clear\":{\"success\":${it.reussi},\"message\":${texte(coupe(it.message, 200))},\"ts\":${it.a.coerceAtLeast(0)}}")
        }
        append("}")
    }

    /** Le nom de la voiture tel que le site l'accepte : 1 à 40 caractères, sans caractère de commande. */
    fun nomAppareil(nom: String): String = coupe(coupe(nom, Int.MAX_VALUE).trim(), 40).trim().ifEmpty { "Voiture" }

    /** « 850 », « 12.5 » : la forme d'obd2mqtt. */
    internal fun nombre(v: Double): String = v.toBigDecimal().stripTrailingZeros().toPlainString()

    internal fun pidHex(pid: Int): String = pid.toString(16).padStart(2, '0').uppercase()

    /** Sans caractère de commande, [max] caractères au plus (comptés comme le site : par point de code). */
    internal fun coupe(s: String, max: Int): String {
        val propre = s.filterNot { it.code < 0x20 || it.code in 0x7F..0x9F }
        if (propre.codePointCount(0, propre.length) <= max) return propre
        return propre.substring(0, propre.offsetByCodePoints(0, max))
    }

    internal fun texte(s: String): String = buildString(s.length + 2) {
        append('"')
        for (c in s) when {
            c == '"' -> append("\\\"")
            c == '\\' -> append("\\\\")
            c.code < 0x20 -> append("\\u%04x".format(c.code))
            else -> append(c)
        }
        append('"')
    }

    internal fun objet(json: String): JsonObject = Json.parseToJsonElement(json) as JsonObject
}

/** Fabrique les éléments de la file, bornes appliquées. Un même fait donne le même identifiant : remis deux fois, il n'est fait qu'une fois. */
object Elements {
    private val hasard = SecureRandom()

    /** Un trajet fini (le site exige `active:false`) : null s'il roule encore. */
    fun trajet(t: Trajet, appareil: String, a: Long, douteuse: Boolean = Heures.douteuse(a)): Element? {
        if (t.active || t.id <= 0) return null
        val nom = Charges.nomAppareil(appareil)
        return Element(empreinte("trajet", nom, t.id), Sorte.Trajet, a, douteuse,
            Charges.objet("{\"device\":${Charges.texte(nom)},\"trip\":${Charges.trajet(t)}}"))
    }

    /** Les défauts lus, pour que la maison les garde même si le direct n'est pas passé. */
    fun defauts(d: Defauts, appareil: String, a: Long, douteuse: Boolean = Heures.douteuse(a)): Element {
        val nom = Charges.nomAppareil(appareil)
        return Element(empreinte("defauts", nom, d.a), Sorte.Defauts, a, douteuse, diag(nom, d))
    }

    /**
     * Le compte rendu d'un effacement, réussi ou refusé (moteur en marche). [d] : les défauts relus, s'il y en a ; le
     * compte rendu part avec eux. Sans eux, aucun relevé vide n'est inventé (il dirait « 0 code », ce qui n'a pas été
     * lu) : seul l'appareil part, et le site note l'effacement sans rien envoyer à la maison.
     */
    fun effacement(d: Defauts?, e: Effacement, appareil: String, a: Long, douteuse: Boolean = Heures.douteuse(a)): Element {
        val nom = Charges.nomAppareil(appareil)
        val donnees = if (d != null) diag(nom, d.copy(effacement = e)) else Charges.objet("{\"device\":${Charges.texte(nom)}}")
        return Element(empreinte("effacement", nom, e.a), Sorte.Effacement, a, douteuse, donnees)
    }

    /** Un geste du carnet (« plein fait », « vidange faite », « reprendre le trajet »). Chaque appui est un élément à lui. */
    fun geste(g: Geste, a: Long, douteuse: Boolean = Heures.douteuse(a), id: String = nouvelId()): Element =
        Element(id, Sorte.Geste, a, douteuse, Charges.objet("{\"geste\":\"${g.mot}\"}"))

    /** Le plus grand kilométrage que le site accepte. */
    const val KM_MAX = 2_000_000

    /** Le kilométrage saisi pour recaler celui de la maison : `{km}`, de 0 à [KM_MAX] ; null au-delà. */
    fun kilometrage(km: Int, a: Long, douteuse: Boolean = Heures.douteuse(a), id: String = nouvelId()): Element? =
        if (km !in 0..KM_MAX) null else Element(id, Sorte.Kilometrage, a, douteuse, Charges.objet("{\"km\":$km}"))

    /**
     * Le plein saisi : `{litres: 0,1..100, prix_litre?: 0..4, km: 0..999 999}` (les bornes du script de la maison) ;
     * null hors bornes. Les litres au centième, le prix au millième.
     */
    fun plein(litres: Double, prixLitre: Double?, km: Int, a: Long, douteuse: Boolean = Heures.douteuse(a), id: String = nouvelId()): Element? {
        if (!litres.isFinite() || litres < 0.1 || litres > 100 || km !in 0..999_999) return null
        if (prixLitre != null && (!prixLitre.isFinite() || prixLitre < 0 || prixLitre > 4)) return null
        val l = "%.2f".format(Locale.ROOT, litres).toDouble()
        val prix = prixLitre?.let { ",\"prix_litre\":" + "%.3f".format(Locale.ROOT, it).toDouble() }.orEmpty()
        return Element(id, Sorte.Plein, a, douteuse, Charges.objet("{\"litres\":$l$prix,\"km\":$km}"))
    }

    fun nouvelId(): String = ByteArray(16).also { hasard.nextBytes(it) }.joinToString("") { "%02x".format(it) }

    private fun diag(nom: String, d: Defauts): JsonObject {
        var json = ""
        for ((description, moniteur) in listOf(200 to 80, 80 to 80, 30 to 40, 0 to 20, 0 to 0)) {
            json = "{\"device\":${Charges.texte(nom)},\"diag\":${Charges.defauts(d, description, moniteur)}}"
            // 200 octets de marge pour l'enveloppe (v, id, kind, at, heure_douteuse).
            if (json.toByteArray().size <= Charges.CORPS_MAX - 200) break
        }
        return Charges.objet(json)
    }

    private fun empreinte(sorte: String, appareil: String, n: Long): String =
        MessageDigest.getInstance("SHA-256").digest("$sorte\n$appareil\n$n".toByteArray()).take(16).joinToString("") { "%02x".format(it) }
}
