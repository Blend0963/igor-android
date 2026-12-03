package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/*
 * Managing the devices from the application (contract § 8, /site/app/appareils),
 * for an administrator device: what the site answers, read strictly (a list
 * that is not one is refused whole; an entry with a bad id or print is left out;
 * the texts are plain and bounded; the capacities from the closed list only).
 */

/** A role a device may be given; [admin]: every right. */
data class AdminRole(val name: String, val admin: Boolean) {
    /** As the person chooses it: the administrator role says it gives every right. */
    val label: String get() = if (admin) "$name (tous les droits)" else name

    /** The site pairs and confirms an administrator itself, never from the application. */
    val pairedFromSite: Boolean get() = admin
}

enum class DeviceStatus(val wire: String, val text: String) {
    Pending("pending", "en attente de confirmation"),
    Active("active", "actif"),
    Revoked("revoked", "révoqué"),
}

/** What an active device last said of itself (never where it is). */
data class Reported(val battery: Int?, val charging: Boolean?, val screenOn: Boolean?, val stateAt: Long?, val positionAt: Long?)

data class AdminDevice(
    val id: String,
    val name: String,
    val role: String,
    val fingerprint: String,
    val status: DeviceStatus,
    val created: Long,
    val seen: Long?,
    val locked: Boolean,
    val reported: Reported?,
    val capacites: List<String>,
) {
    fun isMe(deviceId: String?): Boolean = id == deviceId
}

data class DeviceList(val roles: List<AdminRole>, val devices: List<AdminDevice>)

/** The code to type on the other device, and when it stops working (site's ms). */
data class PairingCode(val code: String, val expires: Long)

enum class DeviceGesture(val path: String) {
    Confirm("confirmer"), Unlock("deverrouiller"), Revoke("revoquer"), Test("essai"),
}

object AppareilsWire {
    val ID = Regex("^[0-9a-f]{24}$")
    val ROLE = Regex("^[a-z0-9_-]{1,40}$")
    val PRINT = Regex("^[A-Z2-7]{4}-[A-Z2-7]{4}-[A-Z2-7]{4}$")
    /** The site's alphabet (no I, L, O, 0, 1), nine letters. */
    val CODE = Regex("^[A-HJKMNP-Z2-9]{9}$")
    /** Contract § 3, the closed list. */
    val CAPACITES = listOf("contacts", "appels", "journal_appels", "sms", "notifications", "son", "minuteur", "agenda", "medias", "lampe", "applications", "telecommande")

    private val json = Json { ignoreUnknownKeys = true }

    /** A name as the site keeps it: no control character, trimmed, 60 characters at most. */
    fun cleanName(s: String): String = s.map { if (it.isISOControl()) ' ' else it }.joinToString("").replace(Regex("\\s+"), " ").trim().take(60)

    private fun unreadable(): Nothing = throw SiteException(200, "Réponse du site illisible.")

    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun JsonObject.long(k: String): Long? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
    private fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

    fun list(body: String): DeviceList {
        val o = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: unreadable()
        val roles = (o["roles"] as? JsonArray) ?: unreadable()
        val devices = (o["appareils"] as? JsonArray) ?: unreadable()
        return DeviceList(
            roles.mapNotNull { e ->
                val r = e as? JsonObject ?: return@mapNotNull null
                val name = r.str("nom")?.takeIf(ROLE::matches) ?: return@mapNotNull null
                AdminRole(name, r.bool("admin") ?: false)
            },
            devices.mapNotNull { (it as? JsonObject)?.let(::device) },
        )
    }

    private fun device(d: JsonObject): AdminDevice? {
        val id = d.str("id")?.takeIf(ID::matches) ?: return null
        val print = d.str("empreinte")?.takeIf(PRINT::matches) ?: return null
        val status = DeviceStatus.entries.firstOrNull { it.wire == d.str("etat") } ?: return null
        val reported = (d["rapporte"] as? JsonObject)?.let { r ->
            Reported(
                battery = r.long("battery")?.takeIf { it in 0..100 }?.toInt(),
                charging = r.bool("charging"),
                screenOn = when (r.str("screen")) { "on" -> true; "off" -> false; else -> null },
                stateAt = r.long("stateAt"), positionAt = r.long("positionAt"),
            )
        }
        val capacites = (d["capacites"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            ?.filter { it in CAPACITES }?.distinct() ?: emptyList()
        return AdminDevice(
            id = id,
            name = cleanName(d.str("nom") ?: "").ifEmpty { "Sans nom" },
            role = d.str("role")?.takeIf(ROLE::matches) ?: "?",
            fingerprint = print,
            status = status,
            created = d.long("cree") ?: 0,
            seen = d.long("vu"),
            locked = d.bool("verrouille") ?: false,
            reported = reported,
            capacites = capacites,
        )
    }

    fun code(body: String): PairingCode {
        val o = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: unreadable()
        val code = o.str("code")?.takeIf(CODE::matches) ?: unreadable()
        val expires = o.long("expire") ?: unreadable()
        return PairingCode(code, expires)
    }

    /** The site's word when an administrator role is asked from the application. */
    const val ADMIN_FROM_SITE = "admin roles are paired from the site"

    /** What a refusal means here, in words; [self]: the gesture was about this very device; [error]: the site's own word. */
    fun refusal(status: Int, gesture: DeviceGesture?, self: Boolean, error: String? = null): String = when (status) {
        403 -> if (error == ADMIN_FROM_SITE) "Un appareil administrateur s'appaire depuis la page Appareils du site, pas depuis l'application."
            else "Cet appareil n'est pas administrateur."
        404 -> if (gesture == null) "Le site n'a pas encore cette page : mettez Igor à jour (0.64.0 ou plus)." else "Cet appareil n'existe plus, ou il n'y a rien à faire."
        409 -> if (self && gesture == DeviceGesture.Unlock) "Cet appareil ne peut pas se déverrouiller lui-même : faites-le depuis un autre appareil administrateur ou depuis le site."
            else if (self) "Cet appareil ne peut pas se révoquer lui-même." else "C'est le dernier administrateur : il ne peut pas être révoqué."
        400 -> "Demande refusée par le site."
        401 -> "Ce téléphone n'est pas (ou plus) reconnu par le site."
        429 -> "Trop de demandes : réessayez dans une minute."
        else -> "Le site a répondu $status."
    }
}
