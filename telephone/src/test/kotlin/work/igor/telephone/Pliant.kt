package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import com.android.resources.Density

/**
 * Les gabarits d'un téléphone pliant (écran extérieur, déplié, moitié d'écran partagé), 420 dpi.
 * Avec la variable d'environnement IGOR_PLIANT (exterieur, deplie, partage), toutes les captures du
 * téléphone sont refaites à cette taille, pour les relire (jamais enregistrées comme références).
 */
object Pliant {
    val EXTERIEUR = DeviceConfig.PIXEL_5.copy(screenWidth = 904, screenHeight = 2316, xdpi = 420, ydpi = 420, density = Density.create(420))
    val DEPLIE = DeviceConfig.PIXEL_5.copy(screenWidth = 1812, screenHeight = 2176, xdpi = 420, ydpi = 420, density = Density.create(420))
    val PARTAGE = DeviceConfig.PIXEL_5.copy(screenWidth = 900, screenHeight = 2176, xdpi = 420, ydpi = 420, density = Density.create(420))

    /** Le gabarit demandé par IGOR_PLIANT à la place d'un gabarit de téléphone ; les autres (tablette, autoradio) restent. */
    fun ou(c: DeviceConfig): DeviceConfig {
        val p = when (System.getenv("IGOR_PLIANT")) { "exterieur" -> EXTERIEUR; "deplie" -> DEPLIE; "partage" -> PARTAGE; else -> return c }
        if (c.screenWidth != 1080) return c
        val long = c.screenHeight > 2400
        return p.copy(screenHeight = if (long) c.screenHeight * p.screenWidth / 1080 else p.screenHeight, nightMode = c.nightMode)
    }
}
