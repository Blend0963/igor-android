package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Le socle d'Igor (l'appui sans rectangle, 23 décembre 2026) vaut pour TOUTES les activités : aucune ne pose son contenu
 * par le `setContent` nu de Compose, qui ramènerait le voile rectangulaire par défaut. Le téléphone passe par `poseIgor`,
 * Explorer et Igor Sport par `SocleIgor` (leur module ne se compile pas sans jeton de carte : on lit leurs sources).
 */
class SocleTest {
    private fun sources(dossier: String) = File(dossier).walkTopDown().filter { it.extension == "kt" }.toList()

    @Test fun `aucune activite ne pose son contenu sans le socle`() {
        val racine = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
        val nus = listOf("telephone", "explorer").flatMap { sources(File(racine, "$it/src/main").path) }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, l ->
                val pose = Regex("""(^|[\s.])setContent\s*\{""").containsMatchIn(l) && !l.trimStart().startsWith("*") && !l.trimStart().startsWith("//")
                if (pose && "SocleIgor" !in l) "${f.name}:${i + 1}" else null
            }
        }
        assertEquals(emptyList<String>(), nus)
    }
}
