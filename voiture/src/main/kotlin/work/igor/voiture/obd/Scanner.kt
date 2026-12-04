package work.igor.voiture.obd

import work.igor.voiture.Memoire
import java.io.IOException

/**
 * Trouve les mesures que le calculateur connaît (mode 01) : le cache s'il y en a un, sinon les masques de
 * 32 bits (00, 20, 40…), sinon l'essai un par un. Porté du `PidScanner` d'obd2mqtt ; le cache vit dans la [Memoire].
 */
class Scanner(
    private val elm: Elm327,
    private val memoire: Memoire,
    private val progres: suspend (fait: Int, total: Int) -> Unit = { _, _ -> },
) {
    // Les PID de masque : pas de vraies mesures
    private val masques = setOf(0x00, 0x20, 0x40, 0x60, 0x80, 0xA0, 0xC0)
    private val plage = (0x01..0xFF).filter { it !in masques }

    /** Les mesures connues : le cache, sauf si [force] (« Rescanner ») ou s'il est vide. */
    suspend fun mesures(force: Boolean = false): Set<Int> {
        if (!force) ChoixMesures.connues(memoire).takeIf { it.isNotEmpty() }?.let { return it }
        // Les masques répondent en quelques demandes ; essayer 249 PID un par un prend des minutes
        // sur un calculateur KWP2000 lent : ce n'est que le repli
        val annoncees = parMasques()
        if (annoncees.isNotEmpty()) return garde(annoncees)
        return unParUn()
    }

    /** Lit les PID 00, 20, 40… tant que le masque suivant est annoncé. */
    private suspend fun parMasques(): Set<Int> {
        val connues = mutableSetOf<Int>()
        var base = 0x00
        while (base <= 0xC0) {
            val octets = ObdResponseParser.extractDataBytes(elm.commande(PidRegistry.command(base)), base)
            if (octets == null || octets.size < 4) break
            for (i in 0 until 32) {
                if (octets[i / 8].toInt() and (0x80 shr (i % 8)) != 0) connues += base + i + 1
            }
            if (base + 0x20 !in connues) break
            base += 0x20
        }
        return connues - masques
    }

    private suspend fun garde(pids: Set<Int>): Set<Int> {
        val connues = (pids - PidRegistry.STATUS_PIDS).toMutableSet()
        // La tension de la batterie, lue par l'adaptateur lui-même : là sur toute voiture
        if (elm.tension() != null) connues.add(PidRegistry.ADAPTER_VOLTAGE)
        ChoixMesures.gardeConnues(memoire, connues)
        return connues
    }

    private suspend fun unParUn(): Set<Int> {
        val connues = mutableSetOf<Int>()
        var pannes = 0
        plage.forEachIndexed { rang, pid ->
            progres(rang + 1, plage.size)
            // Un PID inconnu peut dépasser le délai au lieu de répondre NO DATA : on le saute,
            // mais on renonce si c'est la liaison elle-même qui a l'air morte
            val reponse = try {
                elm.commande(PidRegistry.command(pid)).also { pannes = 0 }
            } catch (e: IOException) {
                if (++pannes >= PANNES_MAX) throw e
                ""
            }
            if (ObdResponseParser.extractDataBytes(reponse, pid) != null) connues.add(pid)
        }
        return garde(connues)
    }

    private companion object {
        const val PANNES_MAX = 5
    }
}
