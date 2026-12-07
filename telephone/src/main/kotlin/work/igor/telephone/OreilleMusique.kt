package work.igor.telephone

import android.content.Context
import android.os.SystemClock
import org.tensorflow.lite.Interpreter
import work.igor.commun.musique.SonClasse
import work.igor.commun.musique.YamnetClasses
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * L'oreille d'Igor pendant une écoute (croquis 83) : le petit modèle YAMNet (`assets/yamnet.tflite`, 4 Mo, licence
 * Apache 2.0) dit, deux fois par seconde, si la dernière seconde entendue est de la parole ou de la musique. Il est
 * nourri par le fil de lecture du micro ([EnregistreurPcm], le son déjà ramené à 16 kHz) et tourne sur son propre fil,
 * à part : une analyse encore en cours fait sauter la suivante, le micro n'attend jamais. Rien ne quitte l'appareil, rien
 * n'est gardé : le tampon est en mémoire et oublié à [ferme]. Une erreur (modèle absent, bibliothèque refusée par la
 * puce) éteint l'oreille sans gêner l'écoute.
 *
 * Non essayé sur le vrai téléphone ni sur l'autoradio : le modèle a été essayé sur l'ordinateur, sur des sons fabriqués
 * (un morceau synthétique : musique 98 % ; bruit et silence : 3 % au plus). Le temps d'une analyse sur la puce de
 * l'autoradio n'est pas connu (quelques dizaines de millisecondes attendues).
 */
class OreilleMusique(private val context: Context, private val entendu: (SonClasse) -> Unit) {
    private val fenetre = FloatArray(ECHANTILLONS)
    private var ecrits = 0
    private var depuis = 0
    private val debut = SystemClock.elapsedRealtime()
    private val occupe = AtomicBoolean(false)
    @Volatile private var fermee = false
    private val fil: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "igor-oreille").apply { isDaemon = true } }
    /** Sur le fil de l'oreille seulement. */
    private var modele: Interpreter? = null

    /** Appelé par le fil du micro : [n] échantillons à 16 kHz. */
    fun nourrit(s: ShortArray, n: Int) {
        if (fermee) return
        for (i in 0 until n) {
            fenetre[ecrits % ECHANTILLONS] = s[i] / 32768f
            ecrits++
        }
        depuis += n
        if (ecrits < ECHANTILLONS || depuis < PAS) return
        depuis = 0
        if (!occupe.compareAndSet(false, true)) return
        // La seconde entendue, dans l'ordre.
        val copie = FloatArray(ECHANTILLONS)
        val tete = ecrits % ECHANTILLONS
        System.arraycopy(fenetre, tete, copie, 0, ECHANTILLONS - tete)
        System.arraycopy(fenetre, 0, copie, ECHANTILLONS - tete, tete)
        val a = SystemClock.elapsedRealtime() - debut
        try {
            fil.execute { try { analyse(copie, a) } finally { occupe.set(false) } }
        } catch (_: Exception) {
            occupe.set(false)
        }
    }

    private fun analyse(son: FloatArray, a: Long) {
        if (fermee) return
        val m = modele ?: try {
            Interpreter(charge(), Interpreter.Options().setNumThreads(1)).also { modele = it }
        } catch (_: Throwable) {
            fermee = true
            return
        }
        val sortie = Array(1) { FloatArray(YamnetClasses.NOMBRE) }
        try {
            m.run(son, sortie)
        } catch (_: Throwable) {
            fermee = true
            return
        }
        if (fermee) return
        YamnetClasses.resume(sortie[0], a)?.let(entendu)
    }

    private fun charge(): MappedByteBuffer = context.assets.openFd(MODELE).use { fd ->
        FileInputStream(fd.fileDescriptor).use { flux -> flux.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength) }
    }

    /** L'écoute finie : plus rien n'est analysé, le modèle est libéré sur son fil. */
    fun ferme() {
        fermee = true
        runCatching { fil.execute { modele?.close(); modele = null } }
        fil.shutdown()
    }

    companion object {
        const val MODELE = "yamnet.tflite"
        /** 0,975 s à 16 kHz : l'entrée de YAMNet. */
        const val ECHANTILLONS = 15_600
        /** Une analyse toutes les demi-secondes. */
        const val PAS = 8_000
    }
}
