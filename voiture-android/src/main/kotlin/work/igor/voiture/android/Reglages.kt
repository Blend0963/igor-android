package work.igor.voiture.android

import work.igor.voiture.Memoire

/** Comment joindre l'adaptateur : AUTO suit le type qu'Android lui connaît (appareils associés). */
enum class Lien { AUTO, CLASSIQUE, BLE }

/** L'adaptateur ELM327 choisi. L'adresse ne sort jamais de l'appareil (ni journal, ni envoi). */
data class Adaptateur(val adresse: String, val nom: String?, val ble: Boolean, val associe: Boolean = true, val lien: Lien = Lien.AUTO) {
    /** Les adaptateurs ELM327 s'annoncent « Vgate iCar Pro », « V-LINK », « OBDII », « ELM327 »… */
    val ressembleObd: Boolean get() = nom?.let { NOM_OBD.containsMatchIn(it) } == true

    private companion object { val NOM_OBD = Regex("obd|elm|vgate|v-?link|icar|vlink|konnwei|vepro", RegexOption.IGNORE_CASE) }
}

/** Les réglages de la voiture, lus et écrits par clé dans une [Memoire] (les préférences sur l'autoradio). */
class Reglages(val memoire: Memoire) {
    private fun bool(cle: String, defaut: Boolean) = memoire.lit(cle)?.let { it == "1" } ?: defaut
    private fun pose(cle: String, v: Boolean) = memoire.ecrit(cle, if (v) "1" else "0")

    /** Cet appareil a le rôle « autoradio » : écrit par l'application quand le site le dit. Faux : rien ne démarre. */
    var autoradio: Boolean get() = bool(AUTORADIO, false); set(v) = pose(AUTORADIO, v)
    /** Allumé d'origine : la lecture est faite pour tourner seule dans la voiture. */
    var demarrageAuto: Boolean get() = bool(DEMARRAGE, true); set(v) = pose(DEMARRAGE, v)
    /** Allumé d'origine : la tâche de secours qui relance la lecture toutes les 15 min (autoradios sans annonce de démarrage). */
    var filet: Boolean get() = bool(FILET, true); set(v) = pose(FILET, v)
    /** Coupé d'origine : un autoradio s'éteint avec le contact, la voiture n'est donc jamais interrogée garée. */
    var moteurAllumeSeulement: Boolean get() = bool(MOTEUR, false); set(v) = pose(MOTEUR, v)
    /** Coupé d'origine : seulement pour un autoradio avec un récepteur GPS sur son port USB. */
    var gpsUsb: Boolean get() = bool(GPS_USB, false); set(v) = pose(GPS_USB, v)
    /** Le nom de la voiture dans les envois (1 à 40 caractères). */
    var nomVoiture: String get() = memoire.lit(NOM)?.takeIf { it.isNotBlank() } ?: "Voiture"; set(v) = memoire.ecrit(NOM, v.trim().take(40).ifEmpty { null })
    /** Le protocole choisi (nom de `ObdProtocol`), null : automatique. */
    var protocole: String? get() = memoire.lit(PROTOCOLE); set(v) = memoire.ecrit(PROTOCOLE, v)
    /** Le dernier protocole qui a répondu (nom de `ObdProtocol`) : essayé d'abord la fois suivante. */
    var dernierProtocole: String? get() = memoire.lit(DERNIER_PROTOCOLE); set(v) = memoire.ecrit(DERNIER_PROTOCOLE, v)

    var adaptateur: Adaptateur?
        get() {
            val adresse = memoire.lit(ADRESSE)?.takeIf { it.isNotBlank() } ?: return null
            val lien = memoire.lit(LIEN)?.let { l -> Lien.entries.firstOrNull { it.name == l } } ?: Lien.AUTO
            return Adaptateur(adresse, memoire.lit(NOM_ADAPTATEUR), ble = lien == Lien.BLE, lien = lien)
        }
        set(a) {
            memoire.ecrit(ADRESSE, a?.adresse)
            memoire.ecrit(NOM_ADAPTATEUR, a?.nom)
            memoire.ecrit(LIEN, a?.lien?.name)
        }

    companion object {
        const val AUTORADIO = "voiture.autoradio"
        const val DEMARRAGE = "voiture.demarrage"
        const val FILET = "voiture.filet"
        const val MOTEUR = "voiture.moteur"
        const val GPS_USB = "voiture.gps-usb"
        const val NOM = "voiture.nom"
        const val PROTOCOLE = "obd.protocole"
        const val DERNIER_PROTOCOLE = "obd.dernier-protocole"
        const val ADRESSE = "adaptateur.adresse"
        const val NOM_ADAPTATEUR = "adaptateur.nom"
        const val LIEN = "adaptateur.lien"
        /** L'empreinte des derniers défauts mis dans la file : les mêmes ne repartent pas à chaque démarrage. */
        const val DEFAUTS = "voiture.defauts"
    }
}
