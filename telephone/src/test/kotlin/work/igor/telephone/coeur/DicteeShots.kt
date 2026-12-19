package work.igor.telephone.coeur

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.EtatDictee
import work.igor.commun.coeur.Fil
import work.igor.commun.coeur.MemoireFil
import work.igor.commun.coeur.MessageFil
import work.igor.commun.coeur.ModeFil
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.SorteNote
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Demande 13 : le bandeau de la dictée au téléphone, à la place de la saisie, dans un fil et dans une liste. Le texte
 * qui s'écrit : la partie confirmée en clair, le reste en pâle ; avant le premier mot ; pendant la transcription.
 */
class DicteeShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    private val zone = ZoneId.of("Europe/Paris")
    private val maintenant = ZonedDateTime.of(2026, 12, 11, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val fil = Fil("f1", "Garage", ModeFil.FIL, MemoireFil.SEULE, null, listOf(
        MessageFil(true, "Quand est la prochaine révision de la voiture ?", maintenant - 600_000),
        MessageFil(false, "La révision des 60 000 km est à faire avant la fin du mois.", maintenant - 590_000),
    ))

    @androidx.compose.runtime.Composable private fun filDicte(d: EtatDictee, niveau: Float = 0.7f) = FilVue(FilEtat("f1", fil = fil, dicteeEnCours = true), FilActions(onDicter = {}), maintenant, zone,
        dictee = VueDictee(d, niveau, reduit = true))

    @Test fun filDicteeTexte() = paparazzi.snapshot {
        filDicte(EtatDictee.Ecoute("Rappelle-moi demain matin d'appeler le garage pour la révision", "Rappelle-moi demain matin d'appeler"))
    }

    @Test fun filDicteeAttente() = paparazzi.snapshot { filDicte(EtatDictee.Ecoute(), niveau = 0.1f) }

    @Test fun filDicteeTranscrit() = paparazzi.snapshot { filDicte(EtatDictee.Transcrit("Rappelle-moi demain matin d'appeler le garage"), niveau = 0f) }

    @Test fun filDicteeLongue() = paparazzi.snapshot {
        val t = "Alors pour le week-end il faudrait penser à réserver le restaurant pour samedi soir, vérifier la météo pour la balade " +
            "en forêt dimanche matin, et aussi rappeler à tout le monde de prendre des chaussures de marche et un imperméable au cas où"
        filDicte(EtatDictee.Ecoute(t, t.substring(0, 150)))
    }

    @Test fun listeDictee() = paparazzi.snapshot {
        val corps = "# Courses\n- [ ] lait\n- [x] beurre\n- [ ] pain"
        val courses = Note("note-courses", "anna", false, SorteNote.LISTE, "Courses", corps, emptyList(), false, NiveauIgor.FERMEE, false, 3,
            maintenant - 86_400_000, maintenant - 300_000, "telephone", false)
        NotesVue(NotesEtat(notes = listOf(courses), ouverte = courses.id, dictee = true), NotesActions(), maintenant, zone,
            dictee = VueDictee(EtatDictee.Ecoute("deux litres de lait et du", "deux litres de lait"), 0.6f, reduit = true))
    }
}
