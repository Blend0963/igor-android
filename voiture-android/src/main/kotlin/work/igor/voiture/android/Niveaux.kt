package work.igor.voiture.android

/**
 * Les appels d'Android qui n'existent qu'à partir d'un niveau d'API, décidés ici d'après le niveau réel
 * (`Build.VERSION.SDK_INT`). Un autoradio qui affiche « Android 13 » est souvent un Android 10 ou 11 : on ne croit
 * que le niveau, jamais le nom.
 */
object Niveaux {
    const val Q = 29
    const val S = 31
    const val TIRAMISU = 33

    /** Android 12 et plus : le Bluetooth se demande à l'usage. Avant : accordé à l'installation, rien à demander. */
    fun permissionsBluetooth(sdk: Int): List<String> =
        if (sdk >= S) listOf("android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH_SCAN") else emptyList()

    /** Android 13 et plus : l'écriture BLE qui porte ses octets (`writeCharacteristic(c, octets, type)`, `writeDescriptor(d, octets)`). */
    fun ecritureBleAvecOctets(sdk: Int): Boolean = sdk >= TIRAMISU

    /** Android 13 et plus : `getParcelableExtra(nom, classe)`. */
    fun extraType(sdk: Int): Boolean = sdk >= TIRAMISU

    /** Android 13 et plus : un récepteur inscrit par le code dit s'il est ouvert aux autres (`RECEIVER_EXPORTED`). */
    fun recepteurDeclare(sdk: Int): Boolean = sdk >= TIRAMISU

    /** Android 10 et plus : le service au premier plan porte son type (« appareil connecté »). */
    fun serviceType(sdk: Int): Boolean = sdk >= Q
}
