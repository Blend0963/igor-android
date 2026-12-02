package work.igor.commun

import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.util.Base64

/**
 * The site's protocol for paired devices, as server/src/site/devices.ts and
 * app-router.ts define it. Any change there must change here, and the other
 * way round: the cross test (SiteCrossTest) runs the real site against this.
 */
object Protocol {
    private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private val random = SecureRandom()

    fun signingString(deviceId: String, method: String, host: String, url: String, time: Long, nonce: String, bodyHash: String): String =
        listOf("igor-app-v1", deviceId, method.uppercase(), host.lowercase(), url, time.toString(), nonce, bodyHash.lowercase()).joinToString("\n")

    fun bodyHash(body: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(body).joinToString("") { "%02x".format(it) }

    /** The short print of a public key (SPKI DER) the owner compares with the site's: the first 60 bits of its SHA-256. */
    fun fingerprint(spki: ByteArray): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(spki)
        var bits = 0
        var value = 0
        val out = StringBuilder()
        for (i in 0 until 8) {
            value = ((value shl 8) or (hash[i].toInt() and 0xff)) and 0xfffff
            bits += 8
            while (bits >= 5) {
                out.append(BASE32[(value ushr (bits - 5)) and 31])
                bits -= 5
            }
        }
        return "${out.substring(0, 4)}-${out.substring(4, 8)}-${out.substring(8, 12)}"
    }

    fun nonce(): String {
        val bytes = ByteArray(16).also { random.nextBytes(it) }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun normalizeCode(code: String): String = code.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }

    /** The four headers of a signed request. */
    fun headers(signer: Signer, deviceId: String, method: String, host: String, url: String, body: ByteArray, time: Long, nonce: String = nonce()): Map<String, String> {
        val text = signingString(deviceId, method, host, url, time, nonce, bodyHash(body))
        return mapOf(
            "X-Igor-Device" to deviceId,
            "X-Igor-Time" to time.toString(),
            "X-Igor-Nonce" to nonce,
            "X-Igor-Signature" to Base64.getEncoder().encodeToString(signer.sign(text.toByteArray())),
        )
    }
}

/** Signs with a key that never leaves where it lives (Android Keystore on the phone). */
interface Signer {
    /** The public key, SPKI DER. */
    val publicKey: ByteArray
    /** ECDSA P-256 over SHA-256, DER encoded. */
    fun sign(data: ByteArray): ByteArray
}

/** A signer over Java's key objects: the Android Keystore gives the same ones. */
class JcaSigner(private val privateKey: PrivateKey, publicKey: PublicKey) : Signer {
    override val publicKey: ByteArray = publicKey.encoded
    override fun sign(data: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
        initSign(privateKey)
        update(data)
        sign()
    }
}

/** The site's address: HTTPS and a bare name, as typed at pairing. Never written in the code. */
data class SiteAddress(val host: String, val base: String) {
    companion object {
        private val NAME = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)+$")

        fun parse(text: String): SiteAddress {
            var t = text.trim().lowercase()
            if (t.contains("://")) {
                require(t.startsWith("https://")) { "Le site s'ouvre en https." }
                t = t.removePrefix("https://")
            }
            val host = t.substringBefore('/')
            require(NAME.matches(host)) { "Adresse du site illisible." }
            return SiteAddress(host, "https://$host")
        }
    }
}
