package work.igor.telephone

import android.app.Activity
import android.os.Build
import android.view.animation.DecelerateInterpolator

/*
 * Défaut 16 : l'écran de démarrage d'Android (Android 12 et plus : le fond et l'icône d'Igor, dessinés par le
 * système) disparaissait d'un coup quand l'application dessinait sa première image. Ici il s'efface en un fondu court
 * ([SpecOuverture.FONDU_DUREE]). Le système n'appelle ceci qu'une fois l'application prête : l'accueil est déjà dessiné
 * dessous, le fondu ne retarde pas l'ouverture. Animations d'Android supprimées : il est retiré tout de suite.
 * Avant Android 12 il n'y a pas d'écran de démarrage du système (seulement le fond du thème) : rien à faire.
 */
fun installeFonduDemarrage(activity: Activity) {
    if (Build.VERSION.SDK_INT < 31) return
    runCatching {
        activity.splashScreen.setOnExitAnimationListener { vue ->
            val duree = SpecOuverture.dureeFondu(mouvementsReduits(activity))
            if (duree == 0L) { vue.remove(); return@setOnExitAnimationListener }
            vue.animate().alpha(0f).setDuration(duree).setInterpolator(DecelerateInterpolator())
                .withEndAction { vue.remove() }.start()
        }
    }
}
