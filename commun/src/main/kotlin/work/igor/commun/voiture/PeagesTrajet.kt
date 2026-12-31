package work.igor.commun.voiture

import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.add
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.explorer.GarePeage
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie

/*
 * Les péages d'un trajet, sans rien saisir (croquis 244). Avec ou sans guidage : le chemin roulé est donné à igor-geo
 * (`toll_trace`, HERE), qui rend les gares passées et leur prix ; une somme payée, lue dans la notification du badge, prend la
 * place de l'estimation. Pur et essayé sans Android, sauf [ClientDepenses].
 */

/** Un péage passé ; [paye] : la somme lue au badge, sinon une estimation ; [seul] : une somme du badge, sans gare connue. */
data class Peage(val nom: String?, val eur: Double, val a: Long, val paye: Boolean = false, val seul: Boolean = false)

object Peages {
    const val PRES_M = 400.0

    /** « Péage de Val-Songe » ; « Péage » sans nom. */
    fun titre(nom: String?): String {
        val n = nom?.trim().orEmpty()
        return when {
            n.isEmpty() || n.equals("péage", true) -> "Péage"
            n.startsWith("péage", true) || n.startsWith("gare", true) || n.startsWith("barrière", true) -> n.replaceFirstChar { it.uppercase() }
            n.startsWith("Les ") -> "Péage des ${n.drop(4)}"
            n.startsWith("Le ") -> "Péage du ${n.drop(3)}"
            n.first().lowercaseChar() in "aàâeéèêiîoôuûyh" -> "Péage d'$n"
            else -> "Péage de $n"
        }
    }

    fun total(l: List<Peage>): Double = Math.round(l.sumOf { it.eur } * 100) / 100.0

    /** Les gares rendues pour un chemin, à l'heure où la voiture y est passée ; une gare loin du chemin ne compte pas. */
    fun place(gares: List<GarePeage>, trace: List<PointGeo>, heures: List<Long>): List<Peage> {
        if (trace.isEmpty() || trace.size != heures.size) return emptyList()
        return gares.filter { it.eur > 0 }.mapNotNull { g ->
            val i = pres(g.position, trace) ?: return@mapNotNull null
            Peage(g.nom.trim().ifEmpty { null }, g.eur, heures[i])
        }.sortedBy { it.a }
    }

    /** L'indice du point le plus proche ; entre deux points écartés (la trace est allégée), la distance au segment compte. */
    private fun pres(p: PointGeo, trace: List<PointGeo>): Int? {
        var mieux = -1; var m = Double.MAX_VALUE
        val kx = Math.cos(Math.toRadians(p.lat)) * 111_320.0
        for (i in trace.indices) {
            val a = trace[maxOf(0, i - 1)]; val b = trace[i]
            val ax = (a.lon - p.lon) * kx; val ay = (a.lat - p.lat) * 111_320.0
            val bx = (b.lon - p.lon) * kx; val by = (b.lat - p.lat) * 111_320.0
            val dx = bx - ax; val dy = by - ay; val l2 = dx * dx + dy * dy
            val u = if (l2 == 0.0) 0.0 else (-(ax * dx + ay * dy) / l2).coerceIn(0.0, 1.0)
            val d = Math.hypot(ax + u * dx, ay + u * dy)
            if (d < m) { m = d; mieux = i }
        }
        return mieux.takeIf { it >= 0 && m <= PRES_M }
    }

    /** Une somme payée prend la place de l'estimation de sa gare (comme le site) ; aucune gare : elle s'ajoute. */
    fun avecPaiement(l: List<Peage>, eur: Double, a: Long): List<Peage> {
        val g = l.filter { !it.paye && a - it.a in -5 * 60_000L..45 * 60_000L && Math.abs(it.eur - eur) <= maxOf(1.0, it.eur * 0.4) }.minByOrNull { Math.abs(a - it.a) }
        return (if (g == null) l + Peage(null, eur, a, true, seul = true) else l.map { if (it === g) it.copy(eur = eur, paye = true) else it }).sortedBy { it.a }
    }

    /** Les sommes déjà payées ([payes]) rendues à leurs gares ; celle d'une gare nommée qui n'y est plus garde son nom. */
    internal fun reunit(l: List<Peage>, payes: List<Peage>): List<Peage> = payes.fold(l) { r, p ->
        if (p in r) return@fold r
        val n = avecPaiement(r, p.eur, p.a)
        if (n.size > r.size) (r + p).sortedBy { it.a } else n
    }

    /** La fin d'un trajet : les péages du chemin entier, sans perdre l'heure ni le paiement de ceux déjà connus. */
    fun complete(p: PartTelephone, r: Reponse?): PartTelephone {
        if (r == null || p.trace.size < 2) return p
        val cum = DoubleArray(p.trace.size); for (i in 1 until cum.size) cum[i] = cum[i - 1] + Geodesie.distance(p.trace[i - 1], p.trace[i])
        val places = place(r.gares, p.trace, cum.map { p.debut + ((p.fin - p.debut) * (if (cum.last() > 0) it / cum.last() else 0.0)).toLong() })
        val connus = p.peages.toMutableList()
        var l = places.map { n -> connus.filter { !it.seul && it.nom == n.nom }.minByOrNull { Math.abs(it.a - n.a) }?.also { connus -= it } ?: n }
        // L'heure d'ici est approchée (les arrêts n'y sont pas) : une somme payée se reconnaît à son prix.
        for (x in connus.filter { it.paye }) {
            val g = l.filter { !it.paye && Math.abs(it.eur - x.eur) <= maxOf(1.0, it.eur * 0.4) }.minByOrNull { Math.abs(it.eur - x.eur) }
            l = if (g == null) l + x else l.map { if (it === g) it.copy(eur = x.eur, paye = true) else it }
        }
        if (total(l) <= total(p.peages)) return p
        return p.copy(peages = l.sortedBy { it.a }, peagesEur = total(l), peagesEstime = l.any { !it.paye })
    }

    /** Une réponse d'igor-geo ; null : pas de prix sûr. [Reponse.eur] : le total, même quand une gare n'a pas de place. */
    data class Reponse(val eur: Double, val gares: List<GarePeage>)

    fun lit(o: JsonObject): Reponse? {
        fun JsonObject.n(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
        if ((o["ok"] as? JsonPrimitive)?.booleanOrNull != true) return null
        val gares = (o["gares"] as? JsonArray).orEmpty().take(50).mapNotNull { e ->
            val g = e as? JsonObject ?: return@mapNotNull null
            GarePeage(g.n("eur")?.takeIf { it in 0.0..1000.0 } ?: return@mapNotNull null, PointGeo(g.n("lat") ?: return@mapNotNull null, g.n("lon") ?: return@mapNotNull null), (g["nom"] as? JsonPrimitive)?.content.orEmpty().take(40))
        }
        return Reponse(o.n("eur")?.takeIf { it in 0.0..1000.0 } ?: return null, gares)
    }

    /** igor-geo, pour un chemin ; null : hors ligne, sans clé, site d'avant, ou chemin que HERE ne retrouve pas. */
    suspend fun demande(geo: Geo, points: List<PointGeo>, finie: Boolean = false): Reponse? = try {
        val l = sansLesBouts(points, finie)
        if (l.size < 2) null else lit(geo.appel("toll_trace", buildJsonObject {
            putJsonArray("points") { for (p in echantillon(l)) addJsonArray { add(p.lat); add(p.lon) } }
        }))
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }

    /** D'où part et où finit la voiture ne regarde pas le calculateur : le premier kilomètre reste ici, et la fin d'un trajet fini. */
    internal fun sansLesBouts(l: List<PointGeo>, finie: Boolean): List<PointGeo> {
        val a = l.firstOrNull() ?: return l; val b = l.last()
        val i = l.indexOfFirst { Geodesie.distance(a, it) >= DEPART_M }; if (i < 0) return emptyList()
        val j = if (finie) l.indexOfLast { Geodesie.distance(b, it) >= ARRIVEE_M } else l.lastIndex
        return if (j > i) l.subList(i, j + 1).toList() else emptyList()
    }

    private const val DEPART_M = 1_000.0
    private const val ARRIVEE_M = 500.0

    private fun echantillon(l: List<PointGeo>): List<PointGeo> =
        if (l.size <= POINTS_MAX) l else List(POINTS_MAX) { i -> l[((l.size - 1).toLong() * i / (POINTS_MAX - 1)).toInt()] }

    private const val POINTS_MAX = 400
}

/**
 * Quand demander le prix pendant le trajet : après une barrière ou une sortie (la voiture roulait vite, a ralenti, puis est
 * repartie), et tous les [LIBRE_M] sur voie rapide (les portiques sans arrêt). Jamais en ville, jamais plus de [DEMANDES_MAX]
 * fois : chaque demande compte dans le plafond de HERE.
 */
class SuiviPeages {
    private val trace = ArrayList<PointGeo>()
    private val heures = ArrayList<Long>()
    private var distance = 0.0
    private var demandeA = 0.0
    private var demandeT = Long.MIN_VALUE / 2
    private var demandes = 0
    private var viteDepuisDemande = false
    private var lentA: Double? = null
    private var rappel = false
    private var vite = false
    /** Roulé sur voie rapide depuis la dernière réponse : un péage a pu échapper, à demander à la fin du trajet. */
    val reste: Boolean get() = vite && (viteDepuisDemande || lentA != null) && distance - demandeA >= 1_000
    /** Les péages passés, dans l'ordre. */
    var peages: List<Peage> = emptyList()
        private set

    fun position(p: PointGeo, vitesseMs: Double, metres: Double, t: Long) {
        distance += metres
        trace += p; heures += t
        if (vitesseMs >= RAPIDE_MS) {
            vite = true
            // Repartie de la barrière : la demande attend [APRES_M] plus loin, pas la prochaine.
            if (lentA == null) viteDepuisDemande = true
        } else if (vitesseMs < LENT_MS && viteDepuisDemande && lentA == null) lentA = distance
        if (trace.size > TRACE_MAX) {
            val g = trace.indices.filter { it % 2 == 0 || it == trace.lastIndex }
            val a = g.map { trace[it] }; val b = g.map { heures[it] }
            trace.clear(); trace += a; heures.clear(); heures += b
        }
    }

    class Demande internal constructor(val points: List<PointGeo>, internal val heures: List<Long>, internal val distance: Double)

    fun demande(t: Long): Demande? {
        if (demandes >= DEMANDES_MAX || t - demandeT < ENTRE_MS || trace.size < 2) return null
        val barriere = lentA?.let { distance - it >= APRES_M } == true
        val libre = viteDepuisDemande && distance - demandeA >= LIBRE_M
        if (!barriere && !libre) return null
        demandes++; demandeT = t
        return Demande(trace.toList(), heures.toList(), distance)
    }

    /** [r] null : pas de réponse, la demande reviendra. Rend vrai si les péages ont changé. */
    fun recoit(d: Demande, r: Peages.Reponse?): Boolean {
        if (r == null) return false
        val barriere = lentA != null
        demandeA = d.distance; lentA = null; viteDepuisDemande = false
        val (avant, apres) = peages.partition { it.a <= d.heures.last() }
        val places = Peages.place(r.gares, d.points, d.heures)
        // Une gare que HERE place loin du chemin : ce qui est déjà connu vaut mieux, si le total est le bon.
        val estimes = if (Math.abs(Peages.total(places) - r.eur) > 0.01 && Math.abs(Peages.total(avant) - r.eur) <= 0.01) avant else places
        // Les sommes payées d'avant, et celles arrivées pendant la demande, retrouvent leur gare.
        val l = Peages.reunit((estimes + apres.filter { !it.paye }).sortedBy { it.a }, peages.filter { it.paye })
        // Rien de neuf : le ralentissement était la bretelle, la gare est peut-être plus loin. Un seul rappel.
        if (barriere && !rappel && Peages.total(l) <= Peages.total(peages)) { rappel = true; viteDepuisDemande = true; lentA = distance + RAPPEL_M } else rappel = false
        if (l == peages) return false
        peages = l
        return true
    }

    /** Une gare de l'itinéraire guidé, passée à l'instant ; déjà connue : ignorée. */
    fun gare(g: GarePeage, t: Long) {
        val nom = g.nom.trim().ifEmpty { null }
        val (seuls, vus) = peages.partition { it.seul }
        if (g.eur <= 0 || vus.any { Math.abs(it.a - t) < 10 * 60_000L && it.nom == nom && Math.abs(it.eur - g.eur) < 1.0 }) return
        // Le badge a pu annoncer la somme juste avant.
        peages = Peages.reunit((vus + Peage(nom, g.eur, t)).sortedBy { it.a }, seuls)
    }

    fun paye(eur: Double, a: Long) { peages = Peages.avecPaiement(peages, eur, a) }

    companion object {
        /** ≈ 90 km/h : une voie rapide. */
        const val RAPIDE_MS = 25.0
        /** ≈ 50 km/h : une barrière ou une sortie. */
        const val LENT_MS = 13.9
        const val APRES_M = 500.0
        const val RAPPEL_M = 2_000.0
        const val LIBRE_M = 40_000.0
        const val ENTRE_MS = 3 * 60_000L
        const val DEMANDES_MAX = 12
        private const val TRACE_MAX = 4_000
    }
}

/**
 * Le montant d'un péage dans la notification de l'application du badge ; au moindre doute, null : une facture, un prélèvement
 * ou deux sommes ne sont pas un passage. Le texte n'est jamais gardé.
 */
object PaiementPeage {
    private val PAQUETS = setOf("com.sii.asf")
    private val BADGE = Regex("\\bulys\\b|bip\\s?(&|and|et)\\s?go|fulli|t[ée]l[ée]p[ée]age", RegexOption.IGNORE_CASE)
    private val AUTRE = Regex("factur|pr[ée]l[èe]v|relev[ée]|[ée]ch[ée]ance|mensu|(?:par|/)\\s?mois|total|cumul|solde|abonnement|offre|promo|rembours|avoir|parking|stationnement|recharge|refus|[ée]chou|impay|r[ée]gulari|p[ée]nalit|[ée]conomi|gagn", RegexOption.IGNORE_CASE)
    private val PASSAGE = Regex("p[ée]age|passage|passé|gare|barri[èe]re|autoroute|trajet|pay[ée]|d[ée]bit|transaction", RegexOption.IGNORE_CASE)
    private val SOMME = Regex("(?<![\\d.,])(\\d{1,3}[.,]\\d{2}|\\d{1,3})\\s?(?:€|EUR\\b|euros?\\b)", RegexOption.IGNORE_CASE)

    fun lit(paquet: String, application: String, titre: String, texte: String): Double? {
        if (paquet !in PAQUETS && !BADGE.containsMatchIn(application)) return null
        val tout = "$titre\n$texte".take(600).replace(Regex("[\u00a0\u202f]"), " ")
        if (AUTRE.containsMatchIn(tout) || !PASSAGE.containsMatchIn(tout)) return null
        val sommes = SOMME.findAll(tout).mapNotNull { it.groupValues[1].replace(',', '.').toDoubleOrNull() }.toSet()
        return sommes.singleOrNull()?.takeIf { it in 0.2..200.0 }
    }
}

/** Un péage payé, à donner au site ; [id] : le même à chaque envoi. */
data class PaiementAuBadge(val id: String, val eur: Double, val a: Long) {
    fun json(): String = "{\"v\":1,\"id\":\"$id\",\"eur\":${"%.2f".format(Locale.ROOT, eur)},\"a\":$a}"
}

/** Quand redemander après un refus : 30 s, 1, 2, 4… 10 min ; une heure quand le site ne connaît pas la demande (404). */
class Reessai {
    private var n = 0
    private var des = Long.MIN_VALUE
    fun prete(t: Long): Boolean = t >= des
    fun reussi() { n = 0; des = Long.MIN_VALUE }
    fun echec(t: Long, status: Int?) { des = t + if (status == 404) 3_600_000L else minOf(30_000L shl minOf(n++, 5), 600_000L) }
}

data class MoisDepenses(val mois: String, val peagesEur: Double, val carburantEur: Double) { val total: Double get() = peagesEur + carburantEur }

/** Le trajet en cours vu de l'autoradio ; [prixLitre] : celui du dernier plein. */
data class CoutTrajet(val peages: List<Peage>, val prixLitre: Double?)

/** Ce que l'autoradio montre d'un péage : à l'approche (guidage), ou tout juste passé. */
sealed interface CartePeage {
    val titre: String; val eur: Double; val estime: Boolean
    data class Approche(override val titre: String, override val eur: Double, override val estime: Boolean, val metres: Int) : CartePeage
    data class Passe(override val titre: String, override val eur: Double, override val estime: Boolean, val total: Double) : CartePeage
}

/** Les dépenses de route, sur la porte signée du site ; un site d'avant la 0.138 répond 404 : rien à montrer. */
class ClientDepenses(private val porte: Porte) {
    suspend fun mois(): List<MoisDepenses>? {
        val r = demande("GET", "depenses", null)?.takeIf { it.status == 200 } ?: return null
        return runCatching { ((Json.parseToJsonElement(r.body) as JsonObject)["mois"] as JsonArray).take(24).mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            MoisDepenses((o["mois"] as JsonPrimitive).content.takeIf { Regex("\\d{4}-\\d{2}").matches(it) } ?: return@mapNotNull null, nombre(o, "peagesEur") ?: 0.0, nombre(o, "carburantEur") ?: 0.0)
        } }.getOrNull()
    }

    suspend fun cout(): CoutTrajet? {
        val r = demande("GET", "cout", null)?.takeIf { it.status == 200 } ?: return null
        return runCatching {
            val o = Json.parseToJsonElement(r.body) as JsonObject
            CoutTrajet(litPeages((o["trajet"] as? JsonObject)?.get("peages")), nombre(o, "prixLitre")?.takeIf { it in 0.5..4.0 })
        }.getOrNull()
    }

    /** Les péages du trajet en cours, pour l'autoradio (le téléphone seulement) ; la réponse du site, null sans réseau. */
    suspend fun donne(debut: Long, l: List<Peage>): Int? = demande("POST", "cout", buildJsonObject {
        put("v", 1); put("debut", debut)
        put("peages", buildJsonArray { for (p in l.takeLast(50)) add(buildJsonObject { put("eur", p.eur); put("a", p.a); p.nom?.let { put("nom", it.take(60)) }; put("paye", p.paye) }) })
    }.toString())?.status

    /** Vrai : reçu, ou refusé pour de bon ; faux : à renvoyer plus tard. */
    suspend fun paye(p: PaiementAuBadge): Boolean = demande("POST", "peages", p.json())?.let { it.status == 200 || it.status == 400 } == true

    private suspend fun demande(methode: String, quoi: String, corps: String?): Answer? = try {
        porte.appel(methode, "/site/app/voiture/$quoi", corps?.encodeToByteArray())
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null }

    companion object {
        private fun nombre(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() && it >= 0 }

        fun litPeages(e: kotlinx.serialization.json.JsonElement?): List<Peage> = (e as? JsonArray).orEmpty().take(50).mapNotNull { x ->
            val o = x as? JsonObject ?: return@mapNotNull null
            Peage((o["nom"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.take(60)?.ifEmpty { null }, nombre(o, "eur") ?: return@mapNotNull null, nombre(o, "a")?.toLong() ?: return@mapNotNull null, (o["paye"] as? JsonPrimitive)?.booleanOrNull == true)
        }
    }
}
