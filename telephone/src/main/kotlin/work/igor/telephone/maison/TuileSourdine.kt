package work.igor.telephone.maison

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import work.igor.telephone.R

/**
 * La tuile rapide « Igor · Sourdine » (croquis 167, S5) : allumée tant qu'Igor est en sourdine ; un toucher le met en
 * sourdine (jusqu'au prochain réveil) ou le réveille. Téléphone verrouillé : il est déverrouillé d'abord.
 */
class TuileSourdine : TileService() {
    override fun onStartListening() {
        // Relu au plus une fois par minute : la relecture redessine la tuile, qui se relit sinon sans fin.
        MaisonTelephone.relisSiVieux(this)
        dessine()
    }

    override fun onClick() {
        val agir = {
            val active = MaisonTelephone.etat.value?.sourdine != null
            MaisonTelephone.sourdine(this, !active) { rafraichit(this) }
        }
        if (isLocked) unlockAndRun { agir() } else agir()
    }

    private fun dessine() {
        val t = qsTile ?: return
        val e = MaisonTelephone.etat.value
        t.label = "Igor"
        if (android.os.Build.VERSION.SDK_INT >= 29) t.subtitle = when {
            e == null -> "Sourdine"
            e.sourdine != null -> "Sourdine"
            else -> "À l'écoute"
        }
        t.icon = Icon.createWithResource(this, R.drawable.ic_igor)
        t.state = when {
            e == null -> Tile.STATE_UNAVAILABLE
            e.sourdine != null -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        t.updateTile()
    }

    companion object {
        /** Redemande à Android de relire la tuile (l'état a changé). */
        fun rafraichit(ctx: Context) {
            runCatching { requestListeningState(ctx.applicationContext, ComponentName(ctx.applicationContext, TuileSourdine::class.java)) }
        }
    }
}
