package work.igor.telephone.socle

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import work.igor.commun.liaison.LiaisonContrat
import work.igor.commun.liaison.OrdreLiaison
import work.igor.commun.liaison.ResultatLiaison

/**
 * Igor Liaison vue du téléphone (contrat : commun, LiaisonContrat) : est-elle là, et prête ; un ordre et sa réponse ;
 * le dernier résultat, pour l'écran des capacités (jamais l'adresse).
 */
object Liaison {
    enum class Etat {
        /** Absente de ce téléphone. */
        Absente,
        /** Présente, mais pas de la même publication (autre signature) ou la permission pas accordée à Igor. */
        NonAutorisee,
        Prete,
    }

    fun etat(c: Context): Etat {
        val pm = c.packageManager
        if (runCatching { pm.getPackageInfo(LiaisonContrat.PAQUET, 0) }.isFailure) return Etat.Absente
        // La même clé (jamais un ordre ni l'adresse de la voiture à une autre application du même nom), et la permission.
        val memeCle = pm.checkSignatures(c.packageName, LiaisonContrat.PAQUET) == PackageManager.SIGNATURE_MATCH
        val permise = c.checkSelfPermission(LiaisonContrat.PERMISSION) == PackageManager.PERMISSION_GRANTED
        // Liaison doit l'avoir aussi : l'ordre n'est remis qu'à un récepteur qui l'a (une ancienne Liaison ne la demande pas).
        val liaisonPermise = pm.checkPermission(LiaisonContrat.PERMISSION, LiaisonContrat.PAQUET) == PackageManager.PERMISSION_GRANTED
        return if (memeCle && permise && liaisonPermise) Etat.Prete else Etat.NonAutorisee
    }

    /** Un ordre ; [retour] (fil principal) reçoit le résultat, ou null si Liaison n'a pas répondu (absente, arrêtée). */
    fun envoie(c: Context, ordre: OrdreLiaison, adresse: String?, retour: (ResultatLiaison?) -> Unit) {
        if (etat(c) != Etat.Prete) { retour(null); return }
        // receiverPermission : seul un récepteur qui a la permission de signature reçoit l'ordre (et l'adresse).
        val i = Intent(LiaisonContrat.ACTION)
            .setComponent(ComponentName(LiaisonContrat.PAQUET, LiaisonContrat.RECEPTEUR))
            // Liaison jamais ouverte depuis son installation : Android la tient « arrêtée » ; l'ordre la réveille quand même.
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            .putExtra(LiaisonContrat.EXTRA_ORDRE, ordre.mot)
        if (adresse != null) i.putExtra(LiaisonContrat.EXTRA_ADRESSE, adresse)
        val reponse = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val r = if (resultCode == LiaisonContrat.REPONDU) ResultatLiaison.de(resultData) else null
                note(c, ordre, r)
                retour(r)
            }
        }
        try {
            c.sendOrderedBroadcast(i, LiaisonContrat.PERMISSION, reponse, Handler(Looper.getMainLooper()), LiaisonContrat.PAS_DE_REPONSE, null, null)
        } catch (e: Exception) {
            retour(null)
        }
    }

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("igor-capacites", Context.MODE_PRIVATE)

    private fun note(c: Context, ordre: OrdreLiaison, r: ResultatLiaison?) {
        prefs(c).edit().putString("liaison-ordre", ordre.mot).putString("liaison-resultat", r?.mot ?: "")
            .putLong("liaison-a", System.currentTimeMillis()).apply()
    }

    /** Le dernier ordre, son résultat (null : pas de réponse) et son heure ; null s'il n'y en a pas eu. */
    fun dernier(c: Context): Triple<OrdreLiaison, ResultatLiaison?, Long>? {
        val p = prefs(c)
        val o = OrdreLiaison.de(p.getString("liaison-ordre", null)) ?: return null
        return Triple(o, ResultatLiaison.de(p.getString("liaison-resultat", null)), p.getLong("liaison-a", 0))
    }
}
