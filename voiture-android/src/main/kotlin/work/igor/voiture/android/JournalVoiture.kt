package work.igor.voiture.android

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import work.igor.voiture.Horloge
import work.igor.voiture.Journal
import work.igor.voiture.Masque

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
