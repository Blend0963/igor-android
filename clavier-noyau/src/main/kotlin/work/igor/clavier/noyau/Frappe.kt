package work.igor.clavier.noyau

/*
 * Croquis 73 — le cœur de la frappe, en commun avec l'écran Chercher de l'autoradio (`Chercher.kt`,
 * `EtatClavier`/`Touche`) : trois pages (lettres, accents, chiffres), une majuscule qui ne vaut qu'une lettre (un
 * toucher) ou se verrouille (deux touchers rapides, planche 2, état 2), pas de correction automatique, pas d'appui
 * long. Tout est pur : aucune dépendance à Android ni à Compose, pour s'essayer sur la JVM.
 */

enum class PageClavier { Lettres, Accents, Chiffres }

/** Ce que l'application demande au Valider : la touche prend ce nom (Aller, Chercher, Envoyer, Suivant, OK). */
enum class ActionValider(val mot: String) {
    Aller("Aller"), Chercher("Chercher"), Envoyer("Envoyer"), Suivant("Suivant"), Ok("OK"), Retour("Entrée");
}

sealed interface Touche {
    data class Lettre(val l: String) : Touche
    data object Majuscule : Touche
    data object Effacer : Touche
    data object Espace : Touche
    data object Valider : Touche
    data class Page(val page: PageClavier) : Touche
}

/** L'état vivant du clavier : la page, la majuscule, et si elle est verrouillée. Immuable : chaque frappe en rend un neuf. */
data class EtatFrappe(
    val page: PageClavier = PageClavier.Lettres,
    val majuscule: Boolean = false,
    val verrou: Boolean = false,
)

/** Le résultat d'une touche : le texte qui en sort, l'état du clavier après, et l'action éventuelle (valider). */
data class Frappe(val texte: String, val etat: EtatFrappe, val valide: Boolean = false)

object Clavier {
    /** Deux touchers de la majuscule à moins de ce délai : elle se verrouille (planche 2, état 2). */
    const val VERROU_MS = 400L
    const val MAX_CARACTERES = 1_000

    /** Les rangées de la page, dans l'ordre du dessin. Les mêmes qu'à l'écran Chercher de l'autoradio. */
    fun rangees(page: PageClavier): List<List<Touche>> {
        fun l(s: String) = s.split(' ').map { Touche.Lettre(it) }
        return when (page) {
            PageClavier.Lettres -> listOf(
                l("a z e r t y u i o p"), l("q s d f g h j k l m"),
                listOf(Touche.Majuscule) + l("w x c v b n ' -") + Touche.Effacer,
                listOf(Touche.Page(PageClavier.Chiffres), Touche.Page(PageClavier.Accents), Touche.Espace, Touche.Lettre(","), Touche.Valider),
            )
            PageClavier.Accents -> listOf(
                l("é è ê ë à â ù û ç ô"), l("î ï ö ü ä œ æ ÿ ' -"),
                listOf(Touche.Majuscule) + l(". / & ( ) ? !") + Touche.Effacer,
                listOf(Touche.Page(PageClavier.Chiffres), Touche.Page(PageClavier.Lettres), Touche.Espace, Touche.Lettre(","), Touche.Valider),
            )
            PageClavier.Chiffres -> listOf(
                l("1 2 3 4 5 6 7 8 9 0"), l("- / : ; ( ) & @ ' #"),
                l(". , ? ! + °") + Touche.Effacer,
                listOf(Touche.Page(PageClavier.Lettres), Touche.Page(PageClavier.Accents), Touche.Espace, Touche.Lettre(","), Touche.Valider),
            )
        }
    }

    /** Le pavé numérique : douze grandes touches, pour un champ de numéro (téléphone, code). */
    fun pave(): List<List<Touche>> = listOf(
        listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"),
    ).map { r -> r.map { Touche.Lettre(it) } } + listOf(listOf(Touche.Lettre(","), Touche.Lettre("0"), Touche.Effacer))

    /**
     * Applique une touche. [maintenant] et [dernierShift] servent au verrou de la majuscule (deux touchers rapides).
     * Ne dépasse jamais [MAX_CARACTERES]. La majuscule tombe après une lettre (sauf verrouillée).
     */
    fun tape(texte: String, etat: EtatFrappe, t: Touche, maintenant: Long = 0L, dernierShift: Long = Long.MIN_VALUE): Frappe = when (t) {
        is Touche.Lettre -> {
            val l = if (etat.majuscule) t.l.uppercase() else t.l
            val page = if (etat.page == PageClavier.Accents) PageClavier.Lettres else etat.page
            val maj = etat.verrou
            Frappe((texte + l).take(MAX_CARACTERES), etat.copy(page = page, majuscule = maj, verrou = etat.verrou))
        }
        Touche.Majuscule -> {
            val verrou = !etat.verrou && etat.majuscule && (maintenant - dernierShift) in 0 until VERROU_MS
            val maj = if (verrou) true else if (etat.verrou) false else !etat.majuscule
            Frappe(texte, etat.copy(majuscule = maj, verrou = verrou))
        }
        Touche.Effacer -> Frappe(texte.dropLast(1), etat)
        Touche.Espace -> {
            val neuf = if (texte.isEmpty() || texte.endsWith(" ")) texte else (texte + " ").take(MAX_CARACTERES)
            Frappe(neuf, etat)
        }
        Touche.Valider -> Frappe(texte, etat, valide = true)
        is Touche.Page -> Frappe(texte, etat.copy(page = t.page))
    }
}
