package work.igor.commun.meteo

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.montre.MeteoSite
import kotlin.math.abs

/*
 * Le résumé du téléphone pour le widget vivant (conception « widget vivant v2 ») : `POST /site/app/resume`
 * `{v: 1, batterie, enCharge, casque, agendaPose, messages: [{app, de, n}] ≤ 5, position?: {lat, lon}}`. Des résumés
 * seulement : jamais le texte d'un message, seulement l'application, le prénom et le nombre ; la position arrondie au
 * centième (≈ 1 km), seulement avec l'accord « Ici ». Pur.
 */

/** Ce que fait le téléphone après un envoi : c'est parti, le site est trop ancien (on arrête jusqu'au prochain démarrage), ou on réessaiera. */
enum class SuiteResume { ENVOYE, ARRETER, REESSAYER }

/** « n messages de Prénom » dans une application. */
data class MessagesResumes(val app: String, val de: String, val n: Int)

data class ResumeTelephone(
    val batterie: Int, val enCharge: Boolean, val casque: Boolean, val agendaPose: Boolean,
    val messages: List<MessagesResumes>, val position: Pair<Double, Double>?,
) {
    companion object {
        const val CHEMIN = "/site/app/resume"
        const val APP_MAX = 30
        const val DE_MAX = 40
        const val MESSAGES_MAX = 5
        /** Sans changement, un résumé toutes les 5 minutes. */
        const val PERIODE_MS = 5 * 60_000L
        /** Jamais plus d'un envoi par minute, même quand tout change. */
        const val MIN_MS = 60_000L

        fun corps(r: ResumeTelephone): String {
            val m = r.messages.asSequence()
                .filter { it.n >= 1 }
                .map { MessagesResumes(LectureMeteo.propre(it.app, APP_MAX), LectureMeteo.propre(it.de, DE_MAX), it.n.coerceAtMost(99)) }
                .filter { it.app.isNotEmpty() && it.de.isNotEmpty() }
                .take(MESSAGES_MAX).toList()
            val champs = linkedMapOf(
                "v" to JsonPrimitive(1), "batterie" to JsonPrimitive(r.batterie.coerceIn(0, 100)),
                "enCharge" to JsonPrimitive(r.enCharge), "casque" to JsonPrimitive(r.casque), "agendaPose" to JsonPrimitive(r.agendaPose),
                "messages" to JsonArray(m.map { JsonObject(mapOf("app" to JsonPrimitive(it.app), "de" to JsonPrimitive(it.de), "n" to JsonPrimitive(it.n))) }),
            )
            r.position?.takeIf { (lat, lon) -> ClientMeteo.plausible(lat, lon) }?.let { (lat, lon) ->
                champs["position"] = JsonObject(mapOf("lat" to JsonPrimitive(MeteoSite.arrondi(lat).toDouble()), "lon" to JsonPrimitive(MeteoSite.arrondi(lon).toDouble())))
            }
            return JsonObject(champs).toString()
        }

        /**
         * Faut-il envoyer ? Le premier relevé, toutes les 5 min, ou un changement notable (charge, casque, agenda posé,
         * messages, position, ou la batterie qui bouge de 5 points ou passe sous 20 % ou 15 %) ; jamais deux fois dans
         * la même minute. [depuisMs] : le temps depuis le dernier envoi réussi.
         */
        fun aEnvoyer(precedent: ResumeTelephone?, actuel: ResumeTelephone, depuisMs: Long?): Boolean {
            if (precedent == null || depuisMs == null || depuisMs < 0) return true
            if (depuisMs < MIN_MS) return false
            if (depuisMs >= PERIODE_MS) return true
            return notable(precedent, actuel)
        }

        private fun notable(a: ResumeTelephone, b: ResumeTelephone): Boolean =
            a.enCharge != b.enCharge || a.casque != b.casque || a.agendaPose != b.agendaPose || a.messages != b.messages ||
                centieme(a.position) != centieme(b.position) || abs(a.batterie - b.batterie) >= 5 ||
                SEUILS.any { s -> (a.batterie >= s) != (b.batterie >= s) }

        private val SEUILS = listOf(20, 15)

        /** Le téléphone seulement : ni la tablette, ni l'autoradio, ni un téléphone en mode mur (vues imposées). */
        fun permis(role: String?, avecVues: Boolean): Boolean = work.igor.commun.DeviceRules.healthTab(role, avecVues)

        /** Une position comparée au centième, comme elle part (un pas dans la rue n'est pas un changement). */
        private fun centieme(p: Pair<Double, Double>?) = p?.let { MeteoSite.arrondi(it.first) to MeteoSite.arrondi(it.second) }

        /** 2xx : envoyé ; 404 : le site ne connaît pas cette porte (plus ancien), 401 ou 403 : plus le droit (on arrête) ; le reste (refus, trop de demandes, panne) : plus tard. */
        fun suite(status: Int): SuiteResume = when (status) {
            in 200..299 -> SuiteResume.ENVOYE
            401, 403, 404 -> SuiteResume.ARRETER
            else -> SuiteResume.REESSAYER
        }
    }
}

/** Ce que l'écouteur de notifications retient des messageries : l'application, le prénom, le nombre. Pur. */
object ResumeMessages {
    const val INCONNU = "Quelqu'un"

    /** Les messageries (SMS, WhatsApp, Signal, Telegram, Messages…) : les seules dont le résumé compte. */
    private val MESSAGERIES = setOf(
        "com.google.android.apps.messaging", "com.android.mms", "com.android.messaging", "com.samsung.android.messaging",
        "com.oneplus.mms", "com.miui.mms", "com.sonyericsson.conversations", "com.motorola.messaging", "com.textra",
        "com.whatsapp", "com.whatsapp.w4b", "org.thoughtcrime.securesms", "org.telegram.messenger", "org.telegram.messenger.web",
        "org.telegram.plus", "org.thunderdog.challegram", "com.facebook.orca", "ch.threema.app", "ch.threema.app.libre",
        "im.vector.app", "eu.siacs.conversations", "chat.simplex.app", "com.viber.voip", "jp.naver.line.android",
    )

    fun messagerie(pkg: String): Boolean = pkg in MESSAGERIES

    private val NUMERO = Regex("^[+()\\d\\s.-]{3,}$")

    /**
     * Le prénom tel qu'on le voit dans la notification : le premier mot du titre (ou de ce qui suit « : » dans un
     * groupe), sans la parenthèse du compte ; un numéro, une adresse e-mail ou rien devient [INCONNU]. 40 caractères au plus.
     */
    fun prenom(titre: String?): String {
        var t = LectureMeteo.propre(titre ?: "", 200)
        if (t.contains(':')) t = t.substringAfterLast(':').trim()
        t = t.substringBefore('(').trim()
        if (t.isEmpty() || NUMERO.matches(t) || '@' in t) return INCONNU
        val mot = t.split(' ').first().trim { !it.isLetterOrDigit() }
        return mot.takeIf { it.isNotEmpty() && it.any(Char::isLetter) }?.take(ResumeTelephone.DE_MAX) ?: INCONNU
    }
}

/** Les notifications de messagerie présentes, en mémoire seulement : clé → (application, prénom, nombre, instant). */
class TableResumeMessages {
    private data class Ligne(val app: String, val de: String, val n: Int, val at: Long)
    private val lignes = LinkedHashMap<String, Ligne>()

    @Synchronized fun poste(cle: String, app: String, de: String, n: Int, at: Long) { lignes[cle] = Ligne(app, de, n.coerceIn(1, 99), at) }
    @Synchronized fun retire(cle: String) { lignes.remove(cle) }
    @Synchronized fun oublie() { lignes.clear() }

    /** Par application et prénom, le plus récent d'abord, 5 au plus. */
    @Synchronized fun liste(): List<MessagesResumes> =
        lignes.values.groupBy { it.app to it.de }
            .map { (k, l) -> Triple(k, l.sumOf { it.n }.coerceAtMost(99), l.maxOf { it.at }) }
            .sortedByDescending { it.third }
            .take(ResumeTelephone.MESSAGES_MAX)
            .map { (k, n, _) -> MessagesResumes(k.first, k.second, n) }
}
