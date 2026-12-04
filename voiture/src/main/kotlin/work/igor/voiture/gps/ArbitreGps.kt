package work.igor.voiture.gps

import work.igor.voiture.PositionVoiture
import work.igor.voiture.SourceGps

/**
 * Ce qu'une position porte en plus du lieu, pour la donner à Android : la précision (mètres), la vitesse (mètres par
 * seconde), le cap (degrés depuis le nord), l'altitude (mètres), et son âge à l'arrivée (une position relayée a déjà
 * voyagé).
 */
data class DetailGps(
    val precision: Double? = null, val vitesse: Double? = null, val cap: Double? = null, val altitude: Double? = null,
    val ageMs: Long = 0,
) {
    companion object { val AUCUN = DetailGps() }
}

/** La position choisie et ses détails. */
data class ChoixGps(val position: PositionVoiture, val detail: DetailGps)

/**
 * L'arbitre de la position de l'autoradio (conception du 4 décembre 2026, § 3.7) : le GPS USB s'il a une position de
 * moins de 5 s ; sinon le relais du téléphone (30 s au plus) ; sinon rien, et l'autoradio reprend son propre GPS.
 *
 * Les heures (`PositionVoiture.a` et `maintenant`) sont celles de l'arrivée de la position, sur l'horloge de l'appareil.
 * Pas d'aller-retour : une position du téléphone plus ancienne que la dernière du GPS USB n'est jamais reprise (la
 * voiture reculerait), et une position périmée ne redevient jamais fraîche. Une position « dans le futur » (l'horloge
 * de l'autoradio a été remise à l'heure) n'est pas fraîche.
 */
class ArbitreGps(
    private val usbFraisMs: Long = 5_000,
    private val relaisFraisMs: Long = 30_000,
    private val avanceMs: Long = 5_000,
) {
    private var usb: ChoixGps? = null
    private var relais: ChoixGps? = null

    @Synchronized fun usb(p: PositionVoiture, detail: DetailGps = DetailGps.AUCUN) {
        usb = ChoixGps(p.copy(source = SourceGps.Usb), detail)
    }

    @Synchronized fun relais(p: PositionVoiture, detail: DetailGps = DetailGps.AUCUN) {
        relais = ChoixGps(p.copy(source = SourceGps.Telephone), detail)
    }

    /** Le récepteur est débranché, ou le GPS USB arrêté. */
    @Synchronized fun oublieUsb() { usb = null }

    /** Le relais est arrêté, ou le GPS de l'autoradio a repris la main. */
    @Synchronized fun oublieRelais() { relais = null }

    /** La position à écrire, ou null : on rend la main au GPS de l'autoradio. */
    fun choisit(maintenant: Long): PositionVoiture? = choix(maintenant)?.position

    @Synchronized fun choix(maintenant: Long): ChoixGps? {
        // L'horloge a reculé : ce que le GPS USB a daté « plus tard » ne vaut plus rien, et ne doit pas barrer le relais.
        if (usb?.let { it.position.a - maintenant > avanceMs } == true) usb = null
        if (relais?.let { it.position.a - maintenant > avanceMs } == true) relais = null
        usb?.takeIf { maintenant - it.position.a < usbFraisMs }?.let { return it }
        // Jusqu'à 30 s comprises, comme le relais l'a toujours fait (`RelayPolicy.release`).
        val r = relais?.takeIf { maintenant - it.position.a <= relaisFraisMs } ?: return null
        val dernierUsb = usb?.position?.a
        if (dernierUsb != null && r.position.a <= dernierUsb) return null
        return r
    }
}
