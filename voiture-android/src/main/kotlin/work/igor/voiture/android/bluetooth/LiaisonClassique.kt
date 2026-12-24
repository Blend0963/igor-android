package work.igor.voiture.android.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import work.igor.voiture.Journal
import work.igor.voiture.Liaison
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import kotlin.concurrent.thread

/** Le Bluetooth classique (port série, SPP). Porté du `ClassicTransport` de l'ancienne application OBD ; les permissions sont vérifiées par l'appelant. */
@SuppressLint("MissingPermission")
class LiaisonClassique(
    private val appareil: BluetoothDevice,
    private val journal: Journal,
    private val fils: FilsBloquants,
) : Liaison {
    private var socket: BluetoothSocket? = null
    private var sortie: OutputStream? = null
    private var tampon = Tampon()
    @Volatile override var ouverte = false
        private set

    private class Fabrique(val nom: String, val cree: (BluetoothDevice) -> BluetoothSocket)

    /**
     * Essaie plusieurs sortes de socket : certains autoradios ne savent pas associer l'adaptateur (pas de fenêtre de
     * code), et beaucoup d'ELM327 acceptent une liaison non sécurisée sans association. Un adaptateur non associé
     * essaie d'abord la non sécurisée, pour ne déclencher aucune demande d'association.
     */
    override suspend fun ouvre() = withContext(Dispatchers.IO) {
        // Jamais deux connexions : un ancien appel encore retenu tient peut-être l'adaptateur
        if (!fils.attendsLaFin(ANCIENNE_MS)) journal.note("L'ancienne connexion Bluetooth tarde à se fermer")
        @Suppress("DEPRECATION")
        runCatching { BluetoothAdapter.getDefaultAdapter()?.cancelDiscovery() }  // la recherche ralentit la liaison

        val securisee = Fabrique("sécurisé") { it.createRfcommSocketToServiceRecord(SPP) }
        val simple = Fabrique("non sécurisé") { it.createInsecureRfcommSocketToServiceRecord(SPP) }
        // Interface cachée dont se servent la plupart des applications OBD : canal 1, sans recherche de service
        val canal1 = Fabrique("canal 1") {
            it.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType).invoke(it, 1) as BluetoothSocket
        }
        val ordre = if (appareil.bondState == BluetoothDevice.BOND_BONDED) listOf(securisee, simple, canal1) else listOf(simple, canal1, securisee)

        var derniere: Exception? = null
        for (f in ordre) {
            val s = try { f.cree(appareil) } catch (e: Exception) { derniere = e; continue }
            try {
                // connect() ignore les interruptions : fermer le socket est la seule façon de l'arrêter
                fils.fais("Connexion", DELAI_CONNEXION_MS, { s.close() }) { s.connect() }
                journal.note("Bluetooth connecté (socket ${f.nom})")
                socket = s
                sortie = s.outputStream
                tampon = Tampon()
                ouverte = true
                ecoute(s, tampon)
                return@withContext
            } catch (e: IOException) {
                fils.ferme { s.close() }
                journal.note("Socket ${f.nom} : échec (${e.javaClass.simpleName})")
                derniere = e
                fils.attendsLaFin(ANCIENNE_MS)
            }
        }
        throw IOException("Connexion Bluetooth impossible : ${derniere?.message}", derniere)
    }

    /** Un fil lit le socket (la lecture bloque) et dépose ce qui arrive ; il s'arrête quand le socket se ferme. */
    private fun ecoute(s: BluetoothSocket, t: Tampon) {
        thread(name = "igor-obd-lecture", isDaemon = true) {
            val bloc = ByteArray(512)
            try {
                val entree = s.inputStream
                while (true) {
                    val n = entree.read(bloc)
                    if (n < 0) break
                    t.depose(bloc.copyOf(n))
                }
            } catch (_: IOException) {
            } finally {
                if (socket === s) ouverte = false
                t.casse(IOException("Liaison Bluetooth fermée"))
            }
        }
    }

    override suspend fun ecrit(octets: ByteArray) {
        val o = sortie ?: throw IOException("Liaison fermée")
        val s = socket
        tampon.vide()
        // Un lien mort pendant le sommeil de l'autoradio peut retenir l'écriture pour toujours
        fils.fais("Écriture", DELAI_ECRITURE_MS, { ouverte = false; s?.close() }) { o.write(octets); o.flush() }
    }

    override suspend fun lit(delaiMs: Long): ByteArray = tampon.prend(delaiMs)

    override fun ferme() {
        ouverte = false
        val s = socket
        socket = null
        sortie = null
        if (s != null) fils.ferme { s.close() }
    }

    private companion object {
        const val DELAI_CONNEXION_MS = 12_000L
        const val DELAI_ECRITURE_MS = 4_000L
        const val ANCIENNE_MS = 5_000L
        val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
