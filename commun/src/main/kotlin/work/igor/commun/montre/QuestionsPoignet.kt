package work.igor.commun.montre

import work.igor.connect.contrat.Notifier
import work.igor.connect.contrat.Wire
import java.text.Normalizer

/**
 * Les questions toutes faites de la montre (garmin palier 1 ; conception « Finir la montre », § 2) : une notification
 * « Igor » gardée sur la montre, dont les réponses rapides sont les questions ([MAX] au plus, [LONGUEUR_MAX] caractères
 * au plus, la limite de la montre). Choisir une question la fait poser à Igor par le téléphone ; la réponse revient
 * dans la même notification ([REPONSE_MAX] caractères au plus), avec les mêmes questions. « Rentrer » est traité par le
 * téléphone lui-même ([RentrerPoignet]), sans le modèle. Pur.
 */
object QuestionsPoignet {
    const val ID = "igor"
    const val APP = "Igor"
    const val TITRE = "Igor"
    const val MAX = 5
    const val LONGUEUR_MAX = Wire.REPONSE_MAX
    const val REPONSE_MAX = 240
    const val ACCUEIL = "Une question pour Igor ?"
    const val REFLECHIT = "Igor réfléchit…"
    const val VIDE = "Igor n'a rien répondu."

    /** Par défaut *(choix de la conception)*. */
    val DEFAUTS = listOf("Rentrer", "Météo ?", "Prochain rendez-vous ?", "La maison ?", "Mes listes ?")

    private val INVISIBLES = Regex("[\\p{Cc}\\p{Cf}\\u2028\\u2029]")
    private val ESPACES = Regex("\\s+")

    /** Une question sur une ligne : sans caractère de contrôle ni invisible, [LONGUEUR_MAX] au plus (jamais un emoji coupé). */
    fun propre(q: String): String {
        val t = q.replace(Regex("[\\r\\n\\t]"), " ").replace(INVISIBLES, "").replace(ESPACES, " ").trim()
        return coupeNet(t, LONGUEUR_MAX).trim()
    }

    /** Les questions gardées : propres, sans vide ni doublon (majuscules comprises), [MAX] au plus. */
    fun garde(l: List<String>): List<String> = l.map(::propre).filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(MAX)

    /** Ce qui ne va pas dans une question tapée dans les réglages ; null si elle convient. */
    fun probleme(q: String): String? {
        val t = q.replace(INVISIBLES, "").trim()
        return when {
            t.isEmpty() -> "Une question vide ne part pas."
            t.codePointCount(0, t.length) > LONGUEUR_MAX -> "$LONGUEUR_MAX caractères au plus."
            else -> null
        }
    }

    /** « Rentrer », « Rentrer à vélo »… : le mode ; null pour toute autre question. */
    fun rentrer(q: String): ModeRentrer? {
        val mots = sansAccents(q).lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        if (mots.firstOrNull() != "rentrer") return null
        return if ("velo" in mots) ModeRentrer.VELO else ModeRentrer.PIED
    }

    sealed interface Suite {
        data class Rentrer(val mode: ModeRentrer) : Suite
        data class Poser(val question: String) : Suite
        data object Rien : Suite
    }

    /** La réponse rapide choisie sur la montre : seulement une des questions d'aujourd'hui (jamais un texte quelconque). */
    fun suite(texte: String?, questions: List<String>): Suite {
        val q = questions.firstOrNull { texte != null && texte.isNotBlank() && it == texte } ?: return Suite.Rien
        return rentrer(q)?.let { Suite.Rentrer(it) } ?: Suite.Poser(q)
    }

    fun accueil(questions: List<String>, quand: Long): Notifier = Notifier(ID, APP, TITRE, ACCUEIL, questions, quand)

    fun attente(question: String, questions: List<String>, quand: Long): Notifier =
        Notifier(ID, APP, TITRE, "$question\n$REFLECHIT", questions, quand)

    fun reponse(texte: String, questions: List<String>, quand: Long): Notifier = Notifier(ID, APP, TITRE, coupe(texte), questions, quand)

    /**
     * La réponse pour le petit écran : texte brut (sans Markdown), espaces resserrés, sans ligne vide, [max] caractères
     * au plus, coupée sur un mot avec « … ».
     */
    fun coupe(texte: String, max: Int = REPONSE_MAX): String {
        val brut = texte.replace("**", "").replace("__", "").replace("`", "")
            .lines().map { l -> l.replace(Regex("^\\s*#+\\s*"), "").replace(INVISIBLES, "").replace(ESPACES, " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        if (brut.isEmpty()) return VIDE
        if (brut.length <= max) return brut
        val net = coupeNet(brut, max - 1)
        val espace = net.lastIndexOfAny(charArrayOf(' ', '\n'))
        val mot = if (espace >= max / 2) net.substring(0, espace) else net
        return mot.trimEnd().trimEnd(',', ';', ':', '-', '—').trimEnd() + "…"
    }

    /** Les [max] premiers caractères, sans couper une paire de substitution (un emoji). */
    private fun coupeNet(s: String, max: Int): String {
        if (s.length <= max) return s
        val fin = if (Character.isHighSurrogate(s[max - 1])) max - 1 else max
        return s.substring(0, fin)
    }

    private fun sansAccents(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
}
