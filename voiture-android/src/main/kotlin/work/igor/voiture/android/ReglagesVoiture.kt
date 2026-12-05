package work.igor.voiture.android

import android.content.Context
import android.os.SystemClock
import work.igor.voiture.Horloge
import work.igor.voiture.Memoire

/**
 * Les réglages et les caches de la voiture (adaptateur, protocole, mesures rapides et lentes, « moteur allumé
 * seulement », démarrage automatique, GPS USB, trajet en cours), par clé, dans des préférences à part. Elles sont
 * dans le stockage lisible avant le déverrouillage de l'appareil : la lecture démarre avec l'autoradio, écran
 * verrouillé compris. Aucun secret ici.
 */
class ReglagesVoiture(c: Context) : Memoire {
    private val prefs = c.applicationContext.createDeviceProtectedStorageContext().getSharedPreferences(FICHIER, Context.MODE_PRIVATE)

    /** Les réglages nommés, par-dessus les mêmes clés. */
    val reglages = Reglages(this)

    override fun lit(cle: String): String? = prefs.getString(cle, null)

    override fun ecrit(cle: String, valeur: String?) {
        prefs.edit().apply { if (valeur == null) remove(cle) else putString(cle, valeur) }.apply()
    }

    private companion object { const val FICHIER = "voiture" }
}

/** L'heure de l'appareil (elle peut être fausse hors ligne) et le temps écoulé depuis son démarrage, veille comprise. */
object HorlogeAndroid : Horloge {
    override fun maintenant(): Long = System.currentTimeMillis()
    override fun ecoule(): Long = SystemClock.elapsedRealtime()
}
