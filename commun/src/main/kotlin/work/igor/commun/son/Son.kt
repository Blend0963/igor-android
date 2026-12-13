package work.igor.commun.son

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.commun.Porte

/*
 * Le son de la maison par le site d'Igor (contrat « son et tablette », 12 décembre 2026, § 1 et § 4) : le volume
 * général (PipeWire sur vm-son), celui de la télé, le muet et le Bluetooth, par la porte signée `/site/app/son`.
 * Un site qui ne propose pas le son (404), un rôle sans le droit (403) ou un son non réglé (503) : la carte garde
 * l'ancien chemin par les entités de Home Assistant.
 */

enum class SortieSon(val mot: String) { Enceintes("enceintes"), Casque("casque") }

/** L'état du son, relu champ par champ ; [tele] null : pas de boucle télé ; [appareil] null : aucun appareil. */
data class EtatSon(
    val general: Int,
    val muet: Boolean,
    val sortie: SortieSon,
    val tele: Int?,
    val bluetoothActif: Boolean,
    val appareil: String?,
)

enum class CibleSon(val mot: String) { General("general"), Tele("tele") }

enum class ActionBluetooth(val mot: String) { Allumer("allumer"), Eteindre("eteindre"), Appairer("appairer"), Deconnecter("deconnecter") }

/** Ce que la carte demande au son. */
sealed interface GesteSon {
    data class Volume(val cible: CibleSon, val volume: Int) : GesteSon
    data class Muet(val muet: Boolean) : GesteSon
    data class Bluetooth(val action: ActionBluetooth) : GesteSon
}

/** Une lecture (ou la réponse à un geste) : l'état, le son absent du site, ou une panne dite. */
sealed interface LectureSonSite {
    data class Etat(val etat: EtatSon) : LectureSonSite
    /** Le site ne propose pas le son à cet appareil : l'ancien chemin. */
    data object Absent : LectureSonSite
    data class Panne(val raison: String) : LectureSonSite
}

/** Le chemin de la carte son : le site dès qu'il répond, les entités s'il ne propose pas le son ; une panne ne change rien. */
enum class CheminSon {
    Inconnu, Site, Entites;

    companion object {
        fun apres(avant: CheminSon, lecture: LectureSonSite): CheminSon = when (lecture) {
            is LectureSonSite.Etat -> Site
            LectureSonSite.Absent -> Entites
            is LectureSonSite.Panne -> avant
        }
    }
}

/** La lecture stricte de l'état (§ 1) : tout champ hors de sa forme rend l'état illisible. */
object LectureSon {
    private val json = Json { ignoreUnknownKeys = true }
    const val APPAREIL_MAX = 60

    fun etatOuNull(texte: String): EtatSon? = try { etat(texte) } catch (_: IllegalArgumentException) { null }

    /** Lève [IllegalArgumentException] sur un état mal formé. */
    fun etat(texte: String): EtatSon {
        val o = runCatching { json.parseToJsonElement(texte) }.getOrNull() as? JsonObject ?: illisible()
        if (entier(o["v"]) != 1L) illisible()
        val g = o["general"] as? JsonObject ?: illisible()
        val t = o["tele"] as? JsonObject ?: illisible()
        val b = o["bluetooth"] as? JsonObject ?: illisible()
        val sortie = SortieSon.entries.firstOrNull { it.mot == texte(g["sortie"]) } ?: illisible()
        val tele = when (val v = t["volume"]) { null, JsonNull -> null; else -> volume(v) }
        val appareil = when (val a = b["appareil"]) {
            null, JsonNull -> null
            else -> {
                val brut = texte(a) ?: illisible()
                if (brut.length > APPAREIL_MAX) illisible()
                brut.filter { !it.isISOControl() }.trim().takeIf { it.isNotEmpty() }
            }
        }
        return EtatSon(volume(g["volume"]), booleen(g["muet"]), sortie, tele, booleen(b["actif"]), appareil)
    }

    private fun illisible(): Nothing = throw IllegalArgumentException("état du son illisible")
    private fun texte(e: Any?): String? = (e as? JsonPrimitive)?.takeIf { it.isString }?.content
    private fun entier(e: Any?): Long? = (e as? JsonPrimitive)?.takeIf { !it.isString }?.let { p -> p.longOrNull?.takeIf { p.content == it.toString() } }
    private fun volume(e: Any?): Int = entier(e)?.takeIf { it in 0..100 }?.toInt() ?: illisible()
    private fun booleen(e: Any?): Boolean = (e as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: illisible()
}

/** Où la carte son lit et agit (le site dans l'application ; un script dans les captures). */
interface SourceSon {
    suspend fun lis(): LectureSonSite
    suspend fun agis(g: GesteSon): LectureSonSite
}

/** Le client de la porte du son : chaque réponse relue strictement, chaque refus dit en mots. */
class ClientSon(private val porte: Porte) : SourceSon {
    override suspend fun lis(): LectureSonSite = demande("GET", BASE, null, lecture = true)

    override suspend fun agis(g: GesteSon): LectureSonSite = when (g) {
        is GesteSon.Volume -> demande("POST", "$BASE/volume", corps("cible" to JsonPrimitive(g.cible.mot), "volume" to JsonPrimitive(g.volume.coerceIn(0, 100))))
        is GesteSon.Muet -> demande("POST", "$BASE/muet", corps("muet" to JsonPrimitive(g.muet)))
        is GesteSon.Bluetooth -> demande("POST", "$BASE/bluetooth", corps("action" to JsonPrimitive(g.action.mot)))
    }

    private fun corps(vararg c: Pair<String, JsonPrimitive>) = JsonObject(mapOf(*c)).toString().toByteArray()

    private suspend fun demande(methode: String, chemin: String, corps: ByteArray?, lecture: Boolean = false): LectureSonSite {
        val a = try {
            porte.appel(methode, chemin, corps)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return LectureSonSite.Panne("Le site ne répond pas.")
        }
        return when (a.status) {
            200 -> LectureSon.etatOuNull(a.body)?.let { LectureSonSite.Etat(it) } ?: LectureSonSite.Panne("Réponse du site illisible.")
            404, 503 -> LectureSonSite.Absent
            // À la lecture, un rôle sans le son garde l'ancien chemin ; un geste refusé est dit.
            403 -> if (lecture) LectureSonSite.Absent else LectureSonSite.Panne("Cet appareil n'a pas le droit de régler le son.")
            429 -> LectureSonSite.Panne("Trop de réglages du son : un instant.")
            502 -> LectureSonSite.Panne("Le son de la maison ne répond pas.")
            401 -> LectureSonSite.Panne("Cet appareil n'est pas (ou plus) reconnu par le site.")
            else -> LectureSonSite.Panne("Le site a répondu ${a.status}.")
        }
    }

    companion object {
        const val BASE = "/site/app/son"
        /** La carte relit l'état à ce rythme tant qu'elle est montrée. */
        const val RELIRE_MS = 5_000L
    }
}

/** Ce que la carte dit du son. */
object VueSon {
    fun volume(v: Int): String = "${v.coerceIn(0, 100)} %"
    fun sortie(s: SortieSon): String = "Sortie : ${s.mot}"
    fun appareil(e: EtatSon): String = e.appareil?.let { "Connecté : $it" } ?: "Aucun appareil"
}
