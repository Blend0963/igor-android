package work.igor.voiture.obd

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.igor.voiture.Journal
import work.igor.voiture.Liaison
import java.io.IOException

/**
 * L'adaptateur ELM327 au bout d'une [Liaison] : la mise en route (ATZ, ATE0, ATL0, ATH0), le choix du protocole
 * (ATSP<n>, ATAT1, puis 0100 pour réveiller le calculateur) et l'envoi d'une commande à la fois. Porté de
 * l'`ObdCommandExecutor` d'obd2mqtt ; la trame (commande + retour chariot, réponse jusqu'à l'invite « > »),
 * que portaient les transports Bluetooth, est ici.
 */
class Elm327(private val liaison: Liaison, private val journal: Journal) {

    /** La lecture en boucle et les défauts tournent dans deux coroutines : une commande et sa réponse à la fois. */
    private val verrou = Mutex()

    /** Note chaque commande et sa réponse au journal (mise en route, balayage, défauts) ; à couper pendant la lecture en boucle. */
    @Volatile var detaille = true

    /** Le protocole que le calculateur parle vraiment, connu après [connecte]. */
    @Volatile var protocole: ObdProtocol? = null
        private set

    /** Remet l'adaptateur à zéro puis réveille le calculateur ; rend le protocole qui a répondu. */
    suspend fun initialise(protocole: ObdProtocol, dernier: ObdProtocol?): ObdProtocol {
        reinitialise()
        return connecte(protocole, dernier)
    }

    /** Remet à zéro et règle l'ELM327 seul : ne parle à aucun calculateur de la voiture. */
    suspend fun reinitialise() = verrou.withLock {
        // L'adaptateur a pu rester au milieu d'une commande quand l'autoradio s'est endormi : le premier envoi l'en sort
        var atz = try { brute("ATZ") } catch (e: IOException) { if (!liaison.ouverte) throw e else "" }
        delay(1000)
        if (!atz.contains("ELM", ignoreCase = true)) { atz = brute("ATZ"); delay(1000) }
        if (!atz.contains("ELM", ignoreCase = true) && !atz.contains("OK", ignoreCase = true)) {
            throw IOException("Adaptateur ELM327 non détecté. Réponse : ${imprimable(atz).take(40)}")
        }
        brute("ATE0")
        brute("ATL0")
        // Sans en-têtes : en KWP (ISO 14230), l'en-tête et la somme de contrôle se mêleraient aux octets de données
        brute("ATH0")
        Unit
    }

    /**
     * Choisit le protocole et réveille le calculateur du moteur ; lève une erreur s'il ne répond pas.
     *
     * En automatique, la recherche de l'adaptateur (AT SP 0) passe après [dernier], puis chaque protocole est
     * forcé à son tour : la recherche de l'ELM327 échoue souvent sur les vieux calculateurs en ligne K (le KWP2000
     * de PSA, celui de la 407) qui répondent très bien une fois le protocole imposé.
     */
    suspend fun connecte(protocole: ObdProtocol, dernier: ObdProtocol?): ObdProtocol = verrou.withLock {
        val essais = if (protocole != ObdProtocol.AUTO) listOf(protocole)
        else (listOfNotNull(dernier) + ObdProtocol.AUTO + REPLI_AUTO).distinct()
        essais.forEachIndexed { rang, p ->
            if (rang > 0) {
                journal.note("Essai du protocole : ${p.label}")
                // Ferme la session ratée avant la mise en route suivante
                try { brute("ATPC") } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            }
            if (sonde(p)) {
                val trouve = if (p == ObdProtocol.AUTO) ObdProtocol.fromDpn(brute("ATDPN")) else p
                this.protocole = trouve
                journal.note("Protocole : ${trouve?.label ?: "inconnu"}")
                return@withLock trouve ?: ObdProtocol.AUTO
            }
        }
        throw IOException(
            if (protocole == ObdProtocol.AUTO) "Le calculateur ne répond sur aucun protocole (contact mis ?)"
            else "Le calculateur ne répond pas en ${protocole.label} (contact mis ?)"
        )
    }

    /** Vrai quand le calculateur répond à 01 00 en [p] ; un délai dépassé vaut « pas de réponse ». */
    private suspend fun sonde(p: ObdProtocol): Boolean {
        brute("ATSP${p.code}")
        brute("ATAT1")
        // La première demande réveille le calculateur : la recherche (auto) ou l'init à 5 bauds peut passer 10 s
        val reponse = try { brute("0100", DELAI_SONDE_MS) } catch (e: IOException) { return false }
        return ObdResponseParser.extractDataBytes(reponse, 0x00) != null
    }

    /** Envoie [c] et rend la réponse (sans l'invite) ; `IOException` si rien ne vient dans [delaiMs] ou si la liaison est fermée. [discrete] : la réponse n'entre jamais au journal. */
    suspend fun commande(c: String, delaiMs: Long = DELAI_MS, discrete: Boolean = false): String = verrou.withLock { brute(c, delaiMs, discrete) }

    /** La tension de la batterie mesurée par l'adaptateur sur la prise OBD (AT RV) ; ne réveille aucun calculateur. */
    suspend fun tension(): Double? = PidParser.parse(PidRegistry.ADAPTER_VOLTAGE, commande("ATRV"))

    private suspend fun brute(c: String, delaiMs: Long = DELAI_MS, discrete: Boolean = false): String {
        val debut = System.nanoTime()
        fun ms() = (System.nanoTime() - debut) / 1_000_000
        try {
            val reponse = echange(c, delaiMs)
            if (detaille && !discrete) journal.note("→ $c  ← ${imprimable(reponse).take(80)}  (${ms()} ms)")
            return reponse
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            journal.note("→ $c  ✗ ${e.message} (${ms()} ms)")
            throw if (e is IOException) e else IOException(e.message ?: "liaison en panne", e)
        }
    }

    private suspend fun echange(c: String, delaiMs: Long): String {
        if (!liaison.ouverte) throw IOException("Liaison fermée")
        // Jette une réponse en retard, laissée par une commande dont le délai a été dépassé
        var restes = 0
        while (restes++ < 16 && liaison.lit(0).isNotEmpty()) Unit
        liaison.ecrit("$c\r".toByteArray(Charsets.UTF_8))
        val recu = StringBuilder()
        while (true) {
            val octets = liaison.lit(delaiMs)
            if (octets.isEmpty()) throw IOException("Pas de réponse à $c")
            for (o in octets) {
                val ch = (o.toInt() and 0xFF).toChar()
                if (ch == '>') return recu.toString().trim()
                recu.append(ch)
            }
            if (recu.length > REPONSE_MAX) throw IOException("Réponse sans fin à $c")
        }
    }

    companion object {
        const val DELAI_MS = 5_000L
        private const val DELAI_SONDE_MS = 30_000L
        private const val REPONSE_MAX = 4_096

        /** Au-dessus, l'alternateur charge : le moteur tourne (lu par AT RV, sans réveiller de calculateur). */
        const val TENSION_MOTEUR_TOURNANT = 13.3
        fun moteurTourne(volts: Double): Boolean = volts >= TENSION_MOTEUR_TOURNANT

        /** Les protocoles forcés tour à tour quand la recherche de l'adaptateur échoue (les voitures anciennes d'abord). */
        val REPLI_AUTO = listOf(
            ObdProtocol.ISO_14230_KWP_FAST,
            ObdProtocol.ISO_14230_KWP_5BAUD,
            ObdProtocol.ISO_9141_2,
            ObdProtocol.ISO_15765_CAN_11_500,
            ObdProtocol.ISO_15765_CAN_29_500,
            ObdProtocol.ISO_15765_CAN_11_250,
        )

        /** Rend visibles sur une ligne les retours chariot des réponses de l'ELM327. */
        fun imprimable(texte: String): String = texte.replace("\r", "⏎").replace("\n", "⏎").trim()
    }
}
