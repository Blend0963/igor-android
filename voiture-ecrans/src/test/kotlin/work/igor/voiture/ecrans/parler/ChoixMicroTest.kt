package work.igor.voiture.ecrans.parler

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Le micro de « Parler à Igor » sur l'autoradio : le réglage (source, méthode), sa mémoire, et le PCM écrit en WAV. */
class ChoixMicroTest {
    private val mic = EssaiMicro.MIC
    private val vr = EssaiMicro.VOICE_RECOGNITION
    private val vc = EssaiMicro.VOICE_COMMUNICATION
    private val cam = EssaiMicro.CAMCORDER
    private val def = EssaiMicro.DEFAULT
    private val brut = EssaiMicro.UNPROCESSED

    @Test fun `automatique - MIC, puis VR, puis VC, puis CAMCORDER, puis DEFAULT`() {
        assertEquals(listOf(mic, vr, vc, cam, def), ChoixMicro.sources(SourceMicro.Automatique))
    }

    @Test fun `une source choisie a la main passe seule en premier, puis le reste de l'automatique en secours`() {
        assertEquals(listOf(vc, mic, vr, cam, def), ChoixMicro.sources(SourceMicro.Vc))
        assertEquals(listOf(mic, vr, vc, cam, def), ChoixMicro.sources(SourceMicro.Mic))
        assertEquals(listOf(def, mic, vr, vc, cam), ChoixMicro.sources(SourceMicro.Defaut))
        // Le micro brut n'est pas dans l'automatique : il passe devant, et l'automatique entier suit.
        assertEquals(listOf(brut, mic, vr, vc, cam, def), ChoixMicro.sources(SourceMicro.Brut))
        // Jamais deux fois la même source.
        for (s in SourceMicro.entries) ChoixMicro.sources(s).let { assertEquals(it.distinct(), it) }
    }

    @Test fun `la methode - AudioRecord d'abord en automatique, et l'autre toujours en secours`() {
        assertEquals(listOf(Lecteur.AudioRecord, Lecteur.MediaRecorder), ChoixMicro.lecteurs(MethodeMicro.Automatique))
        assertEquals(listOf(Lecteur.AudioRecord, Lecteur.MediaRecorder), ChoixMicro.lecteurs(MethodeMicro.AudioRecord))
        assertEquals(listOf(Lecteur.MediaRecorder, Lecteur.AudioRecord), ChoixMicro.lecteurs(MethodeMicro.MediaRecorder))
    }

    @Test fun `les choix proposes, dans l'ordre et avec leurs mots`() {
        assertEquals(
            listOf("Automatique", "Micro (MIC)", "Reconnaissance vocale (VR)", "Micro des appels (VC)", "Caméra (CAMCORDER)", "Par défaut (DEFAULT)", "Brut (UNPROCESSED)"),
            SourceMicro.entries.map { it.nom },
        )
        assertEquals(listOf("Automatique", "AudioRecord", "MediaRecorder"), MethodeMicro.entries.map { it.nom })
        for (s in SourceMicro.entries) assertEquals(s, SourceMicro.de(s.mot))
        for (m in MethodeMicro.entries) assertEquals(m, MethodeMicro.de(m.mot))
    }

    @Test fun `la memoire - rien de garde ou un mot inconnu, automatique`() {
        assertEquals(ReglageMicro(), ChoixMicro.reglage(null, null, null))
        assertEquals(ReglageMicro(SourceMicro.Automatique, MethodeMicro.Automatique), ChoixMicro.reglage("???", "???", null))
        assertEquals(ReglageMicro(SourceMicro.Cam, MethodeMicro.MediaRecorder), ChoixMicro.reglage("cam", "mr", null))
    }

    @Test fun `la migration - l'ancien micro des appels allume devient VC, eteint ou absent reste automatique`() {
        assertEquals(ReglageMicro(SourceMicro.Vc), ChoixMicro.reglage(null, null, ancienAppel = "1"))
        assertEquals(ReglageMicro(), ChoixMicro.reglage(null, null, ancienAppel = null))
        assertEquals(ReglageMicro(), ChoixMicro.reglage(null, null, ancienAppel = "0"))
        // Le nouveau réglage, une fois gardé, l'emporte sur l'ancien.
        assertEquals(ReglageMicro(SourceMicro.Mic), ChoixMicro.reglage("mic", null, ancienAppel = "1"))
        assertEquals(ReglageMicro(), ChoixMicro.reglage("auto", null, ancienAppel = "1"))
    }

    @Test fun `la migration dans la memoire - ecrite une fois, l'ancienne cle effacee`() {
        val m = mutableMapOf("micro.appel" to "1")
        val lit = { k: String -> m[k] }
        val ecrit = { k: String, v: String? -> if (v == null) m.remove(k) else m[k] = v; Unit }
        assertEquals(ReglageMicro(SourceMicro.Vc), ChoixMicro.lit(lit, ecrit))
        assertEquals(mapOf("micro.source" to "vc"), m)
        // Relu : le même, sans l'ancienne clé.
        assertEquals(ReglageMicro(SourceMicro.Vc), ChoixMicro.lit(lit, ecrit))
        // Éteint : l'ancienne clé s'efface, rien d'autre.
        val n = mutableMapOf("micro.appel" to "0")
        assertEquals(ReglageMicro(), ChoixMicro.lit({ n[it] }, { k, v -> if (v == null) n.remove(k) else n[k] = v }))
        assertEquals(emptyMap<String, String>(), n)
        // Un choix gardé.
        ChoixMicro.garde(ReglageMicro(SourceMicro.Brut, MethodeMicro.AudioRecord), ecrit)
        assertEquals(mapOf("micro.source" to "brut", "micro.methode" to "ar"), m)
        assertEquals(ReglageMicro(SourceMicro.Brut, MethodeMicro.AudioRecord), ChoixMicro.lit(lit, ecrit))
    }

    @Test fun `l'en-tete WAV - RIFF, 16 kHz, mono, 16 bits, et les tailles`() {
        val e = Pcm.entete(32_000)
        assertEquals(44, e.size)
        fun mot(i: Int) = String(e, i, 4, Charsets.US_ASCII)
        fun u32(i: Int) = (e[i].toInt() and 0xFF) or ((e[i + 1].toInt() and 0xFF) shl 8) or ((e[i + 2].toInt() and 0xFF) shl 16) or ((e[i + 3].toInt() and 0xFF) shl 24)
        fun u16(i: Int) = (e[i].toInt() and 0xFF) or ((e[i + 1].toInt() and 0xFF) shl 8)
        assertEquals("RIFF", mot(0))
        assertEquals(36 + 32_000, u32(4))
        assertEquals("WAVE", mot(8))
        assertEquals("fmt ", mot(12))
        assertEquals(16, u32(16))
        assertEquals(1, u16(20)) // PCM
        assertEquals(1, u16(22)) // mono
        assertEquals(16_000, u32(24))
        assertEquals(32_000, u32(28)) // octets par seconde
        assertEquals(2, u16(32)) // octets par échantillon
        assertEquals(16, u16(34)) // bits
        assertEquals("data", mot(36))
        assertEquals(32_000, u32(40))
    }

    @Test fun `la crete d'un tampon, sur l'echelle de getMaxAmplitude, sur les n premiers echantillons`() {
        assertEquals(0, Pcm.crete(ShortArray(10), 10))
        assertEquals(812, Pcm.crete(shortArrayOf(10, -812, 300, 30_000), 3))
        assertEquals(32_767, Pcm.crete(shortArrayOf(Short.MIN_VALUE), 1))
        assertEquals(0, Pcm.crete(shortArrayOf(5), -1))
    }

    @Test fun `48 kHz rendus en 16 kHz - la moyenne de chaque groupe de trois`() {
        val r = Reechantillonneur(48_000)
        assertArrayEquals(shortArrayOf(2, 20, -3), r.passe(shortArrayOf(1, 2, 3, 10, 20, 30, -3, -3, -3), 9))
        // D'un tampon à l'autre, le groupe commencé continue.
        val s = Reechantillonneur(48_000)
        assertArrayEquals(shortArrayOf(2), s.passe(shortArrayOf(1, 2, 3, 100, 200), 5))
        assertArrayEquals(shortArrayOf(200), s.passe(shortArrayOf(300, 9), 2))
    }

    @Test fun `une seconde, quelle que soit la frequence ouverte, donne 16 000 echantillons`() {
        for (f in listOf(16_000, 44_100, 48_000)) {
            val r = Reechantillonneur(f)
            var n = 0
            repeat(10) { n += r.passe(ShortArray(f / 10) { 1000 }, f / 10).size }
            assertEquals("à $f Hz", 16_000, n)
        }
        // À 16 kHz, rien ne change.
        assertArrayEquals(shortArrayOf(7, -7, 3), Reechantillonneur(16_000).passe(shortArrayOf(7, -7, 3, 99), 3))
    }

    @Test fun `le diagnostic sous la jauge dit la methode et la frequence`() {
        assertEquals("AR · VC · 16 kHz · crête 812 · max 3020", EssaiMicro.diagnostic(vc, 812, 3020, null, emptyList(), Lecteur.AudioRecord, 16_000))
        assertEquals("MR · VR · 16 kHz · crête 0 · max 0 · refusé : MIC (muet)",
            EssaiMicro.diagnostic(vr, 0, 0, 1.0, listOf(mic to "muet"), Lecteur.MediaRecorder, 16_000))
        assertEquals("AR · MIC · 44,1 kHz · crête 5 · max 9", EssaiMicro.diagnostic(mic, 5, 9, null, emptyList(), Lecteur.AudioRecord, 44_100))
    }
}
