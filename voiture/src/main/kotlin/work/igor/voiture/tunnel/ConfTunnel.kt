package work.igor.voiture.tunnel

import java.util.Base64

/**
 * Le fichier WireGuard de l'autoradio (`.conf`), lu et vérifié. Seul ce dont Igor a besoin est gardé : les commandes
 * (`PostUp`…), les applications exclues et la table des routes sont laissées de côté.
 *
 * Le trajet est toujours complet, quoi que dise le fichier : tout passe par le tunnel (`0.0.0.0/0` et `::/0`). C'est ce
 * qui fait le coupe-circuit : tunnel muet, rien ne sort. La clé privée ne paraît ni dans [toString], ni dans un refus.
 */
class ConfTunnel private constructor(
    private val clePrivee: String,
    val adresses: List<String>,
    val dns: List<String>,
    private val mtu: Int?,
    val clePublique: String,
    private val clePartagee: String?,
    /** « hote:port », tel qu'écrit. */
    val point: String,
    private val entretien: Int,
) {
    /** L'hôte du serveur, sans son port ni ses crochets. */
    val hote: String get() = point.substringBeforeLast(':').removePrefix("[").removeSuffix("]")

    /** Le texte donné à WireGuard et rangé dans le coffre : il contient la clé privée. [ip] : l'adresse déjà trouvée du serveur. */
    fun texte(ip: String? = null): String = buildString {
        appendLine("[Interface]")
        appendLine("PrivateKey = $clePrivee")
        appendLine("Address = ${adresses.joinToString(", ")}")
        if (dns.isNotEmpty()) appendLine("DNS = ${dns.joinToString(", ")}")
        mtu?.let { appendLine("MTU = $it") }
        appendLine("[Peer]")
        appendLine("PublicKey = $clePublique")
        clePartagee?.let { appendLine("PresharedKey = $it") }
        appendLine("Endpoint = ${if (ip == null) point else "${if (':' in ip) "[$ip]" else ip}:${point.substringAfterLast(':')}"}")
        appendLine("AllowedIPs = 0.0.0.0/0, ::/0")
        appendLine("PersistentKeepalive = $entretien")
    }

    override fun toString() = "ConfTunnel(…)"

    sealed interface Lue {
        data class Bonne(val conf: ConfTunnel) : Lue
        /** [phrase] : ce qui manque, à montrer tel quel. */
        data class Refusee(val phrase: String) : Lue
    }

    companion object {
        const val TAILLE_MAX = 16 * 1024
        /** Un paquet toutes les 25 s : la liaison reste ouverte à travers la 4G, et une panne se voit. */
        private const val ENTRETIEN_S = 25
        private val HOTE = Regex("^[A-Za-z0-9]([A-Za-z0-9.-]{0,251}[A-Za-z0-9])?$")
        private val IPV6 = Regex("^[0-9A-Fa-f:.]{2,45}$")
        private val IPV4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

        fun lit(texte: String): Lue {
            if (texte.length > TAILLE_MAX) return Lue.Refusee("Ce fichier est trop grand pour un tunnel WireGuard.")
            val interfaces = mutableListOf<MutableMap<String, String>>()
            val pairs = mutableListOf<MutableMap<String, String>>()
            var courante: MutableMap<String, String>? = null
            for (brute in texte.removePrefix("\uFEFF").lineSequence()) {
                val l = brute.substringBefore('#').trim()
                if (l.isEmpty()) continue
                when (l.lowercase()) {
                    "[interface]" -> { courante = mutableMapOf<String, String>().also(interfaces::add); continue }
                    "[peer]" -> { courante = mutableMapOf<String, String>().also(pairs::add); continue }
                }
                val c = courante
                val i = l.indexOf('=')
                if (c == null || i <= 0) return Lue.Refusee("Ce n'est pas un fichier WireGuard.")
                val cle = l.substring(0, i).trim().lowercase()
                val valeur = l.substring(i + 1).trim()
                // Une clé répétée (Address, DNS) s'ajoute à la première.
                c[cle] = c[cle]?.let { "$it,$valeur" } ?: valeur
            }
            val itf = interfaces.singleOrNull() ?: return Lue.Refusee("Ce n'est pas un fichier WireGuard.")
            val pair = pairs.singleOrNull() ?: return Lue.Refusee(if (pairs.isEmpty()) "Le fichier ne dit pas à quel serveur se relier." else "Le fichier a plusieurs serveurs : gardez-en un seul.")
            val privee = itf["privatekey"]?.takeIf(::cle) ?: return Lue.Refusee("La clé privée manque ou est illisible.")
            val publique = pair["publickey"]?.takeIf(::cle) ?: return Lue.Refusee("La clé publique du serveur manque ou est illisible.")
            val partagee = pair["presharedkey"]?.let { if (cle(it)) it else return Lue.Refusee("La clé partagée est illisible.") }
            val adresses = liste(itf["address"])
            if (adresses.isEmpty() || !adresses.all { ip(it.substringBefore('/')) && (it.substringAfter('/', "32").toIntOrNull() ?: -1) in 0..128 }) {
                return Lue.Refusee("L'adresse de l'autoradio dans le tunnel manque ou est illisible.")
            }
            // Un nom dans DNS est un domaine de recherche : inutile ici.
            val dns = liste(itf["dns"]).filter(::ip)
            // Tout passe par le tunnel, les noms aussi : sans serveur de noms, le site d'Igor ne serait pas trouvé.
            if (dns.isEmpty()) return Lue.Refusee("Le fichier n'indique pas de serveur DNS : ajoutez-en un (ligne « DNS »).")
            val point = pair["endpoint"]?.takeIf(::pointValide) ?: return Lue.Refusee("L'adresse du serveur manque ou est illisible.")
            val entretien = pair["persistentkeepalive"]?.toIntOrNull()?.takeIf { it in 5..60 } ?: ENTRETIEN_S
            return Lue.Bonne(ConfTunnel(privee, adresses, dns, itf["mtu"]?.toIntOrNull()?.takeIf { it in 1280..1500 }, publique, partagee, point, entretien))
        }

        private fun liste(v: String?): List<String> = v.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        private fun cle(v: String): Boolean = v.length == 44 && runCatching { Base64.getDecoder().decode(v).size == 32 }.getOrDefault(false)
        private fun ip(v: String): Boolean = (IPV4.matches(v) && v.split('.').all { it.toInt() <= 255 }) || (':' in v && IPV6.matches(v))
        private fun pointValide(v: String): Boolean {
            val port = v.substringAfterLast(':', "").toIntOrNull() ?: return false
            val hote = v.substringBeforeLast(':')
            return port in 1..65535 && (HOTE.matches(hote) || (hote.startsWith("[") && hote.endsWith("]") && ip(hote.drop(1).dropLast(1))))
        }
    }
}
