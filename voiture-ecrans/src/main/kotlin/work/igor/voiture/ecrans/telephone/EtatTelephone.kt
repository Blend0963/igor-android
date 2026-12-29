package work.igor.voiture.ecrans.telephone

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.StateFlow
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.ecrans.MusiqueVue
import work.igor.theme.clavier.EtatClavier
import work.igor.voiture.ecrans.route.ReglesChercher
import work.igor.theme.clavier.Touche
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class EtatAppel { Aucun, Sonne, EnCours }

/** L'appel du téléphone ; [qui] null : numéro masqué. */
data class AppelVu(val etat: EtatAppel, val qui: String?)

/** Ce que le téléphone fait en ce moment ; null : pas encore lu. */
data class LigneVue(val appel: AppelVu? = null, val musique: MusiqueVue? = null)

enum class SorteAppel(val mot: String) { Recu("reçu"), Passe("passé"), Manque("manqué"), Refuse("refusé") }

data class AppelPasse(val nom: String?, val numero: String, val sorte: SorteAppel, val quand: Long)
data class NumeroContact(val nom: String, val numero: String, val type: String)

sealed interface ReponseTelephone<out T> {
    data class Ok<T>(val valeur: T) : ReponseTelephone<T>
    /** [discret] : un refus attendu (le téléphone n'est pas dans la voiture), pas une panne. */
    data class Refus(val phrase: String, val discret: Boolean = false) : ReponseTelephone<Nothing>
}

/** Le téléphone du propriétaire, commandé par le site d'Igor. L'hôte le fournit : la page ne voit pas le réseau. */
interface LigneTelephone {
    val vue: StateFlow<LigneVue>
    /** L'appel et la musique en cours, relus une fois ([vue] suit). */
    suspend fun relit(): ReponseTelephone<Unit>
    suspend fun derniers(): ReponseTelephone<List<AppelPasse>>
    suspend fun cherche(texte: String): ReponseTelephone<List<NumeroContact>>
    suspend fun appelle(numero: String): ReponseTelephone<Unit>
    suspend fun repond(): ReponseTelephone<Unit>
    suspend fun raccroche(): ReponseTelephone<Unit>
    suspend fun musique(c: CommandeMusique): ReponseTelephone<Unit>
}

/** Ce que la page Téléphone garde le temps qu'elle est ouverte. */
class EtatTelephone {
    var texte by mutableStateOf("")
    var clavierOuvert by mutableStateOf(false)
    val clavier = EtatClavier()
    /** null : lecture en cours. */
    var derniers by mutableStateOf<List<AppelPasse>?>(null)
    var contacts by mutableStateOf<List<NumeroContact>?>(null)
    /** « Appeler Paul ? » : en attente du second geste. */
    var aConfirmer by mutableStateOf<NumeroContact?>(null)
    var refus by mutableStateOf<ReponseTelephone.Refus?>(null)

    /** La recherche en cours ; null : les derniers appels sont montrés. */
    val recherche: String? get() = ReglesChercher.aChercher(texte)

    fun touche(t: Touche) {
        texte = clavier.tape(texte, t)
        if (recherche == null) contacts = null
        if (t == Touche.Valider) clavierOuvert = false
    }

    /** Le retour d'Android : la question, le clavier, la recherche, puis la page (faux). */
    fun retour(): Boolean = when {
        aConfirmer != null -> { aConfirmer = null; true }
        clavierOuvert -> { clavierOuvert = false; true }
        texte.isNotEmpty() -> { texte = ""; contacts = null; true }
        else -> false
    }

    /** Une réponse du téléphone : sa valeur, ou null et la raison à l'écran. */
    fun <T> prend(r: ReponseTelephone<T>): T? = when (r) {
        is ReponseTelephone.Ok -> { refus = null; r.valeur }
        is ReponseTelephone.Refus -> { refus = r; null }
    }

    suspend fun litDerniers(l: LigneTelephone) { derniers = prend(l.derniers()) ?: derniers ?: emptyList() }

    /** Une réponse arrivée après un autre texte est oubliée. */
    suspend fun litContacts(l: LigneTelephone) {
        val q = recherche ?: return
        val r = l.cherche(q)
        if (q == recherche) contacts = prend(r) ?: contacts ?: emptyList()
    }

    companion object {
        private val HEURE = DateTimeFormatter.ofPattern("EEE HH:mm", Locale.FRANCE)
        fun heure(quand: Long, zone: ZoneId): String = HEURE.format(Instant.ofEpochMilli(quand).atZone(zone))
    }
}
