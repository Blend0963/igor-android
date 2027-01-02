package work.igor.theme.clavier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * À l'autoradio, tout champ s'écrit au clavier d'Igor ; au téléphone et à la tablette, à celui d'Android (demande du
 * 30 décembre). Un seul endroit en décide, [Saisie], et l'autoradio seul l'allume.
 */
class ClavierDIgorAutoradioSeulementTest {
    private val sources = File("..").canonicalFile.listFiles { f -> File(f, "src/main").isDirectory }!!
        .flatMap { File(it, "src/main").walk().filter { f -> f.extension == "kt" }.toList() }

    private fun lignes(motif: Regex, sauf: (String) -> Boolean) = sources.flatMap { f ->
        f.readLines().filter { l -> !l.trimStart().startsWith("import ") && motif.containsMatchIn(l) && !sauf(l) }.map { "${f.name} : ${it.trim().take(90)}" }
    }

    @Test fun `chaque fenetre Compose passe par le socle d'Igor`() {
        assertTrue(sources.size > 100)
        assertEquals(emptyList<String>(), lignes(Regex("""\bsetContent ?[{(]""")) { "SocleIgor" in it })
        assertEquals("un champ d'Android ouvrirait son clavier", emptyList<String>(), lignes(Regex("""\bEditText\(|\bWebView\(""")) { false })
        // Une vue Compose posée hors d'une activité (la fenêtre des boutons du volant) : par le même socle, sur la même ligne.
        assertEquals(emptyList<String>(), lignes(Regex("""\bComposeView\(""")) { Regex("""ComposeView\(.*setContent \{ SocleIgor\(""").containsMatchIn(it) })
    }

    @Test fun `au depart, le clavier est celui d'Android`() = org.junit.Assert.assertFalse(Saisie.clavierIgor)

    @Test fun `l'autoradio seul allume le clavier d'Igor`() {
        assertEquals(listOf("Autoradio.kt", "Autoradio.kt"), lignes(Regex("""clavierIgor\s*=""")) { false }.map { it.substringBefore(" :") })
        // Une seule prise sur les champs, posée par le socle.
        assertEquals(listOf("Appui.kt"), lignes(Regex("""\bSaisieIgor\(""")) { "fun SaisieIgor" in it }.map { it.substringBefore(" :") })
        assertEquals(listOf("SaisieIgor.kt"), lignes(Regex("""InterceptPlatformTextInput|PlatformTextInputInterceptor""")) { "PlatformTextInputInterceptor {" in it }.map { it.substringBefore(" :") })
        // Le clavier dessiné : les écrans de l'autoradio seulement.
        val poses = sources.filter { f -> f.readLines().any { l -> Regex("""\bClavierIgor\(""").containsMatchIn(l) && "fun " !in l.substringBefore("ClavierIgor(").takeLast(5) } }.map { it.path }
        assertTrue(poses.isNotEmpty()); assertEquals(emptyList<String>(), poses.filter { "/voiture-ecrans/" !in it && "/theme-ecrans/" !in it })
    }

    @Test fun `rien n'empeche le clavier d'Android de s'ouvrir`() {
        val non = Regex("""showSoftInputOnFocus|hideSoftInputFromWindow|SOFT_INPUT_STATE_(ALWAYS_)?HIDDEN|FLAG_ALT_FOCUSABLE_IM|LocalTextInputService|NullKeyboard|showKeyboardOnFocus = false""")
        assertEquals(emptyList<String>(), lignes(non) { false })
        val manifestes = File("..").canonicalFile.listFiles().orEmpty().map { File(it, "src/main/AndroidManifest.xml") }.filter { it.isFile }
        assertTrue(manifestes.size > 1); assertEquals(emptyList<String>(), manifestes.filter { "stateAlwaysHidden" in it.readText() || "stateHidden" in it.readText() }.map { it.path })
    }

    @Test fun `les ecrans se placent au-dessus du clavier par une seule regle, celui d'Igor ou celui d'Android`() =
        assertEquals(emptyList<String>(), lignes(Regex("""imePadding\(\)|WindowInsets\.ime\b|isImeVisible""")) { l -> l.trimStart().startsWith("*") || l.trimStart().startsWith("/") || "val ime = " in l || "return WindowInsets.ime" in l })
}
