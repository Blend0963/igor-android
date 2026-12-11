// Igor Connect (AGPL-3.0, voir LICENSE) : les notifications gardées pendant l'absence de la montre.
package work.igor.connect

import work.igor.connect.contrat.Notifier

/**
 * Les notifications d'Igor reçues pendant que la montre est absente (hors de portée, Bluetooth coupé, mode furtif) :
 * [MAX] au plus (les plus anciennes partent d'abord), celles de moins de [AGE_MAX_MS] (depuis leur réception) sont
 * données à son retour ; une notification retirée du téléphone entre-temps est enlevée. En mémoire seulement : rien
 * n'est écrit sur le disque, et un arrêt de Connect les oublie.
 */
class FileNotifications(private val horloge: () -> Long) {
    private val file = LinkedHashMap<String, Pair<Long, Notifier>>()

    /** Garde [n] ; une notification du même identifiant remplace l'ancienne (et passe en dernier). */
    @Synchronized
    fun garder(n: Notifier) {
        file.remove(n.id)
        file[n.id] = horloge() to n
        while (file.size > MAX) file.remove(file.keys.first())
    }

    /** La notification a été retirée du téléphone : elle ne partira pas. */
    @Synchronized
    fun retirer(id: String): Boolean = file.remove(id) != null

    /** Ce qui part au retour de la montre, dans l'ordre d'arrivée ; la file est vidée. */
    @Synchronized
    fun vider(): List<Notifier> {
        val t = horloge()
        val l = file.values.filter { t - it.first < AGE_MAX_MS }.map { it.second }
        file.clear()
        return l
    }

    @Synchronized
    fun taille(): Int = file.size

    companion object {
        const val MAX = 20
        const val AGE_MAX_MS = 2 * 3_600_000L
    }
}
