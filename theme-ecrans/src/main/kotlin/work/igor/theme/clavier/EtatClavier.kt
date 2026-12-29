package work.igor.theme.clavier

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class PageClavier { Lettres, Accents, Chiffres, Symboles }

sealed interface Touche {
    data class Lettre(val l: String) : Touche
    data object Majuscule : Touche
    data object Effacer : Touche
    data object Espace : Touche
    data object Valider : Touche
    /** Ranger le clavier (seulement celui qui s'ouvre sous un champ). */
    data object Ranger : Touche
    data class Page(val page: PageClavier) : Touche
}

/** Le champ où le clavier écrit. */
interface CibleSaisie {
    fun tape(texte: String)
    fun efface()
    fun valide()
    fun range()
    /** La lettre suivante commence une phrase (seulement dans un champ qui le demande). */
    fun debutDePhrase(): Boolean
}

/** Le clavier AZERTY d'Igor : quatre pages, une majuscule qui ne vaut qu'une lettre. */
class EtatClavier {
    var page by mutableStateOf(PageClavier.Lettres)
        private set
    var majuscule by mutableStateOf(false)
        private set

    fun rangees(rangeable: Boolean = false): List<List<Touche>> {
        fun l(s: String) = s.split(' ').map { Touche.Lettre(it) }
        fun bas(gauche: PageClavier, droite: PageClavier) =
            listOf(Touche.Page(gauche), Touche.Page(droite), Touche.Espace, Touche.Lettre(",")) + (if (rangeable) listOf(Touche.Ranger) else emptyList()) + Touche.Valider
        return when (page) {
            PageClavier.Lettres -> listOf(
                l("a z e r t y u i o p"), l("q s d f g h j k l m"), listOf(Touche.Majuscule) + l("w x c v b n ' -") + Touche.Effacer,
                bas(PageClavier.Chiffres, PageClavier.Accents),
            )
            PageClavier.Accents -> listOf(
                l("é è ê ë à â ù û ç ô"), l("î ï ö ü ä œ æ ÿ ' -"), listOf(Touche.Majuscule) + l(". / & ( ) ? !") + Touche.Effacer,
                bas(PageClavier.Chiffres, PageClavier.Lettres),
            )
            PageClavier.Chiffres -> listOf(
                l("1 2 3 4 5 6 7 8 9 0"), l("- / : ; ( ) & @ ' #"), l(". , ? ! + ° _ =") + Touche.Effacer,
                bas(PageClavier.Lettres, PageClavier.Symboles),
            )
            PageClavier.Symboles -> listOf(
                l("[ ] { } < > | \\ ^ ~"), l("\" * % $ € £ ` § « »"), l(". … • ² ³ ×") + Touche.Effacer,
                bas(PageClavier.Lettres, PageClavier.Chiffres),
            )
        }
    }

    /** Un champ s'ouvre : les lettres, ou les chiffres quand il n'attend qu'un nombre. */
    fun ouvre(nombre: Boolean, debutDePhrase: Boolean) {
        page = if (nombre) PageClavier.Chiffres else PageClavier.Lettres
        majuscule = debutDePhrase
    }

    /** Ce qu'écrit cette lettre ; la majuscule est passée, et un accent ramène aux lettres. */
    private fun lettre(l: String): String {
        val mot = if (majuscule) l.uppercase() else l
        majuscule = false
        if (page == PageClavier.Accents) page = PageClavier.Lettres
        return mot
    }

    /** Une touche, dans le champ ouvert. */
    fun frappe(t: Touche, champ: CibleSaisie) {
        when (t) {
            is Touche.Lettre -> champ.tape(lettre(t.l))
            Touche.Majuscule -> { majuscule = !majuscule; return }
            Touche.Effacer -> champ.efface()
            Touche.Espace -> champ.tape(" ")
            Touche.Valider -> { champ.valide(); return }
            Touche.Ranger -> { champ.range(); return }
            is Touche.Page -> { page = t.page; return }
        }
        if (champ.debutDePhrase()) majuscule = true
    }

    /** Le texte d'une recherche après la touche (80 caractères au plus, jamais deux espaces de suite). */
    fun tape(texte: String, t: Touche): String = when (t) {
        is Touche.Lettre -> (texte + lettre(t.l)).take(MAX)
        Touche.Majuscule -> { majuscule = !majuscule; texte }
        Touche.Effacer -> texte.dropLast(1)
        Touche.Espace -> if (texte.isEmpty() || texte.endsWith(" ")) texte else ("$texte ").take(MAX)
        Touche.Valider, Touche.Ranger -> texte
        is Touche.Page -> { page = t.page; texte }
    }

    private companion object { const val MAX = 80 }
}
