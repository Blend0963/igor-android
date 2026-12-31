package work.igor.commun.voiture

import java.util.Locale
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.explorer.PointGeo

/*
 * Le carnet des trajets et le plein saisi au téléphone (croquis 147, C et § 5 ; cœur `site/app-voiture-trajets.ts`) :
 *   POST   /site/app/voiture/trajets          la part du téléphone → {ok, deja}
 *   GET    /site/app/voiture/trajets?avant=&n= → {trajets: [...], suite: ms | null}
 *   GET    /site/app/voiture/trajets/<id>     → {trajet: {..., points: [[lat, lon]] ≤ 300}}
 *   DELETE /site/app/voiture/trajets/<id>     → {ok: true}
 *   POST   /site/app/voiture/plein            {v: 1, id: 32 hex, litres, prix_litre?, km} → {ok, deja}
 * Erreurs : 400 « requête refusée » | « non réglé », 403, 404 « inconnu », 429, 502 « maison injoignable », 503.
 * Jamais vers Home Assistant (sauf le plein, par le script de la maison), le mur ni la mémoire.
 */

/** Un trajet de la liste ; [trace] : un tracé existe (part du téléphone). Les montants et litres null : inconnus. */
data class TrajetVu(
    val id: String, val debut: Long, val fin: Long, val km: Double?, val depart: String?, val arrivee: String?,
    val peagesEur: Double?, val peagesEstime: Boolean, val litres: Double?, val carburantEur: Double?, val eco: Double?, val trace: Boolean,
    val peages: List<Peage> = emptyList(),
) {
    /** Péages + carburant, s'il y a au moins l'un des deux. */
    val totalEur: Double? get() = if (peagesEur == null && carburantEur == null) null else (peagesEur ?: 0.0) + (carburantEur ?: 0.0)
}

data class PageTrajets(val trajets: List<TrajetVu>, val suite: Long?)

/**
 * Le trajet que « Fin de trajet » vient de fermer (croquis 154) : le plus récent du carnet fini entre 20 min avant
 * [finA] (le moteur coupé avant le geste) et 2 min après ; null : pas encore arrivé au site (ou aucun).
 */
fun ficheFinie(trajets: List<TrajetVu>, finA: Long): TrajetVu? =
    trajets.filter { it.fin in (finA - 20 * 60_000L)..(finA + 2 * 60_000L) }.maxByOrNull { it.fin }
data class TrajetDetail(val trajet: TrajetVu, val points: List<PointGeo>)

/** La part du téléphone, prête à partir : les bornes du site sont appliquées ici (un trajet faux ne part pas). */
data class PartTelephone(
    val id: String, val debut: Long, val fin: Long, val distanceM: Double, val trace: List<PointGeo>,
    val depart: String? = null, val arrivee: String? = null,
    val peagesEur: Double? = null, val peagesEstime: Boolean? = null, val carburantEur: Double? = null,
    /** Les péages un à un (croquis 244), estimés ou payés. */
    val peages: List<Peage> = emptyList(),
    /** Roulé sur voie rapide depuis le dernier prix reçu ([Peages.complete]). Ne part pas au site. */
    val peagesADemander: Boolean = false,
) {
    companion object {
        private const val PEAGES = ",\"peages\":["
        /** Le même corps sans le détail des péages, pour un site d'avant la 0.138 ; null : il n'y en a pas. */
        fun sansPeages(corps: String): String? = corps.indexOf(PEAGES).takeIf { it > 0 }?.let { corps.substring(0, it) + "}" }
        const val TRACE_MAX = 2_000
        const val DUREE_MAX_MS = 2 * 86_400_000L
        const val DISTANCE_MAX_M = 5_000_000.0
        const val LIEU_MAX = 60
        val UUID_ID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
        fun nouvelId(): String = UUID.randomUUID().toString()
    }

    /** Le corps JSON, ou null si la part sort des bornes du site (le tracé trop long est échantillonné, pas refusé). */
    fun json(): String? {
        if (!UUID_ID.matches(id) || debut < 0 || fin < debut || fin - debut > DUREE_MAX_MS) return null
        if (!distanceM.isFinite() || distanceM !in 0.0..DISTANCE_MAX_M) return null
        val pts = trace.filter { it.lat.isFinite() && it.lon.isFinite() && it.lat in -90.0..90.0 && it.lon in -180.0..180.0 }
            .let(::echantillon)
        if (pts.size < 2) return null
        fun montant(v: Double?) = v?.takeIf { it.isFinite() && it in 0.0..1000.0 }
        fun lieu(t: String?) = t?.filter { !it.isISOControl() }?.trim()?.take(LIEU_MAX)?.takeIf { it.isNotEmpty() }
        val b = StringBuilder("{\"v\":1,\"id\":\"").append(id).append("\",\"debut\":").append(debut).append(",\"fin\":").append(fin)
            .append(",\"distanceM\":").append(nombre(distanceM, 1)).append(",\"trace\":[")
        pts.forEachIndexed { i, p -> if (i > 0) b.append(','); b.append('[').append(nombre(p.lat, 5)).append(',').append(nombre(p.lon, 5)).append(']') }
        b.append(']')
        lieu(depart)?.let { b.append(",\"depart\":").append(JsonPrimitive(it)) }
        lieu(arrivee)?.let { b.append(",\"arrivee\":").append(JsonPrimitive(it)) }
        // Une somme du badge sans gare n'est pas une estimation : le site la reçoit à part, et la place lui-même.
        val seules = Peages.total(peages.filter { it.seul })
        val estime = montant(peagesEur?.minus(seules))?.takeIf { seules == 0.0 || it >= 0.01 }
        estime?.let { b.append(",\"peagesEur\":").append(nombre(it, 2)) }
        if (estime != null) peagesEstime?.let { b.append(",\"peagesEstime\":").append(it) }
        montant(carburantEur)?.let { b.append(",\"carburantEur\":").append(nombre(it, 2)) }
        val l = peages.filter { !it.seul && it.eur > 0 && it.eur <= 1000 && it.a >= 0 }.takeLast(50)
        if (l.isNotEmpty()) {
            b.append(PEAGES)
            l.forEachIndexed { i, p ->
                if (i > 0) b.append(',')
                b.append("{\"eur\":").append(nombre(p.eur, 2)).append(",\"a\":").append(p.a)
                lieu(p.nom)?.let { b.append(",\"nom\":").append(JsonPrimitive(it)) }
                b.append('}')
            }
            b.append(']')
        }
        return b.append('}').toString()
    }

    private fun echantillon(l: List<PointGeo>): List<PointGeo> {
        if (l.size <= TRACE_MAX) return l
        val pas = (l.size - 1).toDouble() / (TRACE_MAX - 1)
        return List(TRACE_MAX) { i -> l[Math.round(i * pas).toInt().coerceAtMost(l.size - 1)] }
    }

    private fun nombre(v: Double, d: Int): String = "%.${d}f".format(Locale.ROOT, v).trimEnd('0').trimEnd('.')
}

/** Le plein saisi au téléphone ; [id] : 32 hex, le même à chaque renvoi (idempotent chez le site). */
data class PleinTelephone(val id: String, val litres: Double, val prixLitre: Double?, val km: Int) {
    companion object {
        val ID = Regex("^[0-9a-f]{32}$")
        fun nouvelId(): String = UUID.randomUUID().toString().replace("-", "")
    }

    /** Le corps, ou null hors des bornes du script de la maison. */
    fun json(): String? {
        if (!ID.matches(id) || !litres.isFinite() || litres !in 0.1..100.0 || km !in 0..999_999) return null
        if (prixLitre != null && (!prixLitre.isFinite() || prixLitre !in 0.0..4.0)) return null
        val l = "%.2f".format(Locale.ROOT, litres)
        val p = prixLitre?.let { ",\"prix_litre\":" + "%.3f".format(Locale.ROOT, it) }.orEmpty()
        return "{\"v\":1,\"id\":\"$id\",\"litres\":$l$p,\"km\":$km}"
    }
}

object LecturesTrajets {
    private val ID = Regex("^[a-z0-9-]{1,80}$")

    fun page(s: String): PageTrajets? {
        val o = objet(s) ?: return null
        val l = o["trajets"] as? JsonArray ?: return null
        return PageTrajets(l.take(100).mapNotNull { (it as? JsonObject)?.let(::trajet) }, o.reel("suite")?.toLong())
    }

    fun detail(s: String): TrajetDetail? {
        val t = objet(s)?.get("trajet") as? JsonObject ?: return null
        val vu = trajet(t) ?: return null
        val pts = (t["points"] as? JsonArray).orEmpty().take(300).mapNotNull { e ->
            val a = (e as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.doubleOrNull } ?: return@mapNotNull null
            if (a.size == 2 && a[0] in -90.0..90.0 && a[1] in -180.0..180.0) PointGeo(a[0], a[1]) else null
        }
        return TrajetDetail(vu, pts)
    }

    private fun trajet(x: JsonObject): TrajetVu? {
        val id = x.texte("id")?.takeIf(ID::matches) ?: return null
        val debut = x.reel("debut")?.toLong() ?: return null
        val fin = x.reel("fin")?.toLong()?.takeIf { it >= debut } ?: return null
        fun pos(k: String) = x.reel(k)?.takeIf { it >= 0 }
        return TrajetVu(
            id, debut, fin, pos("km"), x.texte("depart")?.take(60), x.texte("arrivee")?.take(60), pos("peagesEur"),
            x.bool("peagesEstime") == true, pos("litres"), pos("carburantEur"), x.reel("eco"), x.bool("trace") == true,
            ClientDepenses.litPeages(x["peages"]),
        )
    }

    private fun objet(s: String): JsonObject? = runCatching { Json.parseToJsonElement(s) as? JsonObject }.getOrNull()
    private fun JsonObject.texte(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.reel(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
    private fun JsonObject.bool(k: String) = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
}

/** Ce que le site a répondu à un envoi qui ne doit pas se perdre (part du trajet, plein). */
sealed interface Envoi {
    /** Reçu (ou déjà reçu) : on peut l'oublier. */
    data object Fait : Envoi
    /** Refus durable (forme, réglage absent) : on l'oublie aussi, en le disant. */
    data class Refuse(val raison: String) : Envoi
    /** Refus passager (réseau, maison, trop tôt) : on le garde pour plus tard. */
    data class Plustard(val raison: String) : Envoi
}

class ClientTrajets(private val porte: Porte) {
    suspend fun envoie(part: PartTelephone): Envoi {
        val corps = part.json() ?: return Envoi.Refuse("Ce trajet sort des bornes du site.")
        return envoieCorps(corps)
    }

    /** Une part déjà mise en forme ([PartTelephone.json]), gardée dans la [FileTrajets]. */
    suspend fun envoieCorps(corps: String): Envoi {
        val r = porte.appel("POST", CHEMIN, corps.encodeToByteArray())
        val court = if (r.status == 400 && motErreur(r.body) != "non réglé") PartTelephone.sansPeages(corps) else null
        return envoi(if (court == null) r else porte.appel("POST", CHEMIN, court.encodeToByteArray()))
    }

    suspend fun page(avant: Long? = null, n: Int = 20): PageTrajets {
        val q = (avant?.takeIf { it >= 0 }?.let { "avant=$it&" } ?: "") + "n=${n.coerceIn(1, 100)}"
        val r = porte.appel("GET", "$CHEMIN?$q", null)
        if (r.status != 200) throw refus(r)
        return LecturesTrajets.page(r.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    /** null : inconnu (effacé, ou d'un autre). */
    suspend fun detail(id: String): TrajetDetail? {
        if (!ID.matches(id)) return null
        val r = porte.appel("GET", "$CHEMIN/$id", null)
        if (r.status == 404) return null
        if (r.status != 200) throw refus(r)
        return LecturesTrajets.detail(r.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    /** true : effacé ; false : déjà parti. [paiements] : ses péages payés aussi (effacé par la personne, pas remplacé). */
    suspend fun efface(id: String, paiements: Boolean = false): Boolean {
        if (!ID.matches(id)) return false
        val r = porte.appel("DELETE", "$CHEMIN/$id" + if (paiements) "?paiements=1" else "", null)
        if (r.status == 404) return false
        if (r.status != 200) throw refus(r)
        return true
    }

    suspend fun plein(p: PleinTelephone): Envoi {
        val corps = p.json() ?: return Envoi.Refuse("Ce plein est hors des bornes.")
        return envoi(porte.appel("POST", PLEIN, corps.encodeToByteArray()), plein = true)
    }

    private fun envoi(r: Answer, plein: Boolean = false): Envoi = when {
        r.status == 200 -> Envoi.Fait
        r.status == 400 && motErreur(r.body) == "non réglé" ->
            Envoi.Refuse(if (plein) "La maison ne sait pas encore noter un plein (« plein_script » de voiture.json)." else "Le carnet des trajets n'est pas réglé.")
        r.status == 400 -> Envoi.Refuse("Le site a refusé cet envoi.")
        r.status == 403 -> Envoi.Refuse("Ce téléphone n'a pas le droit d'écrire dans le carnet.")
        r.status == 404 -> Envoi.Plustard("Le site d'Igor est trop ancien pour le carnet des trajets.")
        else -> Envoi.Plustard(refus(r).message ?: "Le site ne répond pas.")
    }

    private fun motErreur(s: String): String? =
        runCatching { ((Json.parseToJsonElement(s) as? JsonObject)?.get("error") as? JsonPrimitive)?.takeIf { it.isString }?.content }.getOrNull()

    companion object {
        const val CHEMIN = "/site/app/voiture/trajets"
        const val PLEIN = "/site/app/voiture/plein"
        val ID = Regex("^[a-z0-9-]{1,80}$")

        fun refus(a: Answer): SiteException = SiteException(a.status, when (a.status) {
            401, 403 -> "Ce téléphone n'a pas le droit de lire le carnet des trajets."
            404 -> "Introuvable sur le site (ou site trop ancien)."
            429 -> "Trop de demandes, réessayez dans un instant."
            502 -> "La maison ne répond pas."
            503 -> "Le carnet des trajets n'est pas réglé sur le site."
            else -> "Le site ne répond pas."
        })
    }
}
