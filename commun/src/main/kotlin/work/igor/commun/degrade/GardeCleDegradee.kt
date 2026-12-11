package work.igor.commun.degrade

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.horsligne.CoffreCles

/** Ce que l'écran peut dire de la clé : jamais la clé, au plus ses 4 derniers caractères. */
data class ApercuDegrade(val sorte: Sorte, val fin: String?, val enAttente: Boolean) {
    enum class Sorte { AUCUNE, SAISIE, SITE }

    fun texte(): String = when (sorte) {
        Sorte.AUCUNE -> if (enAttente) "Aucune (effacée ici ; le site sera prévenu à son retour)" else "Aucune"
        Sorte.SAISIE -> "Enregistrée" + (fin?.let { " •••• $it" } ?: "") + if (enAttente) " · partira au site à son retour" else ""
        Sorte.SITE -> "Reçue du site"
    }
}

/**
 * La clé Mistral du mode dégradé sur cet appareil (conception du 11 décembre 2026), gardée dans le coffre (nom
 * [NOM], chiffrée) avec sa version, son origine et ce qui reste à dire au site.
 *
 * Contrat du site (0.81.0) : `GET /site/app/cle-degradee` → `{cle, version}` (`cle: null` : effacer ici) ; `PUT
 * {cle, si_version}` → `{ok, version}` et `DELETE {si_version}` → `{ok, version}`, le téléphone administrateur
 * seulement ; 409 `conflit` : la clé du site a changé depuis `si_version`, rien n'est écrit ; l'événement `cle_degradee
 * {version}` dit qu'elle a changé. Relue à chaque connexion réussie (au plus une fois par heure sans événement), et
 * quand l'événement porte une autre version. Une clé saisie ici quand le site ne répond pas reste gardée et part au
 * site à son retour (avant toute relecture). La clé n'apparaît dans aucun retour, aucun message, aucune exception.
 */
class GardeCleDegradee(
    private val coffre: CoffreCles,
    private val horloge: () -> Long = System::currentTimeMillis,
    /** L'appareil est encore appairé : sinon (oubli pendant un appel), rien n'est écrit (comme `ModeDegrade.ajoute`). */
    private val estAppaire: () -> Boolean = { true },
) {
    private val verrou = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * [siVersion] : la version connue au moment de la saisie (envoyée en `si_version` : le site refuse par 409 un envoi
     * qui écraserait une clé posée depuis) ; [depuis] : l'heure de la saisie (un envoi de plus de 24 h est abandonné).
     */
    private data class Fiche(
        val cle: String?, val version: String?, val saisie: Boolean, val attente: String?, val lu: Long,
        val siVersion: String? = null, val depuis: Long = 0,
    ) {
        /** Jamais la clé dans un journal ni un message d'erreur. */
        override fun toString() = "Fiche(cle=${if (cle == null) "aucune" else "•••"}, version=$version, saisie=$saisie, attente=$attente)"
    }

    private fun fiche(): Fiche? = coffre.lis(NOM)?.let { t ->
        runCatching {
            val o = json.parseToJsonElement(t) as JsonObject
            fun s(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            fun n(k: String) = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: 0
            Fiche(s("cle")?.takeIf(ClientMistral.CLE::matches), s("version")?.takeIf(VERSION::matches), s("origine") == SAISIE,
                s("attente")?.takeIf { it == PUT || it == DELETE }, n("lu"), s("si")?.takeIf(VERSION::matches), n("depuis"))
        }.getOrNull()
    }

    private fun ecris(f: Fiche) {
        // Oublié pendant un appel au site : le coffre a été vidé, rien n'y revient.
        if (!estAppaire()) return
        val o = JsonObject(mapOf(
            "cle" to (f.cle?.let(::JsonPrimitive) ?: JsonNull), "version" to (f.version?.let(::JsonPrimitive) ?: JsonNull),
            "origine" to JsonPrimitive(if (f.saisie) SAISIE else SITE), "attente" to (f.attente?.let(::JsonPrimitive) ?: JsonNull),
            "lu" to JsonPrimitive(f.lu), "si" to (f.siVersion?.let(::JsonPrimitive) ?: JsonNull), "depuis" to JsonPrimitive(f.depuis),
        ))
        runCatching { coffre.enregistre(NOM, o.toString()) }
    }

    private fun remet(f: Fiche?) { if (f == null) coffre.efface(NOM) else ecris(f) }

    /** La clé, pour l'appel à Mistral seulement (jamais pour l'écran). */
    fun cle(): String? = fiche()?.cle

    fun version(): String? = fiche()?.version

    fun apercu(): ApercuDegrade {
        val f = fiche() ?: return ApercuDegrade(ApercuDegrade.Sorte.AUCUNE, null, false)
        val c = f.cle ?: return ApercuDegrade(ApercuDegrade.Sorte.AUCUNE, null, f.attente == DELETE)
        return if (f.saisie) ApercuDegrade(ApercuDegrade.Sorte.SAISIE, c.takeLast(4), f.attente == PUT)
        else ApercuDegrade(ApercuDegrade.Sorte.SITE, null, false)
    }

    /** Relit la porte (ce qui attend de partir au site part d'abord). Vrai : le site a répondu. */
    suspend fun relis(porte: Porte): Boolean = verrou.withLock { relisSansVerrou(porte) }

    /** L'événement `cle_degradee` : relire seulement si la version diffère de celle gardée (ou si un envoi attend). */
    suspend fun evenement(version: String?, porte: Porte) {
        val f = fiche()
        if (f != null && f.attente == null && f.version == version) return
        if (f == null && version == null) return
        relis(porte)
    }

    /** Une connexion réussie : relire, au plus une fois par heure (toujours quand un envoi attend). */
    suspend fun connexion(porte: Porte) {
        val f = fiche()
        if (f != null && f.attente == null && horloge() - f.lu in 0 until HEURE_MS) return
        relis(porte)
    }

    /** La version connue avant ce geste : celle de la première saisie encore en attente, sinon celle gardée. */
    private fun versionConnue(avant: Fiche?): String? = when {
        avant == null -> null
        avant.attente != null -> avant.siVersion
        else -> avant.version
    }

    /** Remplace la clé (téléphone administrateur) ; rend la phrase à montrer. Rien ne part si la forme est fausse. */
    suspend fun remplace(cle: String, porte: Porte): String {
        if (!ClientMistral.CLE.matches(cle)) return FORME
        return verrou.withLock {
            val avant = fiche()
            val si = versionConnue(avant)
            ecris(Fiche(cle, null, true, PUT, avant?.lu ?: 0, si, horloge()))
            val a = appel(porte, "PUT", corpsPut(cle, si)) ?: return@withLock GARDEE
            when {
                a.status == 200 -> { ecris(Fiche(cle, versionDe(a.body), true, null, horloge())); "Clé enregistrée : le site la donnera aussi à l'autoradio." }
                a.status == 409 -> { remet(avant); relisSansVerrou(porte); CONFLIT }
                a.status == 400 -> { remet(avant); "Le site refuse cette clé : 16 à 128 caractères, sans espace." }
                revoque(a) -> { coffre.efface(NOM); "Cet appareil n'est plus reconnu par le site : la clé est effacée ici." }
                a.status == 401 || a.status == 403 -> { remet(avant); "Seul le téléphone du propriétaire peut changer cette clé." }
                a.status == 429 -> "Trop de changements : la clé est gardée ici et partira au site un peu plus tard."
                else -> GARDEE
            }
        }
    }

    /** Efface la clé ici et sur le site ; rend la phrase à montrer. */
    suspend fun efface(porte: Porte): String = verrou.withLock {
        val avant = fiche()
        val si = versionConnue(avant)
        ecris(Fiche(null, null, true, DELETE, avant?.lu ?: 0, si, horloge()))
        val a = appel(porte, "DELETE", corpsSi(si)) ?: return@withLock "Effacée de cet appareil ; le site sera prévenu à son retour."
        when {
            a.status == 200 -> {
                val v = versionDe(a.body)
                ecris(Fiche(null, null, false, null, 0))
                // L'interrupteur « Donner aussi la clé Mistral du site aux appareils » : c'est elle qui part maintenant.
                if (v != null && relisSansVerrou(porte) && fiche()?.cle != null) "Clé effacée. Le site donne maintenant sa propre clé (interrupteur de Réglages d'Igor)."
                else "Clé effacée, ici et sur le site."
            }
            a.status == 409 -> { remet(avant); relisSansVerrou(porte); CONFLIT }
            revoque(a) -> { coffre.efface(NOM); "Cet appareil n'est plus reconnu par le site : la clé est effacée ici." }
            a.status == 401 || a.status == 403 -> { remet(avant); "Seul le téléphone du propriétaire peut effacer cette clé." }
            else -> "Effacée de cet appareil ; le site sera prévenu à son retour."
        }
    }

    /** L'oubli de l'appairage (le coffre entier s'efface aussi). */
    fun oublie() = coffre.efface(NOM)

    private suspend fun relisSansVerrou(porte: Porte): Boolean {
        if (!pousse(porte)) return false
        val a = appel(porte, "GET", null) ?: return false
        return when {
            a.status == 200 -> {
                val o = runCatching { json.parseToJsonElement(a.body) as? JsonObject }.getOrNull() ?: return false
                val c = o["cle"]
                val v = o["version"]
                val cle = when {
                    c == null || c is JsonNull -> null
                    c is JsonPrimitive && c.isString && ClientMistral.CLE.matches(c.content) -> c.content
                    else -> return false
                }
                val version = when {
                    v == null || v is JsonNull -> null
                    v is JsonPrimitive && v.isString && VERSION.matches(v.content) -> v.content
                    else -> return false
                }
                val avant = fiche()
                ecris(Fiche(cle, if (cle == null) null else version, cle != null && avant?.saisie == true && avant.cle == cle, null, horloge()))
                true
            }
            // Le rôle n'y a pas (ou plus) droit : rien n'est gardé.
            a.status == 403 -> { coffre.efface(NOM); ecris(Fiche(null, null, false, null, horloge())); true }
            // L'appareil n'est plus reconnu (oublié, révoqué) : la clé s'en va. Un rejeu ou une horloge se réessaient.
            revoque(a) -> { coffre.efface(NOM); true }
            else -> false
        }
    }

    /** Ce qui attend de partir au site (une clé saisie, un effacement) ; faux : le site n'a pas pu le recevoir. */
    private suspend fun pousse(porte: Porte): Boolean {
        val f = fiche() ?: return true
        if (f.attente == null) return true
        // Un envoi de plus de 24 h est abandonné : la relecture dit ce que le site garde.
        if (horloge() - f.depuis !in 0..ATTENTE_MAX_MS) { ecris(f.copy(attente = null, siVersion = null)); return true }
        val a = when (f.attente) {
            PUT -> {
                val c = f.cle ?: run { ecris(f.copy(attente = null)); return true }
                appel(porte, "PUT", corpsPut(c, f.siVersion)) ?: return false
            }
            else -> appel(porte, "DELETE", corpsSi(f.siVersion)) ?: return false
        }
        return when {
            a.status == 200 -> { ecris(f.copy(attente = null, siVersion = null, version = if (f.attente == PUT) versionDe(a.body) else null)); true }
            // Refusé (droit retiré, appareil révoqué) : la clé saisie s'efface ; la relecture dit ce que le site garde.
            a.status == 403 || revoque(a) -> { coffre.efface(NOM); true }
            // Une autre clé a été posée depuis (409), ou la forme est refusée : l'envoi est abandonné, la relecture suit.
            a.status == 409 || a.status == 400 -> { ecris(f.copy(attente = null, siVersion = null)); true }
            else -> false
        }
    }

    /** Un refus qui dit que l'appareil n'est plus reconnu : 401, hors rejeu et horloge (comme JetonCarteGarde). */
    private fun revoque(a: Answer): Boolean {
        if (a.status != 401) return false
        val e = runCatching { ((json.parseToJsonElement(a.body) as? JsonObject)?.get("error") as? JsonPrimitive)?.content }.getOrNull()
        return e != "replayed" && e != "clock"
    }

    private fun corpsSi(si: String?): ByteArray =
        JsonObject(mapOf("si_version" to (si?.let(::JsonPrimitive) ?: JsonNull))).toString().toByteArray(Charsets.UTF_8)

    private fun corpsPut(cle: String, si: String?): ByteArray =
        JsonObject(mapOf("cle" to JsonPrimitive(cle), "si_version" to (si?.let(::JsonPrimitive) ?: JsonNull))).toString().toByteArray(Charsets.UTF_8)

    /** Un appel à la porte ; null : le site n'a pas répondu (réseau, appareil non appairé, site qui redémarre). */
    private suspend fun appel(porte: Porte, methode: String, corps: ByteArray?): Answer? = try {
        porte.appel(methode, CHEMIN, corps).takeIf { it.status != 503 && it.status != 502 }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun versionDe(corps: String): String? = runCatching {
        ((json.parseToJsonElement(corps) as JsonObject)["version"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf(VERSION::matches)
    }.getOrNull()

    companion object {
        const val NOM = "mistral"
        const val CHEMIN = "/site/app/cle-degradee"
        const val HEURE_MS = 3_600_000L
        /** Un envoi gardé hors ligne plus longtemps est abandonné (il écraserait peut-être une clé plus récente). */
        const val ATTENTE_MAX_MS = 24 * HEURE_MS
        val VERSION = Regex("^[0-9a-f]{8}$")
        private const val SAISIE = "saisie"
        private const val SITE = "site"
        private const val PUT = "put"
        private const val DELETE = "delete"
        const val FORME = "La clé doit compter 16 à 128 caractères, sans espace."
        const val CONFLIT = "La clé a changé sur le site entre-temps : rien n'a été écrasé, la clé du site est relue. Recommencez si besoin."
        const val GARDEE = "Le site ne répond pas : la clé est gardée sur cet appareil et partira au site à son retour."
    }
}
