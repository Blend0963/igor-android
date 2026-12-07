package work.igor.telephone

import android.media.MediaRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.ecrans.parler.ReglageMicro
import work.igor.voiture.ecrans.parler.SourceMicro

/** Le micro de « Parler à Igor » : la source, et ce qui se passe quand rien n'est entendu, sur l'autoradio et ailleurs. */
class MicroTest {
    @Test fun `l'autoradio suit son reglage, le telephone garde la reconnaissance vocale`() {
        assertEquals(
            listOf(MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_RECOGNITION, MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MediaRecorder.AudioSource.CAMCORDER, MediaRecorder.AudioSource.DEFAULT),
            Micro.sources(autoradio = true),
        )
        val vc = ReglageMicro(SourceMicro.Vc)
        assertEquals(MediaRecorder.AudioSource.VOICE_COMMUNICATION, Micro.sources(autoradio = true, reglage = vc).first())
        // Le téléphone garde la reconnaissance vocale, quel que soit le réglage (il est celui de l'autoradio).
        assertEquals(listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION), Micro.sources(autoradio = false, reglage = vc))
        assertEquals(MediaRecorder.AudioSource.UNPROCESSED, SourceMicro.Brut.numero)
    }

    @Test fun `sur l'autoradio, jamais de clavier - reecouter ou fermer`() {
        val s = Micro.repli(autoradio = true, raison = "Je n'ai rien entendu.")
        assertTrue(s is AskState.Failed)
        assertEquals("Je n'ai rien entendu. Touchez l'œil pour réécouter, ou glissez vers le bas pour fermer.", (s as AskState.Failed).reason)
        assertEquals(AskState.Typing(""), Micro.repli(autoradio = false, raison = "Je n'ai rien entendu."))
    }

    @Test fun `le cercle du seuil (la fente) est le seuil de la voix, sur l'echelle des barres`() {
        // Le plancher d'une voix (700 au téléphone, 300 sur l'autoradio) sur l'échelle logarithmique de 250 à 20 000.
        assertEquals(0.235f, Micro.seuil(autoradio = false), 0.01f)
        assertTrue(Micro.seuil(autoradio = true) < Micro.seuil(autoradio = false))
        assertTrue(Micro.seuil(autoradio = true) > 0f)
    }

    @Test fun `la musique s'ecoute par le micro brut, jamais par celui des appels`() {
        for (autoradio in listOf(true, false)) {
            val s = Micro.sourcesMusique(autoradio)
            assertEquals(listOf(MediaRecorder.AudioSource.UNPROCESSED, MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.VOICE_RECOGNITION), s)
            // L'annulation d'écho et la réduction du bruit des appels effaceraient la musique des haut-parleurs.
            assertTrue(MediaRecorder.AudioSource.VOICE_COMMUNICATION !in s)
        }
    }

    @Test fun `une source muete est remplacee par la suivante`() {
        // 1,2 s sans le moindre son, et une autre source à essayer : on change.
        assertTrue(Micro.changer(1_200, 0, 1))
        // Un souffle presque nul (crête sous 40) est muet aussi : l'autoradio rendait 3 ou 20 sans voix.
        assertTrue(Micro.changer(1_200, 3, 1))
        assertTrue(Micro.changer(1_200, Micro.MUET_MAX - 1, 1))
        // Trop tôt, un vrai son entendu (même faible), ou plus rien à essayer : on garde.
        assertEquals(false, Micro.changer(1_100, 0, 1))
        assertEquals(false, Micro.changer(5_000, Micro.MUET_MAX, 1))
        assertEquals(false, Micro.changer(5_000, 150, 1))
        assertEquals(false, Micro.changer(5_000, 0, 0))
        assertEquals(40, Micro.MUET_MAX)
    }

    @Test fun `les numeros des sources de l'essai sont ceux d'Android`() {
        assertEquals(MediaRecorder.AudioSource.DEFAULT, work.igor.voiture.ecrans.parler.EssaiMicro.DEFAULT)
        assertEquals(MediaRecorder.AudioSource.MIC, work.igor.voiture.ecrans.parler.EssaiMicro.MIC)
        assertEquals(MediaRecorder.AudioSource.CAMCORDER, work.igor.voiture.ecrans.parler.EssaiMicro.CAMCORDER)
        assertEquals(MediaRecorder.AudioSource.VOICE_RECOGNITION, work.igor.voiture.ecrans.parler.EssaiMicro.VOICE_RECOGNITION)
        assertEquals(MediaRecorder.AudioSource.VOICE_COMMUNICATION, work.igor.voiture.ecrans.parler.EssaiMicro.VOICE_COMMUNICATION)
        assertEquals(MediaRecorder.AudioSource.UNPROCESSED, work.igor.voiture.ecrans.parler.EssaiMicro.UNPROCESSED)
    }
}
