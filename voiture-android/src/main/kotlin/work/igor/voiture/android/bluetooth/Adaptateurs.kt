package work.igor.voiture.android.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import kotlinx.coroutines.CancellationException
import work.igor.voiture.EtatLiaison
import work.igor.voiture.Masque
import work.igor.voiture.android.Adaptateur
import work.igor.voiture.android.Lien
import work.igor.voiture.android.Voiture

/** Les adaptateurs déjà associés à l'autoradio, et l'essai de l'un d'eux. */
object Adaptateurs {
    /** Sans recherche ; vide si le Bluetooth manque, est éteint ou n'est pas permis. */
    @SuppressLint("MissingPermission")
    fun associes(c: Context): List<Adaptateur> {
        if (!Liaisons.permis(c)) return emptyList()
        val bluetooth = c.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return runCatching { bluetooth.bondedDevices.orEmpty() }.getOrDefault(emptySet()).map {
            val ble = it.type == BluetoothDevice.DEVICE_TYPE_LE
            Adaptateur(it.address, runCatching { it.name }.getOrNull(), ble = ble, associe = true, lien = if (ble) Lien.BLE else Lien.AUTO)
        }.sortedByDescending { it.ressembleObd }
    }

    /** Ouvre la liaison, demande son nom à l'adaptateur (`ATI`) et referme ; rend une phrase à montrer. */
    suspend fun essaie(c: Context, a: Adaptateur): String {
        if (Liaisons.place.prise || Voiture.etat.value.liaison in setOf(EtatLiaison.Connexion, EtatLiaison.Recherche, EtatLiaison.Scan, EtatLiaison.Lecture)) {
            return "La lecture se connecte déjà à un adaptateur : arrêtez-la pour en essayer un autre."
        }
        val liaison = try { Liaisons.cree(c, a, Voiture.journal) } catch (e: Exception) { return e.message ?: "Bluetooth indisponible" }
        return try {
            liaison.ouvre()
            liaison.ecrit("ATI\r".toByteArray(Charsets.US_ASCII))
            val reponse = StringBuilder()
            var tours = 0
            while (!reponse.contains('>') && tours++ < 6) reponse.append(liaison.lit(500).toString(Charsets.ISO_8859_1))
            phrase(reponse.toString())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Échec : ${Masque.nettoie(e.message ?: "pas de réponse")}"
        } finally {
            liaison.ferme()
        }
    }

    /** Ce que l'adaptateur a répondu à `ATI`, en une phrase. */
    fun phrase(reponse: String): String {
        val nom = reponse.substringBefore('>').lines().map { it.trim() }.lastOrNull { it.isNotEmpty() && !it.equals("ATI", ignoreCase = true) }
        return when {
            nom == null -> "L'adaptateur est joint, mais il ne répond pas."
            nom.contains("ELM", ignoreCase = true) -> "Adaptateur trouvé : ${nom.take(40)}."
            else -> "Un appareil répond (${Masque.nettoie(nom).take(40)}), mais ce n'est pas un ELM327."
        }
    }
}
