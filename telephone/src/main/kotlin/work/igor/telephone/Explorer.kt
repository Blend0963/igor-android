package work.igor.telephone

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import work.igor.commun.SiteException
import work.igor.commun.SourceCarte
import work.igor.commun.explorer.IgorDuSite
import work.igor.commun.explorer.SourceGeo
import work.igor.commun.explorer.SourceIgor
import work.igor.commun.explorer.guidage.LectureGuidage
import work.igor.commun.explorer.guidage.SourceGuidage

/**
 * Explorer, la carte (module `explorer`, moteur de Mapbox). Il n'est dans l'APK que si le jeton de téléchargement
 * de Mapbox était là à la construction : on l'ouvre donc par le nom de son activité, et le bouton n'apparaît que s'il existe.
 */
object Explorer {
    const val ACTIVITE = "work.igor.explorer.ExplorerActivity"

    private fun composant(ctx: Context) = ComponentName(ctx.packageName, ACTIVITE)

    fun present(ctx: Context): Boolean = runCatching { ctx.packageManager.getActivityInfo(composant(ctx), 0); true }.getOrDefault(false)

    fun ouvre(ctx: Context) {
        runCatching { ctx.startActivity(Intent().setComponent(composant(ctx)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/**
 * La carte Sport (croquis 95), dans le module `explorer` (Mapbox) : on l'ouvre par le nom de son activité, comme
 * Explorer ; sans le module, [presente] est faux et la page Sport garde sa petite carte. La séance est posée dans
 * [work.igor.commun.sport.SortieOuverte] (même processus) ; l'Intent ne porte que son identifiant.
 */
/** L'application Igor Sport (croquis 149) : son activité vit dans `:explorer`, présente seulement si Mapbox l'était à la construction. */
object IgorSport {
    const val ACTIVITE = "work.igor.explorer.IgorSportActivity"
    private fun composant(ctx: Context) = ComponentName(ctx.packageName, ACTIVITE)

    fun presente(ctx: Context): Boolean = runCatching { ctx.packageManager.getActivityInfo(composant(ctx), 0); true }.getOrDefault(false)

    fun ouvre(ctx: Context): Boolean = runCatching {
        ctx.startActivity(Intent().setComponent(composant(ctx)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    }.getOrDefault(false)
}

object CarteSport {
    private fun composant(ctx: Context) = ComponentName(ctx.packageName, work.igor.commun.sport.CarteSportNoms.ACTIVITE)

    fun presente(ctx: Context): Boolean = runCatching { ctx.packageManager.getActivityInfo(composant(ctx), 0); true }.getOrDefault(false)

    /** Ouvre la séance sur la carte Sport ; faux si la carte n'est pas dans l'application. */
    fun ouvre(ctx: Context, d: work.igor.commun.montre.SeanceDetail, zonesMax: Int?): Boolean {
        if (!presente(ctx)) return false
        work.igor.commun.sport.SortieOuverte.pose(d, zonesMax)
        return runCatching {
            ctx.startActivity(Intent().setComponent(composant(ctx)).putExtra(work.igor.commun.sport.CarteSportNoms.EXTRA_SEANCE, d.seance.id))
            true
        }.getOrDefault(false)
    }

    /** Les vidéos du survol laissées dans le cache (partage interrompu, processus tué) : effacées après 24 h au plus tard. */
    fun nettoie(ctx: Context) {
        val maintenant = System.currentTimeMillis()
        java.io.File(ctx.cacheDir, work.igor.commun.sport.CalendrierVideo.DOSSIER).listFiles()?.forEach { f ->
            if (work.igor.commun.sport.CalendrierVideo.aEffacer(f.lastModified(), maintenant)) f.delete()
        }
    }
}

/** L'application : branche le client du site pour Explorer, ouvert aussi par sa propre icône. */
class IgorApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val ctx = applicationContext
        runCatching { work.igor.theme.Retour.muet = !Store(ctx).vibrations }
        // Une sonnerie (Igor ou la montre) interrompue par la mort du processus : le volume de l'alarme est remis.
        runCatching { VolumeAlarme.remetSiBesoin(ctx) }
        // De même pour « Ne pas déranger », s'il avait été levé le temps de sonner.
        runCatching { NePasDeranger.remetSiBesoin(ctx) }
        // Un enregistrement de la voix laissé par un processus tué en route : au démarrage, aucune écoute n'est en cours,
        // tout ce qui reste est effacé (rien n'est gardé).
        runCatching { ctx.cacheDir.listFiles { f -> f.name.startsWith("voix") && (f.name.endsWith(".wav") || f.name.endsWith(".m4a")) }?.forEach { it.delete() } }
        // Le dossier garage prêté à une autre application (il peut contenir le numéro de série).
        runCatching { work.igor.telephone.voiture.PartageDossier.menage(ctx.cacheDir) }
        // La voiture (plan 7) : de quoi lire l'OBD, suivre les trajets et envoyer à Igor, posé avant que le service démarre
        // (il peut renaître sans écran). Rien n'est ouvert ici.
        work.igor.telephone.voiture.Autoradio.branche(this)
        // Le téléphone en enceinte, et la musique qui suit en voiture : rien n'est ouvert ici.
        work.igor.telephone.musique.EnceinteTelephone.branche(this)
        work.igor.telephone.musique.SuiteVoiture.branche(this)
        // La musique des widgets : elle suit ce qui joue, sans rien ouvrir.
        work.igor.telephone.widgets.MusiqueAccueil.branche(this)
        // L'écouteur de notifications (messages et musique) : Android l'oublie parfois après une mise à jour.
        work.igor.telephone.actions.IgorNotificationListener.rebranche(ctx)
        // Le jeton de la carte : le site d'abord ; sans lui, la copie gardée chiffrée (décision du 11 décembre 2026).
        SourceCarte.demande = {
            val client = Site.client(ctx) ?: throw SiteException(0, "Ouvrez d'abord Igor pour appairer ce téléphone.")
            work.igor.telephone.horsligne.CoffreAppareil.jetonCarte(ctx).obtiens { client.carte() }
        }
        // igor-geo pour Explorer (lieux, itinéraires, transports…, et les tuiles du fond d'Igor, signées).
        // Le client est relu à chaque ouverture : un appairage refait est pris tel quel.
        SourceGeo.ouvre = { Site.client(ctx)?.geo() }
        // Les transports favoris (croquis 161) : l'étoile de la fiche des passages les range ici, le widget les lit.
        work.igor.commun.explorer.SourceFavoris.magasin = work.igor.telephone.widgets.MagasinFavorisApp.de(ctx)
        // Et le mur de la maison les montre au-dessus des prochains passages.
        runCatching { work.igor.telephone.widgets.FavorisAuMur.branche(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO), work.igor.telephone.widgets.MagasinFavorisApp.de(ctx).favoris) { l -> Site.client(ctx)?.sendFavoris(l) } }
        // L'ordre « destination » mal formé : noté au journal (jamais le nom ni la position).
        work.igor.commun.explorer.TrajetsDemandes.journal = { android.util.Log.w("IgorDestination", it) }
        // La carte Sport : la porte signée du site (la séance, « Tous mes passages ») et les photos de la sortie.
        work.igor.commun.sport.SourceSport.porte = { Site.client(ctx)?.porte() }
        work.igor.commun.sport.SourceSport.photos = {
            Site.client(ctx)?.porte()?.let { work.igor.commun.montre.PhotosSeanceSite(work.igor.commun.montre.ClientPhotos(it)) }
        }
        runCatching { CarteSport.nettoie(ctx) }
        // Le guidage vers l'autoradio : la trame part signée au site, quand le téléphone est dans la voiture (et que la
        // télécommande est permise) ; les gestes `trajet_*` de l'autoradio arrivent au moteur d'Explorer par le même pont.
        work.igor.telephone.actions.TrajetDistant.branche(ctx)
        // Le guidage qui continue sans l'écran d'Explorer : la notification « Guidage en cours », l'arrêt hors de la voiture.
        work.igor.telephone.guidage.GuidageNotification.branche(ctx)
        // La fin d'un trajet guidé en voiture : la part du téléphone part au carnet des trajets (croquis 147, B).
        runCatching { work.igor.telephone.voiture.TrajetsTelephone.branche(ctx) }
        // La montre (M2) : avec Igor Connect installée, la montre est branchée dès le démarrage, pour que la météo, la
        // musique, les flèches du guidage et la maison suivent sa connexion sans que l'application soit ouverte.
        runCatching { if (work.igor.telephone.montre.Montre.installee(ctx)) work.igor.telephone.montre.Montre.branche(ctx) }
        // Igor sur la carte (sa phrase sur un lieu, « Demander à Igor », « Igor prépare » une randonnée) et la maison
        // (zone.home, zones, présence).
        // Sur l'autoradio (rôle voiture), le repli court est coupé à 120 caractères.
        SourceIgor.ouvre = { Site.client(ctx)?.let { IgorDuSite(it, court = work.igor.commun.DeviceRules.car(Store(ctx).role)) } }
        // « Partir à l'heure » : le capteur du prochain départ, s'il est lisible par ce téléphone (son rôle).
        SourceGuidage.prochainDepart = {
            Site.client(ctx)?.states()?.firstOrNull { it.entityId == "sensor.igor_prochain_depart" }
                ?.let { LectureGuidage.prochainDepart(it.state, it.attributes) }
        }
        // L'estime dans un tunnel : la vitesse lue sur la prise OBD (km/h), si la mesure a moins de 3 s.
        SourceGuidage.vitesseReelle = {
            work.igor.voiture.android.Voiture.etat.value.mesures[0x0D]
                ?.takeIf { System.currentTimeMillis() - it.a in 0..3_000 }?.let { it.valeur / 3.6 }
        }
    }
}
