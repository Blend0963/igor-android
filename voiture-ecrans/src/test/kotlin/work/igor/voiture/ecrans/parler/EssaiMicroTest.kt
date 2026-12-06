package work.igor.voiture.ecrans.parler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** L'essai du micro de l'autoradio (Réglages → Igor → Tester le micro) : les calculs et les mots, sans Android. */
class EssaiMicroTest {
    @Test fun `la crete et la moyenne quadratique d'un tampon, sur les n premiers echantillons`() {
        val m = MesureTampon()
        m.ajoute(shortArrayOf(100, -200, 50, 9999), 3)
        assertEquals(200, m.crete)
        // √((100² + 200² + 50²) / 3) = √17 500 ≈ 132
        assertEquals(132, m.moyenne)
        assertEquals(3, m.echantillons)
        m.ajoute(shortArrayOf(-300), 1)
        assertEquals(300, m.crete)
        assertEquals(4, m.echantillons)
    }

    @Test fun `le plus bas des short ne deborde pas`() {
        val m = MesureTampon()
        m.ajoute(shortArrayOf(Short.MIN_VALUE), 1)
        assertEquals(32_767, m.crete)
        assertEquals(32_767, m.moyenne)
    }

    @Test fun `un tampon vide ne donne rien`() {
        val m = MesureTampon()
        m.ajoute(ShortArray(10), 0)
        assertEquals(0, m.crete)
        assertEquals(0, m.moyenne)
        assertEquals(0, m.echantillons)
    }

    @Test fun `le classement d'une crete`() {
        assertEquals(Classe.Muet, EssaiMicro.classe(0))
        assertEquals(Classe.Muet, EssaiMicro.classe(39))
        assertEquals(Classe.TresFaible, EssaiMicro.classe(40))
        assertEquals(Classe.TresFaible, EssaiMicro.classe(249))
        assertEquals(Classe.Faible, EssaiMicro.classe(250))
        assertEquals(Classe.Bon, EssaiMicro.classe(1_000))
    }

    @Test fun `les noms courts et longs des sources`() {
        assertEquals("MIC", EssaiMicro.court(EssaiMicro.MIC))
        assertEquals("VR", EssaiMicro.court(EssaiMicro.VOICE_RECOGNITION))
        assertEquals("VC", EssaiMicro.court(EssaiMicro.VOICE_COMMUNICATION))
        assertEquals("VOICE_COMMUNICATION", EssaiMicro.nom(EssaiMicro.VOICE_COMMUNICATION))
        assertEquals("source 42", EssaiMicro.nom(42))
        assertEquals(listOf(0, 1, 6, 7, 5, 9), EssaiMicro.SOURCES)
    }

    @Test fun `une ligne refusee, une ligne mesuree, une ligne rendue muette`() {
        val refus = LigneEssaiMicro(EssaiMicro.UNPROCESSED, 48_000, Lecteur.AudioRecord, refus = "non initialisé")
        assertEquals(listOf("UNPROCESSED", "AudioRecord 48 kHz", "–", "–", "refusé (non initialisé)"), EssaiMicro.cellules(refus))
        val bonne = LigneEssaiMicro(EssaiMicro.MIC, 16_000, Lecteur.AudioRecord, crete = 2_310, moyenne = 410)
        assertEquals(listOf("MIC", "AudioRecord 16 kHz", "2310", "410", "bon"), EssaiMicro.cellules(bonne))
        val muette = LigneEssaiMicro(EssaiMicro.MIC, 16_000, Lecteur.MediaRecorder, crete = 0, muetParAndroid = true)
        assertEquals(listOf("MIC", "MediaRecorder 16 kHz", "0", "–", "muet · rendu muet par Android"), EssaiMicro.cellules(muette))
    }

    @Test fun `la raison courte d'un refus`() {
        assertEquals("setAudioSource failed.", EssaiMicro.raison("RuntimeException", "setAudioSource failed."))
        assertEquals("IllegalStateException", EssaiMicro.raison("IllegalStateException", null))
        assertEquals(40, EssaiMicro.raison("X", "a".repeat(100)).length)
        assertEquals("lecture : ERROR_INVALID_OPERATION", EssaiMicro.erreurLecture(-3))
        assertEquals("lecture : ERROR_DEAD_OBJECT", EssaiMicro.erreurLecture(-6))
        assertEquals("lecture : -42", EssaiMicro.erreurLecture(-42))
    }

    @Test fun `le meilleur essai - le plus fort, ni refuse ni rendu muet`() {
        val l = listOf(
            LigneEssaiMicro(EssaiMicro.DEFAULT, 16_000, Lecteur.AudioRecord, crete = 80),
            LigneEssaiMicro(EssaiMicro.MIC, 16_000, Lecteur.AudioRecord, crete = 9_000, muetParAndroid = true),
            LigneEssaiMicro(EssaiMicro.CAMCORDER, 48_000, Lecteur.AudioRecord, refus = "non initialisé"),
            LigneEssaiMicro(EssaiMicro.VOICE_RECOGNITION, 48_000, Lecteur.AudioRecord, crete = 1_200),
        )
        assertEquals(l[3], EssaiMicro.meilleur(l))
        assertEquals("Le plus fort : VOICE_RECOGNITION, AudioRecord 48 kHz (crête 1200).", EssaiMicro.resume(l))
        assertNull(EssaiMicro.meilleur(l.take(1).map { it.copy(crete = 10) }))
        assertEquals("Aucune source n'entend : toutes muettes ou refusées.", EssaiMicro.resume(l.take(1).map { it.copy(crete = 10) }))
    }

    @Test fun `l'appareil en tete, sans rien de personnel`() {
        assertEquals("Android SDK 29 · UNISOC · UIS7862", EssaiMicro.appareil(29, "UNISOC", "UIS7862"))
    }

    @Test fun `le diagnostic discret de Parler a Igor`() {
        assertEquals("MIC · crête 87 · max 240", EssaiMicro.diagnostic(EssaiMicro.MIC, 87, 240, 1.0, emptyList()))
        assertEquals(
            "MIC · crête 87 · max 240 · gain ×6 · refusé : VC (muet)",
            EssaiMicro.diagnostic(EssaiMicro.MIC, 87, 240, 6.0, listOf(EssaiMicro.VOICE_COMMUNICATION to "muet")),
        )
        assertEquals("aucune source · refusé : VC (muet), MIC (start failed.)",
            EssaiMicro.diagnostic(null, 0, 0, null, listOf(7 to "muet", 1 to "start failed.")))
    }
}
