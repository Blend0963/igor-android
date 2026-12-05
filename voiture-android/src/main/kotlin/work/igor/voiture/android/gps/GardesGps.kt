package work.igor.voiture.android.gps

import android.app.PendingIntent

/**
 * Les gardes de version du GPS USB, sans Android autour, pour les essayer sur les deux niveaux : un autoradio qui
 * affiche « Android 13 » tourne souvent sur Android 10 ou 11. (Celles de la position fictive, `Location.isMock` et
 * `ProviderProperties` à partir de l'API 31, sont écrites sur place dans `PositionFictive` : lint ne les suit que là.)
 */
internal object GardesGps {
    /** La demande d'accès USB : Android y écrit sa réponse, donc modifiable, ce qui se dit à partir d'Android 12 (API 31). */
    fun drapeauxAcces(sdk: Int): Int = if (sdk >= 31) PendingIntent.FLAG_MUTABLE else 0

    /** `registerReceiver` avec « exporté ou non » : à partir d'Android 13 (API 33). */
    fun ecouteDeclaree(sdk: Int): Boolean = sdk >= 33

    /**
     * La réponse à la demande d'accès ([GpsUsb.ACTION_ACCES]) vise-t-elle bien ce paquet, comme celle que l'application
     * a préparée ? Avant Android 13 (ou sur un faux « Android 13 »), l'écoute ne peut pas se dire « non exportée ».
     */
    fun accesPourNous(paquetDeLIntention: String?, nous: String): Boolean = paquetDeLIntention == nous
}
