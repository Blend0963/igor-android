package work.igor.theme.clavier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Dans l'application Igor, un champ s'écrit au clavier d'Igor : aucune fenêtre ni aucun écran n'y échappe. */
class JamaisLeClavierAndroidTest {
    private val sources = File("..").canonicalFile.listFiles { f -> File(f, "src/main").isDirectory }!!
        .flatMap { File(it, "src/main").walk().filter { f -> f.extension == "kt" }.toList() }

    private fun lignes(motif: Regex, sauf: (String) -> Boolean) = sources.flatMap { f ->
        f.readLines().filter { l -> !l.trimStart().startsWith("import ") && motif.containsMatchIn(l) && !sauf(l) }.map { "${f.name} : ${it.trim().take(90)}" }
    }

    @Test fun `chaque fenetre Compose passe par le socle d'Igor`() {
        assertTrue(sources.size > 100)
        assertEquals(emptyList<String>(), lignes(Regex("""\bsetContent ?[{(]""")) { "SocleIgor" in it })
        assertEquals("un champ d'Android ouvrirait son clavier", emptyList<String>(), lignes(Regex("""\bEditText\(|\bWebView\(|\bComposeView\(""")) { false })
    }

    @Test fun `les ecrans se placent au-dessus du clavier d'Igor, pas de celui d'Android`() =
        assertEquals(emptyList<String>(), lignes(Regex("""imePadding\(\)|WindowInsets\.ime\b|isImeVisible""")) { l -> l.trimStart().startsWith("*") || l.trimStart().startsWith("/") || "val ime = " in l || "return WindowInsets.ime" in l })
}
