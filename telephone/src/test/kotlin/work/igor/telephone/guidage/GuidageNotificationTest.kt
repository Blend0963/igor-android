package work.igor.telephone.guidage

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import work.igor.commun.guidage.ResumeGuidage
import work.igor.commun.guidage.VeilleVoiture
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Le guidage hors de l'écran, côté application : l'arrêt hors de la voiture, et le bouton « Arrêter » du manifeste. */
@OptIn(ExperimentalCoroutinesApi::class)
class GuidageNotificationTest {
    private val r = ResumeGuidage("Le bureau", "Vers Le bureau")

    @Test fun troisMinutesHorsDeLaVoitureArretentLeGuidage() = runTest {
        val resume = MutableStateFlow<ResumeGuidage?>(null)
        val voiture = MutableStateFlow(true)
        var arrets = 0
        val j = launch { GuidageNotification.veille(resume, voiture, { testScheduler.currentTime }, { arrets++; resume.value = null }) }
        resume.value = r; runCurrent()
        advanceTimeBy(10 * 60_000L)
        assertEquals("dans la voiture, rien ne s'arrête", 0, arrets)
        voiture.value = false
        advanceTimeBy(VeilleVoiture.DELAI_MS - GuidageNotification.PAS_MS)
        assertEquals(0, arrets)
        advanceTimeBy(2 * GuidageNotification.PAS_MS)
        assertEquals(1, arrets)
        j.cancel()
    }

    @Test fun unGuidageCommenceHorsDeLaVoitureContinueTantQuOnAvance() = runTest {
        val resume = MutableStateFlow<ResumeGuidage?>(r.copy(restantM = 5_000.0))
        val voiture = MutableStateFlow(false)
        var arrets = 0
        val j = launch { GuidageNotification.veille(resume, voiture, { testScheduler.currentTime }, { arrets++ }) }
        // À pied : 80 m de moins chaque minute, pendant 50 minutes.
        repeat(50) { advanceTimeBy(60_000); resume.value = resume.value!!.copy(restantM = resume.value!!.restantM!! - 80.0) }
        assertEquals(0, arrets)
        j.cancel()
    }

    @Test fun aPiedVingtMinutesSansAvancerArretentLeGuidage() = runTest {
        val resume = MutableStateFlow<ResumeGuidage?>(null)
        val voiture = MutableStateFlow(false)
        var arrets = 0
        val j = launch { GuidageNotification.veille(resume, voiture, { testScheduler.currentTime }, { arrets++; resume.value = null }) }
        resume.value = r.copy(restantM = 2_000.0); runCurrent()
        advanceTimeBy(5 * 60_000L)
        resume.value = r.copy(restantM = 1_000.0) // a avancé, puis plus rien (oublié dans une poche, sur un banc)
        advanceTimeBy(VeilleVoiture.SANS_PROGRES_MS - GuidageNotification.PAS_MS)
        assertEquals(0, arrets)
        advanceTimeBy(2 * GuidageNotification.PAS_MS)
        assertEquals(1, arrets)
        j.cancel()
    }

    @Test fun aPiedQuatreHeuresAuPlus() = runTest {
        val resume = MutableStateFlow<ResumeGuidage?>(r.copy(restantM = 1_000_000.0))
        val voiture = MutableStateFlow(false)
        var arrets = 0
        val j = launch { GuidageNotification.veille(resume, voiture, { testScheduler.currentTime }, { arrets++; resume.value = null }) }
        var minutes = 0
        while (arrets == 0 && minutes < 5 * 60) {
            advanceTimeBy(60_000); minutes++
            resume.value?.let { resume.value = it.copy(restantM = it.restantM!! - 100.0) }
        }
        assertEquals(1, arrets)
        assertTrue("arrêté vers 4 h ($minutes min)", minutes in 240..241)
        j.cancel()
    }

    @Test fun unNouveauGuidageRepartDeZero() = runTest {
        val resume = MutableStateFlow<ResumeGuidage?>(r)
        val voiture = MutableStateFlow(true)
        var arrets = 0
        val j = launch { GuidageNotification.veille(resume, voiture, { testScheduler.currentTime }, { arrets++ }) }
        runCurrent()
        voiture.value = false
        advanceTimeBy(60_000)
        // Le guidage s'arrête (à l'arrivée) ; un autre commence, téléphone hors de la voiture (à pied) : il continue.
        resume.value = null; runCurrent()
        resume.value = r.copy(destination = "La gare"); runCurrent()
        advanceTimeBy(10 * 60_000L)
        assertEquals(0, arrets)
        j.cancel()
    }

    @Test fun leBoutonArreterEstUnRecepteurPrive() {
        val ns = "http://schemas.android.com/apk/res/android"
        val doc = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(File("src/main/AndroidManifest.xml"))
        val l = doc.getElementsByTagName("receiver")
        val r = (0 until l.length).map { l.item(it) as Element }.single { it.getAttributeNS(ns, "name") == ".guidage.ArretGuidage" }
        assertEquals("false", r.getAttributeNS(ns, "exported"))
        assertTrue(r.getElementsByTagName("intent-filter").length == 0)
    }
}
