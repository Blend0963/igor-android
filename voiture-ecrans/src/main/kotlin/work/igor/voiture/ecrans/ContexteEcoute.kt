package work.igor.voiture.ecrans

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf

/** Ce que la barre de la voix sait de l'écran : en roulant, manœuvre proche, et où dire qu'elle rentre. */
class ContexteEcoute(
    val enRoulant: Boolean = true, val manoeuvreProche: Boolean = false, val mouvementsReduits: Boolean = false,
    /** « Arrêté » ou « Annulé » : à laisser 1,5 s dans la pilule ; null : la barre commence à rentrer (les lanceurs reviennent). */
    val onFin: (String?) -> Unit = {},
)

val LocalContexteEcoute = staticCompositionLocalOf { ContexteEcoute() }

/** « Arrêté » ou « Annulé », laissé 1,5 s dans la pilule « Parler à Igor » ; null : son nom. */
val LocalMotParler = compositionLocalOf<String?> { null }
