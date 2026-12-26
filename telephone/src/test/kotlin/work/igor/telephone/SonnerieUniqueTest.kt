package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * « Retrouver mon téléphone » : une seule sonnerie dans l'application ([Sonnerie]), pour l'ordre d'Igor comme pour la
 * montre. Lu dans les sources : ce qui tient à Android (le son, l'écran) ne s'essaie que sur un vrai téléphone.
 */
class SonnerieUniqueTest {
    private val sources = File("src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.toList()
    private fun texte(nom: String) = sources.single { it.name == nom }.readText()

    @Test fun unSeulLecteurSurLeFluxDeLAlarme() {
        // Le flux de l'alarme : la sonnerie, et l'alarme de la maison (autre chose : elle ne fait pas retrouver l'appareil).
        assertEquals(setOf("Sonnerie.kt", "AlarmeMaison.kt"), sources.filter { "USAGE_ALARM" in it.readText() }.map { it.name }.toSet())
        // Le volume de l'alarme n'est pris que par la sonnerie.
        assertEquals(listOf("Sonnerie.kt"), sources.filter { "VolumeAlarme.prends(" in it.readText() }.map { it.name })
        assertEquals(1, Regex("""MediaPlayer\(\)""").findAll(texte("Sonnerie.kt")).count())
    }

    @Test fun lOrdreEtLaMontrePassentParLaMemeSonnerie() {
        val ordres = texte("Orders.kt")
        assertTrue("DeviceOrder.Ring -> Sonnerie.sonne(" in ordres)
        assertTrue("DeviceOrder.Silence -> Sonnerie.arrete(" in ordres)
        assertFalse("object Ringer" in ordres)
        val montre = texte("TrouverMontre.kt")
        assertTrue("Sonnerie.sonne(c, CauseSonnerie.MONTRE)" in montre)
        assertFalse("MediaPlayer" in montre)
    }

    @Test fun laMinuterieEstPoseeAvantLaLecture() {
        val s = texte("Sonnerie.kt")
        val minuterie = s.indexOf("main.postDelayed(fin, duree)")
        assertTrue(minuterie > 0)
        assertTrue(minuterie < s.indexOf("MediaPlayer()"))
        assertTrue(minuterie < s.indexOf("VolumeAlarme.prends("))
        assertTrue(minuterie < s.indexOf("NePasDeranger.leve(c)"))
    }

    @Test fun leBoutonDeLaNotificationEstToujoursLa() {
        val n = texte("Notices.kt")
        val debut = n.indexOf("fun sonnerie(")
        val corps = n.substring(debut, n.indexOf("fun cancelRinging("))
        // Le bouton est ajouté avant et hors du choix « plein écran » : Android peut refuser l'écran, jamais le bouton.
        assertTrue(corps.indexOf(".addAction(0, bouton, arret)") in 1 until corps.indexOf("if (pleinEcran)"))
        assertTrue(".setFullScreenIntent(ecran, true)" in corps)
    }

    @Test fun nePasDerangerEtLeVolumeSontRemisAuDemarrage() {
        val app = texte("Explorer.kt")
        assertTrue("VolumeAlarme.remetSiBesoin(ctx)" in app)
        assertTrue("NePasDeranger.remetSiBesoin(ctx)" in app)
        // Le filtre d'avant est écrit sur le disque avant d'être changé.
        val s = texte("Sonnerie.kt")
        assertTrue(s.indexOf(".commit()) return") in 1 until s.indexOf("nm.setInterruptionFilter(NePasDerangerRegles.POSE.android)"))
    }

    @Test fun laPositionDemandeeNeVaPasDansLesJournaux() {
        val p = texte("PositionDemande.kt")
        assertFalse(Regex("""\bLog\.|println\(|Journal\.""").containsMatchIn(p))
    }
}
