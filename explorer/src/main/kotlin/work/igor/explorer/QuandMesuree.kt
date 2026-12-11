package work.igor.explorer

import android.view.View

/**
 * [action] dès que la vue a sa taille : tout de suite si elle l'a déjà, sinon à sa première mise en page. Un cadrage
 * demandé avant (la carte vient d'être créée) était perdu : la caméra restait sur la France entière (défaut du
 * 11 décembre 2026).
 */
internal fun View.quandMesuree(action: () -> Unit) {
    if (width > 0 && height > 0) { action(); return }
    addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
        override fun onLayoutChange(v: View, g: Int, h: Int, d: Int, b: Int, ag: Int, ah: Int, ad: Int, ab: Int) {
            if (v.width <= 0 || v.height <= 0) return
            v.removeOnLayoutChangeListener(this)
            action()
        }
    })
}
