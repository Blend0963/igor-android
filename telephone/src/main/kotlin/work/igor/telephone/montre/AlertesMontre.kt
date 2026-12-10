package work.igor.telephone.montre

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import work.igor.commun.montre.Alerte
import work.igor.commun.montre.Formats
import work.igor.commun.montre.LecturesSite
import work.igor.commun.montre.RecuMontre
import work.igor.commun.montre.Seuils
import work.igor.commun.montre.SorteAlerte
import work.igor.commun.montre.alertes
import work.igor.commun.montre.injoignable
import work.igor.commun.montre.nuitCourte
import work.igor.connect.contrat.Etat
import work.igor.connect.contrat.Notifier
import work.igor.telephone.MainActivity
import work.igor.telephone.Notices
import work.igor.telephone.R

/** Une alerte prête à montrer : un titre et une phrase, jamais un diagnostic. */
data class TexteAlerte(val sorte: SorteAlerteMontre, val titre: String, val texte: String)

enum class SorteAlerteMontre { Pouls, Nuit, Seance, Montre }

/** Les phrases des alertes (croquis 84, écran 4), pures. */
object PhrasesAlertes {
    fun pouls(a: Alerte): TexteAlerte {
        val min = ((a.fin - a.debut) / 60_000).toInt()
        return if (a.sorte == SorteAlerte.PoulsHaut)
            TexteAlerte(SorteAlerteMontre.Pouls, "Pouls au repos élevé", "${a.bpm} bpm pendant $min min, sans activité. Tout va bien ?")
        else TexteAlerte(SorteAlerteMontre.Pouls, "Pouls au repos bas", "${a.bpm} bpm pendant $min min, éveillé. Tout va bien ?")
    }

    fun nuit(debut: Long, fin: Long): TexteAlerte =
        TexteAlerte(SorteAlerteMontre.Nuit, "Nuit courte : ${Formats.heures(((fin - debut) / 1000).toInt())}", "Une journée calme vous fera du bien.")

    fun seance(sport: String, distanceM: Double?, dureeS: Int): TexteAlerte = TexteAlerte(
        SorteAlerteMontre.Seance,
        "Séance enregistrée · ${Formats.sport(sport)}" + (distanceM?.takeIf { it >= 100 }?.let { " · ${Formats.km(it)} km" } ?: ""),
        "Durée ${Formats.duree(dureeS)}. Touchez pour l'ouvrir.",
    )

    fun montre(depuisMs: Long): TexteAlerte = TexteAlerte(
        SorteAlerteMontre.Montre, "Montre injoignable depuis ${Formats.heures((depuisMs / 1000).toInt())}", "Bluetooth coupé, ou la montre est loin.",
    )
}

/**
 * Les alertes de la santé, sur le téléphone seulement (et, si vous le voulez, une vibration de la montre) : pouls au
 * repos hors de vos seuils, nuit courte, séance enregistrée, montre injoignable. Elles arrivent à la synchronisation
 * (jusqu'à 15 min de retard). Chaque sorte se coupe dans les réglages de la montre. Sur l'écran verrouillé, seulement
 * « Igor · Santé ».
 */
object AlertesMontre {
    /** Les identifiants de ces notifications : [ALERTES_ID] + la sorte (0 à 3), rangés dans Notices. */
    const val ALERTES_ID = Notices.MONTRE_ALERTES_ID
    const val CANAL = "sante"
    private const val PREFS = "montre-alertes"

    fun recu(ctx: Context, r: RecuMontre) {
        val reg = Montre.reglages(ctx)
        when (r) {
            is RecuMontre.UnJour -> if (reg.alertePouls) {
                val seuils = Montre.cache(ctx).lit("reglages")?.let(LecturesSite::reglages)?.seuils() ?: Seuils()
                val vues = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val maintenant = System.currentTimeMillis()
                alertes(r.jour.points, seuils, enSeance = { false })
                    .filter { maintenant - it.fin < 24 * 3_600_000L }
                    .filter { vues.getLong("pouls", 0) < it.debut }
                    .lastOrNull()?.let { a ->
                        vues.edit().putLong("pouls", a.debut).apply()
                        montre(ctx, PhrasesAlertes.pouls(a))
                    }
            }
            // Seulement ce qui vient de finir : l'historique importé de Gadgetbridge ne sonne pas une fois par nuit.
            is RecuMontre.UneNuit -> if (reg.alerteNuit && recent(r.nuit.fin) && nuitCourte(r.nuit.debut, r.nuit.fin)) montre(ctx, PhrasesAlertes.nuit(r.nuit.debut, r.nuit.fin))
            is RecuMontre.UneSeance -> if (reg.alerteSeance && recent(r.seance.debut + r.seance.dureeS * 1000L)) montre(ctx, PhrasesAlertes.seance(r.seance.sport, r.seance.distanceM, r.seance.dureeS))
            is RecuMontre.UnFit -> {}
        }
    }

    private fun recent(fin: Long) = System.currentTimeMillis() - fin < 24 * 3_600_000L

    /** La montre ne répond plus depuis plus de 2 h : une fois par absence. */
    fun etat(ctx: Context, e: Etat) {
        if (e.connectee || !Montre.reglages(ctx).alerteMontre) return
        val d = e.derniereSynchro ?: return
        val maintenant = System.currentTimeMillis()
        if (!injoignable(d, maintenant)) return
        val vues = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (vues.getLong("injoignable", 0) == d) return
        vues.edit().putLong("injoignable", d).apply()
        montre(ctx, PhrasesAlertes.montre(maintenant - d))
    }

    private fun montre(ctx: Context, t: TexteAlerte) {
        if (Montre.reglages(ctx).vibrer && t.sorte != SorteAlerteMontre.Montre) {
            Montre.ordre(Notifier("alerte-${t.sorte.name.lowercase()}", "Igor", t.titre, t.texte, emptyList(), System.currentTimeMillis()))
        }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CANAL, "Santé", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Les alertes de la montre : pouls au repos, nuit courte, séance, montre injoignable. Jamais un diagnostic."
        })
        val ouvre = PendingIntent.getActivity(ctx, ALERTES_ID, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val public = NotificationCompat.Builder(ctx, CANAL).setSmallIcon(R.drawable.ic_igor).setContentTitle("Igor · Santé").build()
        val n = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_igor)
            .setSubText("Santé")
            .setContentTitle(t.titre)
            .setContentText(t.texte)
            .setStyle(NotificationCompat.BigTextStyle().bigText(t.texte))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setContentIntent(ouvre)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(ALERTES_ID + t.sorte.ordinal, n) }
    }
}
