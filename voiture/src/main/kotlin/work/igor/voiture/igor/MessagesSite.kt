package work.igor.voiture.igor

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Les sortes de l'événement `igor` du site : une liste fermée. */
enum class SorteSite(val mot: String) {
    Alarme("alarme"), Ouverture("ouverture"), Colis("colis"), Sonnette("sonnette"), Message("message"), Maison("maison"), Conseil("conseil"), Alerte("alerte"),
}

/** Un message du site, tel qu'il arrive (`{id, a, sorte, titre, texte, urgence, expire}`), bornes vérifiées. */
data class MessageSite(val id: String, val a: Long, val sorte: SorteSite, val titre: String, val texte: String, val urgence: Urgence, val expire: Long)

/**
 * L'événement `igor` : le décodage strict, puis le message d'Igor. Le site décide du contenu, l'autoradio du moment
 * et de la forme. Le texte d'un proche n'est jamais lu à voix haute : seulement « Message de … ».
 */
object MessagesSite {
    const val TITRE_MAX = 80
    const val TEXTE_MAX = 240
    private const val CORPS_MAX = 4_096
    private val ID = Regex("^[A-Za-z0-9._:-]{1,64}$")
    private const val DE_MAX = 40
    const val VIE_MAX_MS = 24 * 3_600_000L

    fun lit(corps: String): MessageSite? {
        if (corps.length > CORPS_MAX) return null
        val o = try { Json.parseToJsonElement(corps) as? JsonObject } catch (_: Exception) { null } ?: return null
        return lit(o)
    }

    fun lit(o: JsonObject): MessageSite? {
        fun texte(n: String): String? = (o[n] as? JsonPrimitive)?.takeIf { it.isString }?.content
        fun nombre(n: String): Long? = (o[n] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
        val id = texte("id")?.takeIf { ID.matches(it) } ?: return null
        val a = nombre("a") ?: return null
        // Comme le site : 24 heures au plus.
        val expire = nombre("expire")?.takeIf { it > a }?.coerceAtMost(a + VIE_MAX_MS) ?: return null
        val sorte = SorteSite.entries.firstOrNull { it.mot == texte("sorte") } ?: return null
        val urgence = Urgence.entries.firstOrNull { it.mot == texte("urgence") } ?: return null
        val titre = propre(texte("titre") ?: return null).takeIf { it.isNotEmpty() && it.length <= TITRE_MAX } ?: return null
        val corps = propre(texte("texte") ?: "").takeIf { it.length <= TEXTE_MAX } ?: return null
        return MessageSite(id, a, sorte, titre, corps, urgence, expire)
    }

    /** Nettoyé comme la trame ([work.igor.commun.guidage.TrameGuidageWire.nettoye]), espaces resserrées. */
    private fun propre(s: String): String = work.igor.commun.guidage.TrameGuidageWire.nettoye(s).replace(Regex("\\s+"), " ").trim()

    /** Le message d'Igor ; null s'il est déjà périmé. */
    fun versIgor(m: MessageSite, maintenant: Long): MessageIgor? {
        if (m.expire <= maintenant) return null
        val sorte = when (m.sorte) {
            SorteSite.Conseil -> SorteIgor.Conseil
            // L'alarme de la maison suit le réglage des alertes (voix haute par défaut), pas celui de la maison.
            SorteSite.Alerte, SorteSite.Alarme -> SorteIgor.Alerte
            else -> SorteIgor.Maison
        }
        val forme = when (m.urgence) { Urgence.Alerte -> Forme.Alerte; Urgence.Conseil -> Forme.Encart; Urgence.Info -> Forme.Bulle }
        val phrase = when (m.sorte) {
            SorteSite.Message -> messageDe(m.titre)
            SorteSite.Maison -> m.titre.takeIf { m.urgence != Urgence.Info }
            else -> m.titre
        }
        val picto = when (m.sorte) {
            SorteSite.Alarme -> PictoIgor.Alarme; SorteSite.Ouverture -> PictoIgor.Porte; SorteSite.Colis -> PictoIgor.Colis
            SorteSite.Sonnette -> PictoIgor.Sonnette; SorteSite.Message -> PictoIgor.Message; SorteSite.Maison -> PictoIgor.Maison
            SorteSite.Conseil -> PictoIgor.Conseil; SorteSite.Alerte -> PictoIgor.Alerte
        }
        return MessageIgor(
            cle = "site:${m.id}", urgence = m.urgence, sorte = sorte, forme = forme, titre = m.titre,
            lignes = if (m.texte.isEmpty()) emptyList() else listOf(LigneIgor(picto, Ton.Neutre, m.texte)),
            phrase = phrase,
            actions = listOf(if (m.urgence == Urgence.Alerte) ActionIgor.JaiCompris else ActionIgor.Fermer),
            cree = maintenant, expire = minOf(m.expire, maintenant + VIE_MAX_MS), grave = false,
            toutDeSuite = m.sorte in TOUT_DE_SUITE, lignesALArret = m.sorte == SorteSite.Message,
            quand = "de la maison",
        )
    }

    private val TOUT_DE_SUITE = setOf(SorteSite.Alarme, SorteSite.Ouverture, SorteSite.Colis, SorteSite.Sonnette)

    /** « Message de Claire » : jusqu'à la première ponctuation, jamais le texte qui suit. Sinon « Nouveau message. » */
    fun messageDe(titre: String): String {
        val t = titre.trim()
        if (!t.startsWith("Message de ", ignoreCase = true)) return "Nouveau message."
        val fin = t.indexOfFirst { it in ":;,.!?«»\"()" }.let { if (it < 0) t.length else it }
        val de = t.substring(0, fin).trim()
        return if (de.length <= DE_MAX) de else "Nouveau message."
    }
}
