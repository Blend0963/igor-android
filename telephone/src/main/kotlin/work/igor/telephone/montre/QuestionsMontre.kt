package work.igor.telephone.montre

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import work.igor.commun.SiteException
import work.igor.commun.montre.QuestionsPoignet
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.Retirer
import work.igor.connect.contrat.SorteDemande
import work.igor.telephone.Site

/**
 * Les questions toutes faites (garmin palier 1) : la notification « Igor » de la montre, envoyée à la connexion de la
 * montre et au changement des questions, retirée quand il n'y en a plus. Une question choisie sur la montre est posée
 * à Igor (`POST /site/app/igor/ask`, `voix: true` : une réponse courte) ; la réponse revient dans la même notification,
 * avec les mêmes questions. « Rentrer » passe par [RentrerMontre], sans le modèle. Une question à la fois. Le journal
 * ne dit jamais ni la question ni la réponse.
 */
object QuestionsMontre {
    private val enCours = Mutex()
    private var portee: CoroutineScope? = null

    fun branche(ctx: Context, p: CoroutineScope) {
        portee = p
        p.launch {
            combine(Montre.etat.map { it.connectee }, Montre.reglagesFlux.map { it.questions }) { c, q -> c to q }
                .distinctUntilChanged()
                .collect { (connectee, questions) ->
                    if (questions.isEmpty()) Montre.ordre(Retirer(QuestionsPoignet.ID))
                    else if (connectee) Montre.ordre(QuestionsPoignet.accueil(questions, System.currentTimeMillis()))
                }
        }
    }

    /** Montre [texte] dans la notification « Igor », avec les questions du moment en réponses. */
    fun montre(ctx: Context, texte: String) {
        Montre.ordre(QuestionsPoignet.reponse(texte, Montre.reglages(ctx).questions, System.currentTimeMillis()))
    }

    /** Un appui sur la notification « Igor » de la montre. */
    fun reponse(ctx: Context, d: Demande) {
        if (d.sorte != SorteDemande.Reponse) return
        val c = ctx.applicationContext
        val questions = Montre.reglages(c).questions
        when (val s = QuestionsPoignet.suite(d.texte, questions)) {
            is QuestionsPoignet.Suite.Rentrer -> RentrerMontre.lance(c, s.mode)
            is QuestionsPoignet.Suite.Poser -> pose(c, s.question, questions)
            // Une question d'avant (les réglages ont changé) : la notification revient avec celles d'aujourd'hui.
            QuestionsPoignet.Suite.Rien -> if (questions.isNotEmpty()) Montre.ordre(QuestionsPoignet.accueil(questions, System.currentTimeMillis()))
        }
    }

    private fun pose(c: Context, question: String, questions: List<String>) {
        val p = portee ?: return
        if (!enCours.tryLock()) return // une question à la fois : l'appui suivant attend la réponse
        p.launch {
            try {
                Montre.ordre(QuestionsPoignet.attente(question, questions, System.currentTimeMillis()))
                val texte = demande(c, question)
                Montre.ordre(QuestionsPoignet.reponse(texte, Montre.reglages(c).questions, System.currentTimeMillis()))
            } finally { enCours.unlock() }
        }
    }

    private suspend fun demande(c: Context, question: String): String {
        val client = Site.client(c) ?: return "Ce téléphone n'est pas appairé à Igor."
        return try {
            val r = client.ask(question, voix = true)
            r.text.ifBlank { r.done.joinToString(" · ").takeIf { it.isNotBlank() }?.let { "Fait : $it" } ?: "" }
        } catch (e: SiteException) {
            Log.i("IgorMontre", "question non répondue (${e.status})")
            e.message ?: "Igor ne répond pas."
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            Log.i("IgorMontre", "question non répondue")
            "Igor ne répond pas : réessayez."
        } finally { Site.keep(c, client) }
    }
}
