package work.igor.voiture.ecrans.parler

import kotlin.math.abs

/*
 * Le PCM 16 bits mono lu par `AudioRecord` pour « Parler à Igor » sur l'autoradio : la crête de chaque lecture (sur
 * l'échelle de `getMaxAmplitude`, pour la jauge et la fin de phrase), le passage à 16 kHz, et l'en-tête du WAV envoyé au
 * site (qui accepte `audio/wav` 16 kHz mono, comme celui de son propre navigateur). Sans Android : essayé sur la JVM.
 */
object Pcm {
    /** La fréquence du fichier envoyé. */
    const val FREQUENCE = 16_000
    const val ENTETE = 44

    /** La crête des [n] premiers échantillons, de 0 à 32 767. */
    fun crete(tampon: ShortArray, n: Int): Int {
        var c = 0
        for (i in 0 until n.coerceIn(0, tampon.size)) {
            val v = abs(tampon[i].toInt())
            if (v > c) c = v
        }
        return c.coerceAtMost(32_767)
    }

    /** L'en-tête WAV (RIFF, PCM 16 bits mono) de [octets] octets de données à [frequence] Hz. */
    fun entete(octets: Int, frequence: Int = FREQUENCE): ByteArray {
        val b = java.nio.ByteBuffer.allocate(ENTETE).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(36 + octets).put("WAVE".toByteArray(Charsets.US_ASCII))
        b.put("fmt ".toByteArray(Charsets.US_ASCII)).putInt(16).putShort(1).putShort(1).putInt(frequence).putInt(frequence * 2)
            .putShort(2).putShort(16)
        b.put("data".toByteArray(Charsets.US_ASCII)).putInt(octets)
        return b.array()
    }
}

/**
 * Le passage de [entree] Hz à [sortie] Hz par décimation par moyenne : chaque échantillon rendu est la moyenne des
 * échantillons reçus pendant sa durée. Simple (pas de filtre), assez pour la voix envoyée à la transcription. Le groupe
 * commencé continue d'un tampon au suivant.
 */
class Reechantillonneur(private val entree: Int, private val sortie: Int = Pcm.FREQUENCE) {
    private var lus = 0L
    private var rendus = 0L
    private var somme = 0L
    private var nombre = 0

    fun passe(tampon: ShortArray, n: Int): ShortArray {
        val m = n.coerceIn(0, tampon.size)
        if (entree == sortie) return tampon.copyOf(m)
        val sortis = ShortArray((m.toLong() * sortie / entree + 2).toInt())
        var k = 0
        for (i in 0 until m) {
            somme += tampon[i]
            nombre++
            lus++
            // L'échantillon rendu n° [rendus] couvre les reçus jusqu'à (rendus + 1) × entree / sortie.
            if (lus * sortie >= (rendus + 1) * entree) {
                sortis[k++] = (somme / nombre).toInt().toShort()
                rendus++
                somme = 0
                nombre = 0
            }
        }
        return sortis.copyOf(k)
    }
}
