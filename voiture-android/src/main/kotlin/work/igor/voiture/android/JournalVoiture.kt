package work.igor.voiture.android

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import work.igor.voiture.Horloge
import work.igor.voiture.Journal

/** Retire d'une ligne ce qui ne doit ni s'afficher ni se copier : adresses Bluetooth, adresses de sites, adresses IP. */
object Masque {
    private val MAC = Regex("(?i)(?<![0-9a-f])(?:[0-9a-f]{2}[:-]){4}([0-9a-f]{2})[:-]([0-9a-f]{2})(?![0-9a-f])")
    private val SITE = Regex("(?i)\\b[a-z][a-z0-9+.-]*://\\S+")
    private val IP = Regex("(?<![0-9.])(?:[0-9]{1,3}\\.){3}[0-9]{1,3}(?![0-9.])")

    /** Une adresse Bluetooth ne garde que ses deux derniers octets (« …:EE:FF ») : assez pour reconnaître son adaptateur. */
    fun nettoie(ligne: String): String =
        IP.replace(SITE.replace(MAC.replace(ligne) { "…:${it.groupValues[1]}:${it.groupValues[2]}".uppercase() }, "(adresse)"), "(adresse)")
            .replace('\r', '⏎').replace('\n', '⏎').take(LONGUEUR)

    const val LONGUEUR = 300
}

/** Le journal de la voiture : les [max] dernières lignes, en mémoire seulement, chacune nettoyée par [Masque]. */
class JournalBorne(private val horloge: Horloge, private val max: Int = 500) : Journal {
    private val _lignes = MutableStateFlow<List<String>>(emptyList())
    val lignes: StateFlow<List<String>> = _lignes.asStateFlow()

    override fun note(ligne: String) {
        val t = horloge.maintenant()
        val h = "%02d:%02d:%02d".format(java.util.Locale.ROOT, heure(t), (t / 60_000) % 60, (t / 1000) % 60)
        _lignes.update { (it + "$h  ${Masque.nettoie(ligne)}").takeLast(max) }
    }

    private fun heure(t: Long): Long = ((t + java.util.TimeZone.getDefault().getOffset(t)) / 3_600_000) % 24

    fun vide() { _lignes.value = emptyList() }
}
