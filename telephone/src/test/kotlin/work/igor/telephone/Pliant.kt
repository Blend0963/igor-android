package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import com.android.resources.Density

/**
 * Les gabarits du Pixel 10 Pro Fold (écran extérieur 1080 × 2364, intérieur 2076 × 2152, moitié d'écran partagé), 420 dpi.
 * Avec la variable d'environnement IGOR_PLIANT (exterieur, deplie, partage), toutes les captures du
 * téléphone sont refaites à cette taille, pour les relire (jamais enregistrées comme références).
 */
object Pliant {
    val EXTERIEUR = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2364, xdpi = 420, ydpi = 420, density = Density.create(420))
    val DEPLIE = DeviceConfig.PIXEL_5.copy(screenWidth = 2076, screenHeight = 2152, xdpi = 420, ydpi = 420, density = Density.create(420))
    val PARTAGE = DeviceConfig.PIXEL_5.copy(screenWidth = 1030, screenHeight = 2152, xdpi = 420, ydpi = 420, density = Density.create(420))

    /** Le gabarit demandé par IGOR_PLIANT à la place d'un gabarit de téléphone ; les autres (tablette, autoradio) restent. */
    fun ou(c: DeviceConfig): DeviceConfig {
        // IGOR_DEFILE=<px> : toutes les pages s'ouvrent déjà défilées, sur un écran court (elles ont de quoi défiler), pour
        // relire chaque page EN COURS de défilement sous son élément fixe (jamais enregistré comme référence).
        val defile = System.getenv("IGOR_DEFILE")?.toIntOrNull() ?: 0
        work.igor.theme.DefilementDeDepart.px = defile
        if (defile > 0 && c.screenWidth == 1080) return c.copy(screenHeight = 1300)
        val p = when (System.getenv("IGOR_PLIANT")) { "exterieur" -> EXTERIEUR; "deplie" -> DEPLIE; "partage" -> PARTAGE; else -> return c }
        if (c.screenWidth != 1080) return c
        val long = c.screenHeight > 2400
        return p.copy(screenHeight = if (long) c.screenHeight * p.screenWidth / 1080 else p.screenHeight, nightMode = c.nightMode)
    }
}
