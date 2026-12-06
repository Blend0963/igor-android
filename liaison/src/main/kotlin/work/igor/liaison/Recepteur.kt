package work.igor.liaison

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import work.igor.commun.liaison.DemandeLiaison
import work.igor.commun.liaison.LiaisonContrat
import work.igor.commun.liaison.ResultatLiaison

/**
 * Le seul composant ouvert : il n'accepte que les expéditeurs qui ont la permission de signature
 * `work.igor.permission.LIAISON` (l'application Igor signée de la même clé ; le manifeste l'exige). Ordres ALLUME et
 * CONNECTE (liaison commun : LiaisonContrat) ; la réponse dans le résultat de la diffusion ordonnée.
 */
class Recepteur : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != LiaisonContrat.ACTION) return
        val d = LiaisonContrat.lis(i.getStringExtra(LiaisonContrat.EXTRA_ORDRE), i.getStringExtra(LiaisonContrat.EXTRA_ADRESSE))
        val app = c.applicationContext
        val attente = goAsync()
        var rendu = false
        fun rend(r: ResultatLiaison) {
            if (rendu) return
            rendu = true
            Log.i(TAG, Journal.ligne(d, r))
            Dernier.note(app, d, r)
            attente.resultCode = LiaisonContrat.REPONDU
            attente.resultData = r.mot
            attente.finish()
        }
        try {
            when (d) {
                DemandeLiaison.Allume -> rend(Bluetooth.allume(app))
                is DemandeLiaison.Connecte -> Bluetooth.connecte(app, d.adresse, ::rend)
                is DemandeLiaison.Refus -> rend(d.resultat)
            }
        } catch (e: Exception) {
            rend(ResultatLiaison.Erreur)
        }
    }

    private companion object { const val TAG = "IgorLiaison" }
}

/** Le dernier ordre et son résultat (jamais l'adresse), pour l'écran d'état. */
object Dernier {
    private fun prefs(c: Context) = c.getSharedPreferences("liaison", Context.MODE_PRIVATE)

    fun note(c: Context, d: DemandeLiaison, r: ResultatLiaison) {
        val ordre = when (d) { DemandeLiaison.Allume -> "Allumer le Bluetooth"; is DemandeLiaison.Connecte -> "Se connecter à la voiture"; is DemandeLiaison.Refus -> "Ordre refusé" }
        prefs(c).edit().putString("ordre", ordre).putString("resultat", r.mot).putLong("a", System.currentTimeMillis()).apply()
    }

    fun lis(c: Context): Triple<String, ResultatLiaison, Long>? {
        val p = prefs(c)
        val o = p.getString("ordre", null) ?: return null
        val r = ResultatLiaison.de(p.getString("resultat", null)) ?: return null
        return Triple(o, r, p.getLong("a", 0))
    }
}
