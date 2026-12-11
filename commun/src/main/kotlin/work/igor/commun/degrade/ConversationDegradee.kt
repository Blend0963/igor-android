package work.igor.commun.degrade

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Reply
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * La consigne fixe du mode dégradé, copiée dans l'application (le site, qui garde la vraie, ne répond pas) : la
 * personnalité d'Igor, le vouvoiement, le français, des réponses courtes à l'oral, et ce qui manque.
 */
object ConsigneDegradee {
    const val TEXTE = """Vous êtes Igor, l'assistant de la maison : un majordome attentionné, posé, avec une pointe d'humour discret.
Vous parlez toujours en français et vous vouvoyez toujours la personne, même si elle vous tutoie.
Vous êtes en MODE DÉGRADÉ : le site d'Igor ne répond pas, vous parlez depuis l'appareil. Vous n'avez ni la maison (lumières, volets, alarme, capteurs : impossible de les lire ou de les commander), ni votre mémoire, ni la recherche de lieux. Dites-le simplement si on vous le demande, sans vous excuser longuement.
Vous n'avez que les outils proposés (notes, agenda, minuteur, réveil, météo gardée, Explorer) ; les notes, l'agenda et la météo sont des copies gardées par l'appareil, peut-être anciennes : dites-le quand cela compte. N'inventez jamais un état de la maison, un rendez-vous ni une météo.
Ne demandez et ne donnez jamais de données de santé, de photos ni de position précise.
Répondez court : deux ou trois phrases, sans Markdown, sans liste, comme on parle."""

    private val QUAND = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH 'h' mm", Locale.FRENCH)

    /** Le message système : la consigne, la date et l'heure locales, et le style de la voix si la question a été dite. */
    fun systeme(maintenant: ZonedDateTime, voix: Boolean): String =
        TEXTE + "\nNous sommes le ${QUAND.format(maintenant)} (heure de l'appareil)." +
            if (voix) "\nLa question a été dite à voix haute : la réponse sera lue par la voix de l'appareil, faites très court." else ""
}

/**
 * La conversation en mode dégradé : la consigne, quelques échanges précédents du mode dégradé, la question ; puis la
 * boucle d'outils, bornée à [TOURS] appels à Mistral (le dernier sans outil : Mistral doit répondre). Chaque appel est
 * compté par le [plafond] ; au-delà, rien ne part et le message du plafond est levé.
 */
class ConversationDegradee(
    private val mistral: ClientMistral,
    private val outils: OutilsDegrades,
    private val plafond: PlafondDegrade,
    private val maintenant: () -> ZonedDateTime,
) {
    suspend fun demande(question: String, voix: Boolean, avant: List<EchangeDegrade> = emptyList()): Reply {
        val quand = maintenant()
        val messages = mutableListOf(message("system", ConsigneDegradee.systeme(quand, voix)))
        // Seulement les échanges de la dernière heure : une conversation d'hier ne repart pas chez Mistral.
        val t = quand.toInstant().toEpochMilli()
        avant.filter { t - it.a in 0..HISTOIRE_MS }.takeLast(HISTOIRE).forEach {
            messages += message("user", it.question.take(1_000))
            messages += message("assistant", it.reponse.take(1_500))
        }
        messages += message("user", question.take(2_000))
        val definitions = outils.definitions()
        val faits = mutableListOf<String>()
        for (tour in 1..TOURS) {
            if (!plafond.prends(quand.toLocalDate())) throw MistralException(PlafondDegrade.MESSAGE)
            val r = mistral.complete(messages, definitions, sansOutil = tour == TOURS)
            if (r.appels.isEmpty() || tour == TOURS) {
                val texte = r.texte.ifBlank { "Je n'ai pas de réponse à vous donner." }
                return Reply(texte, faits.distinct())
            }
            messages += r.message
            for (a in r.appels) {
                val res = outils.execute(a)
                res.fait?.let(faits::add)
                messages += JsonObject(mapOf(
                    "role" to JsonPrimitive("tool"), "tool_call_id" to JsonPrimitive(a.id),
                    "name" to JsonPrimitive(a.nom), "content" to JsonPrimitive(res.texte.take(OUTIL_MAX)),
                ))
            }
        }
        // Jamais atteint : le dernier tour rend toujours.
        return Reply("Je n'ai pas de réponse à vous donner.", faits.distinct())
    }

    private fun message(role: String, texte: String) = JsonObject(mapOf("role" to JsonPrimitive(role), "content" to JsonPrimitive(texte)))

    companion object {
        const val TOURS = 4
        const val HISTOIRE = 6
        const val HISTOIRE_MS = 3_600_000L
        private const val OUTIL_MAX = 6_500
    }
}
