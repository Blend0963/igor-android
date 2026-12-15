package work.igor.commun

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/*
 * Les messages du téléphone (WhatsApp, SMS…), lus à voix haute par l'autoradio : le bloc `messages` de l'état du
 * téléphone (`POST /site/app/telephone`, puis `event: telephone`), la table qui donne à chaque message un identifiant
 * propre au téléphone (jamais la clé d'Android), et ce qui revient de l'autoradio (`message_repondre`, `message_lu`).
 * Le site ne le relaie qu'à l'autoradio du même propriétaire, téléphone dans la voiture, en mémoire seulement.
 */

/** Un message tel que l'autoradio le reçoit : [de] (l'expéditeur, peut être vide), [texte] lu à voix haute seulement. */
data class MessageVoiture(val id: String, val app: String, val de: String, val texte: String, val a: Long, val repondre: Boolean) {
    /** Ni l'expéditeur ni le texte dans une trace (l'égalité reste celle de la classe). */
    override fun toString() = "MessageVoiture(masqué, a=$a, repondre=$repondre)"
}

/** Les non-lus (99 au plus) et les cinq plus récents d'entre eux. */
data class MessagesTelephone(val nonLus: Int, val liste: List<MessageVoiture>)

object MessagesWire {
    const val LISTE_MAX = 30
    const val NON_LUS_MAX = 99
    const val APP_MAX = 40
    const val DE_MAX = 60
    const val TEXTE_MAX = 500
    /** L'identifiant d'un message : un uuid en minuscules (le site refuse toute autre forme). */
    val ID = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")
    /** Les caractères que le site retire (sa classe `HIDDEN`) : contrôles, invisibles, marques qui retournent le texte. */
    internal val CACHES = Regex("[\\u0000-\\u0008\\u000B-\\u001F\\u007F-\\u009F\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2069\\uFEFF]")

    /** Nettoyé comme le site le nettoie (`cleanText`), puis coupé à [max] (« … » à la fin d'un texte coupé). */
    fun net(s: String, max: Int): String {
        val t = s.replace(Regex("\\r\\n|[\\r\\n\\t]"), " ").replace(CACHES, "").trim()
        return if (t.length <= max) t else t.take(max - 1).trimEnd() + "…"
    }

    fun json(m: MessagesTelephone): JsonObject = JsonObject(mapOf(
        "nonLus" to JsonPrimitive(m.nonLus.coerceIn(0, NON_LUS_MAX)),
        "liste" to JsonArray(m.liste.take(LISTE_MAX).map {
            JsonObject(mapOf(
                "id" to JsonPrimitive(it.id), "app" to JsonPrimitive(net(it.app, APP_MAX)), "de" to JsonPrimitive(net(it.de, DE_MAX)),
                "texte" to JsonPrimitive(net(it.texte, TEXTE_MAX)), "a" to JsonPrimitive(it.a), "repondre" to JsonPrimitive(it.repondre),
            ))
        }),
    ))

    /** Ce que l'autoradio lit : un message mal formé est laissé ; null si le bloc entier n'a pas la forme du contrat. */
    fun read(o: JsonObject?): MessagesTelephone? {
        if (o == null) return null
        val nonLus = (o["nonLus"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull?.takeIf { it in 0..NON_LUS_MAX }?.toInt() ?: return null
        val liste = (o["liste"] as? JsonArray) ?: return null
        return MessagesTelephone(nonLus, liste.take(LISTE_MAX).mapNotNull { lit(it as? JsonObject) })
    }

    private fun lit(o: JsonObject?): MessageVoiture? {
        if (o == null) return null
        fun s(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val id = s("id")?.takeIf(ID::matches) ?: return null
        val app = s("app")?.let { net(it, APP_MAX) }?.takeIf { it.isNotEmpty() } ?: return null
        val de = s("de")?.let { net(it, DE_MAX) } ?: return null
        val texte = s("texte")?.let { net(it, TEXTE_MAX) } ?: return null
        val a = (o["a"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull?.takeIf { it >= 0 } ?: return null
        val repondre = (o["repondre"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull ?: return null
        return MessageVoiture(id, app, de, texte, a, repondre)
    }
}

/**
 * Sur le téléphone : à chaque message (une clé d'Android à une heure donnée) un identifiant aléatoire, en mémoire
 * seulement ; les messages marqués lus (par l'autoradio, ou retirés d'Android) ne sont plus comptés, jusqu'à ce que
 * le même fil en reçoive un nouveau.
 */
class TableMessages(private val nouvelId: () -> String = { java.util.UUID.randomUUID().toString() }) {
    /** (clé d'Android, heure) → identifiant donné. */
    private val ids = HashMap<Pair<String, Long>, String>()
    /** Clé d'Android → jusqu'à quelle heure ses messages sont lus. */
    private val lus = HashMap<String, Long>()

    /** [entrees] : les notifications gardées (déjà filtrées). */
    @Synchronized fun etat(entrees: List<NotificationEntry>): MessagesTelephone {
        val presentes = entrees.map { it.key to it.at }.toSet()
        ids.keys.retainAll(presentes)
        lus.keys.retainAll(entrees.map { it.key }.toSet())
        val nonLus = entrees.filter { e -> lus[e.key]?.let { e.at > it } != false }.sortedByDescending { it.at }
        val liste = nonLus.take(MessagesWire.LISTE_MAX).map { e ->
            MessageVoiture(
                ids.getOrPut(e.key to e.at, nouvelId),
                MessagesWire.net(e.app, MessagesWire.APP_MAX), MessagesWire.net(e.title, MessagesWire.DE_MAX),
                MessagesWire.net(e.text, MessagesWire.TEXTE_MAX), e.at, e.canReply,
            )
        }
        return MessagesTelephone(nonLus.size.coerceAtMost(MessagesWire.NON_LUS_MAX), liste)
    }

    /**
     * La clé d'Android d'un identifiant donné et l'heure du message à qui il a été donné, ou null (inconnu, ou le
     * message a changé depuis). L'heure sert à vérifier que la notification actuelle est toujours ce message-là.
     */
    @Synchronized fun cle(id: String): Pair<String, Long>? = ids.entries.firstOrNull { it.value == id }?.key

    /** Marqué lu (l'autoradio l'a lu) ; faux si l'identifiant n'est pas connu. */
    @Synchronized fun lu(id: String): Boolean {
        val (cle, at) = ids.entries.firstOrNull { it.value == id }?.key ?: return false
        lus[cle] = maxOf(lus[cle] ?: Long.MIN_VALUE, at)
        return true
    }

    /** Android l'a retiré (lu sur le téléphone, effacé) à [maintenant] : il n'est plus compté. */
    @Synchronized fun retire(cle: String, maintenant: Long) { lus[cle] = maxOf(lus[cle] ?: Long.MIN_VALUE, maintenant) }

    @Synchronized fun oublie() { ids.clear(); lus.clear() }
}
