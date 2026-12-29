package work.igor.theme.clavier

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le clavier d'Igor écrit dans n'importe quel champ : ce que chaque touche y fait. */
class ClavierTest {
    private class Champ(val phrases: Boolean = false) : CibleSaisie {
        var texte = ""; var valide = 0; var range = 0
        override fun tape(texte: String) { this.texte += texte }
        override fun efface() { texte = texte.dropLast(1) }
        override fun valide() { valide++ }
        override fun range() { range++ }
        override fun debutDePhrase() = phrases && (texte.isEmpty() || texte.endsWith(". "))
    }

    private fun EtatClavier.ecrit(mot: String, c: Champ) = mot.forEach { frappe(if (it == ' ') Touche.Espace else Touche.Lettre("$it"), c) }

    @Test fun `une phrase prend sa majuscule seule, un mot de passe jamais`() {
        val c = Champ(phrases = true); val k = EtatClavier().apply { ouvre(false, true) }
        k.ecrit("bonsoir. il", c)
        assertEquals("Bonsoir. Il", c.texte)
        val secret = Champ(); val k2 = EtatClavier().apply { ouvre(false, false) }
        k2.ecrit("ab ", secret); k2.frappe(Touche.Majuscule, secret); k2.ecrit("cd", secret)
        assertEquals("ab Cd", secret.texte)
    }

    @Test fun `effacer, valider et ranger vont au champ`() {
        val c = Champ(); val k = EtatClavier()
        k.ecrit("ab", c); k.frappe(Touche.Effacer, c); k.frappe(Touche.Valider, c); k.frappe(Touche.Ranger, c)
        assertEquals("a", c.texte); assertEquals(1, c.valide); assertEquals(1, c.range)
    }

    @Test fun `un nombre ouvre les chiffres, et tout l'ascii d'un mot de passe se tape`() {
        val k = EtatClavier().apply { ouvre(true, false) }
        assertEquals(PageClavier.Chiffres, k.page)
        val signes = PageClavier.entries.flatMap { p -> k.tape("", Touche.Page(p)); k.rangees().flatten() }.filterIsInstance<Touche.Lettre>().map { it.l }.toSet()
        val manquent = (33..126).map { it.toChar() }.filter { !it.isUpperCase() && "$it" !in signes }
        assertTrue("absents : $manquent", manquent.isEmpty())
    }

    @Test fun `la touche qui range n'est la que sous un champ`() {
        assertFalse(EtatClavier().rangees().flatten().contains(Touche.Ranger))
        assertTrue(EtatClavier().rangees(rangeable = true).flatten().contains(Touche.Ranger))
    }

    @Test fun `la touche ambre dit l'action du champ`() {
        fun mot(options: Int, type: Int = InputType.TYPE_CLASS_TEXT) = DemandeSaisie.de(type, options).mot
        assertEquals("Chercher", mot(EditorInfo.IME_ACTION_SEARCH)); assertEquals("Envoyer", mot(EditorInfo.IME_ACTION_SEND))
        assertEquals("Suivant", mot(EditorInfo.IME_ACTION_NEXT)); assertEquals("Valider", mot(EditorInfo.IME_ACTION_DONE))
        assertEquals("À la ligne", mot(EditorInfo.IME_FLAG_NO_ENTER_ACTION))
        assertTrue(DemandeSaisie.de(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, 0).nombre)
        assertFalse(DemandeSaisie.de(InputType.TYPE_CLASS_TEXT, 0).nombre)
    }
}
