package work.igor.telephone

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le vocabulaire validé, contrôlé sur tous les textes affichés des écrans du croquis 246 : un mot écarté fait échouer l'essai. */
class VocabulaireTest {
    private val fichiers = listOf(
        "src/main/kotlin/work/igor/telephone/page205/PageBourseActus.kt", "src/main/kotlin/work/igor/telephone/page205/PageVoiture.kt", "src/main/kotlin/work/igor/telephone/bourse/ActusDeLaBourse.kt",
        "src/main/kotlin/work/igor/telephone/voiture/VoitureOnglet.kt", "../commun/src/main/kotlin/work/igor/commun/bourse/MotsActus.kt", "../commun/src/main/kotlin/work/igor/commun/voiture/VoitureEnBref.kt",
        "src/main/kotlin/work/igor/telephone/page205/EcranDisposition.kt", "../commun/src/main/kotlin/work/igor/commun/disposition/Disposition.kt",
        "../voiture-ecrans/src/main/kotlin/work/igor/voiture/ecrans/bord/PageBord.kt", "../voiture-ecrans/src/main/kotlin/work/igor/voiture/ecrans/bord/BordVu.kt", "../voiture-ecrans/src/main/kotlin/work/igor/voiture/ecrans/bord/PageCarburant.kt", "../voiture-ecrans/src/main/kotlin/work/igor/voiture/ecrans/bord/Cuve.kt",
        "../voiture-ecrans/src/main/kotlin/work/igor/voiture/ecrans/can/PageSondeCan.kt", "src/main/kotlin/work/igor/telephone/voiture/SondeBoitier.kt",
    )
    private val ecartes = Regex(
        "(?iu)(?<![\\p{L}'])(fils?|maquette|portes?|tuiles?|panneaux?|rendez-vous|oui|non|reliée?s?|jeter|oublier|vider|garder|relire|régler|rendre|écrire à|injoignable|ne répond pas|un instant|n'a pas marché|rien|toute la journée|" +
            "demandez|choisissez|cliquez|appuyez|glissez|touchez|tu|ton|tes|toi|cette machine|ce pc)(?![\\p{L}])|^chercher|…|(?<=\\p{L})\\.$",
    )
    /** Les phrases de la page vide se terminent par un point, comme ailleurs. */
    private val phrases = setOf("Chaque trajet de la voiture entre ici tout seul.")

    private fun textes(f: File): List<String> {
        val sansNotes = f.readText().replace(Regex("(?s)/\\*.*?\\*/"), "").lines().filterNot { it.startsWith("import ") || it.startsWith("package ") }.joinToString("\n") { it.replace(Regex("(^|\\s)//.*$"), "") }
        return Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(sansNotes).map { it.groupValues[1] }.filter { t -> t.any(Char::isLetter) }.toList()
    }

    @Test fun `les ecrans n'emploient que les mots valides`() {
        val lus = fichiers.associateWith { textes(File(it)) }
        assertTrue("textes lus", lus.values.sumOf { it.size } > 40)
        assertEquals(emptyList<String>(), lus.flatMap { (f, l) -> l.filter { it !in phrases && ecartes.containsMatchIn(it) }.map { "${f.substringAfterLast('/')} : $it" } })
    }

    @Test fun `un mot ecarte se voit`() {
        for (t in listOf("Lecture…", "Le site ne répond pas", "Rien de neuf", "Chercher une valeur", "Touchez une valeur", "Enregistré.")) assertTrue(t, ecartes.containsMatchIn(t))
        for (t in listOf("Tous les trajets", "Dernier trajet", "D'après 4 articles", "non lues".drop(4), "Profil", "Résumé indisponible")) assertTrue(t, !ecartes.containsMatchIn(t))
    }
}
