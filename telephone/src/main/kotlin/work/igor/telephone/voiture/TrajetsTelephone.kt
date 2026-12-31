package work.igor.telephone.voiture

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.voiture.LieuNomme
import work.igor.commun.voiture.NomsTrajet
import work.igor.commun.DeviceRules
import work.igor.commun.explorer.guidage.SourceGuidage
import work.igor.commun.voiture.FileTrajets
import work.igor.commun.voiture.FinTrajet
import work.igor.commun.voiture.PartTelephone
import work.igor.commun.voiture.ResumeTrajet
import work.igor.telephone.MainActivity
import work.igor.telephone.Notices
import work.igor.telephone.R
import work.igor.telephone.Site
import work.igor.telephone.Store

/*
 * La fin d'un trajet en voiture, côté téléphone (croquis 147, B) : la part du téléphone (tracé, distance, arrivée,
 * péages estimés) part au carnet des trajets par une file gardée (sans réseau, rien n'est perdu). Les notifications :
 * « Trajet terminé ? » (Terminer, Je repars), « Trajet enregistré » (la liste ; « Plein fait » est à l'autoradio),
 * « Reprendre le trajet ? » ; la grande image est la carte du tracé (igor-geo), sinon le tracé dessiné par le téléphone. Décidé par [FinTrajetLink] (ou,
 * sans voiture choisie, à la fin du guidage). Le téléphone seulement :
 * ni la tablette, ni l'autoradio (qui envoie sa propre part). Jamais Home Assistant, le mur ni la mémoire.
 */
object TrajetsTelephone {
    private const val PREFS = "igor-trajets-telephone"
    private const val CLE = "file"
    internal const val CANAL = "trajets"
    /** La proposition de reprise s'efface seule au bout de 10 min. */
    private const val REPRISE_MS = 10 * 60_000L
    private const val CARTE_MS = 12_000L
    private const val PEAGES_MS = 12_000L
    private const val NOMS_MS = 6_000L
    /** Monte à chaque envoi reçu par le site : le carnet ouvert se relit (et montre la fiche d'un trajet tout juste fini). */
    val envoyes = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** L'écran demandé par la notification : « plein », « ticket », « liste » ou « fin » (« Fin de trajet », croquis 154). */
    const val EXTRA = "igor.trajets"

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val verrou = Mutex()

    private fun file(ctx: Context): FileTrajets {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return FileTrajets({ p.getString(CLE, null) }, { v -> p.edit().apply { if (v == null) remove(CLE) else putString(CLE, v) }.apply() })
    }

    /** Au démarrage de l'application : le guidage rend ses parts ici, et ce qui attendait repart. */
    fun branche(ctx: Context) {
        val app = ctx.applicationContext
        SourceGuidage.finDeTrajet = { part -> recoit(app, part) }
        envoie(app)
        PeageBadge.envoie(app)
    }

    private fun telephone(ctx: Context) = DeviceRules.phoneActions(runCatching { Store(ctx).role }.getOrNull())

    /** La part d'un trajet guidé sans suivi du téléphone (pas de voiture choisie) : comme une fin enregistrée. */
    private fun recoit(ctx: Context, part: PartTelephone) = enregistre(ctx, part, remplace = null, n = synchronized(this) { ++tour })

    /** Le rang de la dernière décision : une notification en retard (la carte attendue) ne passe pas devant une plus récente. */
    private var tour = 0

    /** Ce que décide le suivi des trajets du téléphone ([FinTrajetLink]). */
    fun suite(ctx: Context, s: FinTrajet.Suite) {
        val n = synchronized(this) { ++tour }
        when (s) {
            is FinTrajet.Suite.Enregistre -> enregistre(ctx, s.part, s.remplace, n)
            is FinTrajet.Suite.Demande -> portee.launch { notifie(ctx, nomme(ctx, s.apercu), question = true, n = n) }
            FinTrajet.Suite.Retire -> runCatching { NotificationManagerCompat.from(ctx).cancel(Notices.TRAJET_ID) }
            FinTrajet.Suite.ProposeReprise -> proposeReprise(ctx)
        }
    }

    private fun enregistre(ctx: Context, part: PartTelephone, remplace: String?, n: Int) {
        if (!telephone(ctx)) return
        portee.launch {
            val part = nomme(ctx, peages(ctx, part))
            // L'appareil a pu être oublié pendant l'attente du prix : plus rien à ranger.
            if (runCatching { Store(ctx).saved }.getOrNull() == null) return@launch
            val gardee = verrou.withLock { file(ctx).ajoute(part, remplace) }
            if (gardee) notifie(ctx, part, question = false, n = n)
            else runCatching { NotificationManagerCompat.from(ctx).cancel(Notices.TRAJET_ID) }
            envoie(ctx)
            PeageBadge.envoie(ctx)
        }
    }

    /** Un trajet sur voie rapide : les péages du chemin entier, une dernière fois (la sortie a pu suivre de peu). Sans réponse : ceux déjà connus. */
    private suspend fun peages(ctx: Context, part: PartTelephone): PartTelephone {
        if (!part.peagesADemander) return part
        val geo = runCatching { Site.client(ctx)?.geo() }.getOrNull() ?: return part
        return work.igor.commun.voiture.Peages.complete(part, withTimeoutOrNull(PEAGES_MS) { work.igor.commun.voiture.Peages.demande(geo, part.trace, finie = true) })
    }

    fun retireReprise(ctx: Context) { runCatching { NotificationManagerCompat.from(ctx).cancel(Notices.TRAJET_REPRISE_ID) } }

    /** Envoie ce qui attend (au démarrage, à chaque fin de trajet). */
    fun envoie(ctx: Context) {
        if (!telephone(ctx)) return
        portee.launch {
            verrou.withLock {
                val porte = runCatching { Site.client(ctx)?.porte() }.getOrNull() ?: return@withLock
                runCatching { file(ctx).envoie(porte) }.getOrNull()?.takeIf { it > 0 }?.let { envoyes.value = envoyes.value + 1 }
            }
        }
    }

    /** L'appareil est oublié : la file (avec ses tracés) est effacée, la notification retirée. */
    fun oublie(ctx: Context) {
        runCatching { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }
        PeageBadge.oublie(ctx)
        runCatching { NotificationManagerCompat.from(ctx).cancel(Notices.TRAJET_ID) }
        retireReprise(ctx)
    }

    internal fun canal(ctx: Context): NotificationManager {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Trajets", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "La fin d'un trajet en voiture : distance, durée, péages ; « Trajet terminé ? »."
            setSound(null, null)
        })
        return nm
    }

    private fun ouvre(ctx: Context, quoi: String, code: Int) = PendingIntent.getActivity(
        ctx, code, Intent(ctx, MainActivity::class.java).putExtra(EXTRA, quoi).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun geste(ctx: Context, action: String, code: Int) = PendingIntent.getBroadcast(
        ctx, code, FinTrajetLink.intent(ctx, action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * « Trajet enregistré » ou « Trajet terminé ? » ([question] : « Terminer », « Je repars ») ; « Plein fait » est à
     * l'autoradio, plus ici (demande du 20 décembre 2026). La grande image : le tracé dessiné par le téléphone.
     */
    /** Les derniers noms trouvés (bouts du tracé arrondis à 100 m), pour ne pas les redemander à l'enregistrement. */
    @Volatile private var noms: Pair<String, Pair<String?, String?>>? = null

    /**
     * Les noms du départ et de l'arrivée qui manquent (trajet sans guidage, ou guidage pas arrivé) : « Maison » à moins
     * de 300 m de la maison, sinon la ville (la rue dans la même ville) que donne igor-geo (`car_limit`, TomTom) ; 6 s
     * au plus. Sans clé TomTom ni réseau : sans nom, comme avant.
     */
    private suspend fun nomme(ctx: Context, part: PartTelephone): PartTelephone {
        if (part.depart != null && part.arrivee != null) return part
        val a = part.trace.firstOrNull() ?: return part
        val b = part.trace.last()
        val cle = "%.3f,%.3f,%.3f,%.3f".format(java.util.Locale.ROOT, a.lat, a.lon, b.lat, b.lon)
        noms?.takeIf { it.first == cle }?.let { return NomsTrajet.complete(part, it.second.first, it.second.second) }
        val m = FinTrajetLink.maison
        fun chez(p: PointGeo) = m != null && Geodesie.distance(m, p) <= FinTrajet.MAISON_M
        val geo = runCatching { Site.client(ctx)?.geo() }.getOrNull()
        suspend fun lieu(p: PointGeo): LieuNomme? = if (geo == null || chez(p)) null else withTimeoutOrNull(NOMS_MS) {
            runCatching { NomsTrajet.lis(geo.appel("car_limit", buildJsonObject { put("latitude", p.lat); put("longitude", p.lon) })) }.getOrNull()
        }
        val (la, lb) = coroutineScope { val x = async { lieu(a) }; val y = async { lieu(b) }; x.await() to y.await() }
        val n = NomsTrajet.noms(la, lb, departMaison = chez(a), arriveeMaison = chez(b))
        noms = cle to n
        return NomsTrajet.complete(part, n.first, n.second)
    }

    /** La dernière carte reçue, pour ne pas la redemander entre « Trajet terminé ? » et « Trajet enregistré ». */
    @Volatile private var carte: Pair<Int, android.graphics.Bitmap>? = null

    /**
     * La carte du tracé (igor-geo, fond sombre de Mapbox, le jeton reste au serveur) ; sinon le tracé dessiné par le
     * téléphone sur fond uni (sans jeton Mapbox, sans réseau, ou après 12 s).
     */
    private suspend fun image(ctx: Context, part: PartTelephone): android.graphics.Bitmap? {
        val cle = part.trace.hashCode()
        carte?.takeIf { it.first == cle }?.let { return it.second }
        val octets = withTimeoutOrNull(CARTE_MS) { runCatching { Site.client(ctx)?.carteTrace(part.trace) }.getOrNull() }
        val b = octets?.let { runCatching { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
        if (b != null) { carte = cle to b; return b }
        return runCatching { ImageTrace.dessine(part.trace) }.getOrNull()
    }

    private suspend fun notifie(ctx: Context, part: PartTelephone, question: Boolean, n: Int) {
        if (!Notices.allowed(ctx)) return
        canal(ctx)
        val texte = listOfNotNull(ResumeTrajet.ligne(part), ResumeTrajet.argent(part)).joinToString("\n")
        val b = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle(if (question) "Trajet terminé ?" else "Trajet enregistré")
            .setContentText(ResumeTrajet.ligne(part))
            .setContentIntent(ouvre(ctx, "liste", 4701))
            .setOnlyAlertOnce(true)
        val image = image(ctx, part)
        if (synchronized(this) { n != tour }) return
        if (image != null) b.setLargeIcon(image).setStyle(NotificationCompat.BigPictureStyle().bigPicture(image).bigLargeIcon(null as android.graphics.Bitmap?).setSummaryText(texte))
        else b.setStyle(NotificationCompat.BigTextStyle().bigText(texte))
        if (question) {
            b.addAction(0, "Terminer", geste(ctx, FinTrajetLink.TERMINER, 4703))
            b.addAction(0, "Je repars", geste(ctx, FinTrajetLink.REPARS, 4704))
            b.setAutoCancel(false)
        } else {
            b.setAutoCancel(true)
        }
        try { NotificationManagerCompat.from(ctx).notify(Notices.TRAJET_ID, b.build()) } catch (_: SecurityException) {}
    }

    /** « Reprendre le trajet ? » : remonté en voiture juste après « Terminer » (scénario 11). */
    private fun proposeReprise(ctx: Context) {
        if (!telephone(ctx) || !Notices.allowed(ctx)) return
        canal(ctx)
        val n = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(R.drawable.ic_igor)
            .setContentTitle("Reprendre le trajet ?")
            .setContentText("Le trajet vient d'être terminé : celui-ci peut le continuer.")
            .addAction(0, "Reprendre", geste(ctx, FinTrajetLink.REPRENDRE, 4705))
            .setTimeoutAfter(REPRISE_MS)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(ctx).notify(Notices.TRAJET_REPRISE_ID, n) } catch (_: SecurityException) {}
    }
}
