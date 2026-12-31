package work.igor.explorer.ecrans.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.IgorPourExplorer
import work.igor.commun.explorer.PointGeo
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.SessionGuidage
import work.igor.explorer.ecrans.etat.PlacesGuidage
import work.igor.commun.explorer.guidage.ChoixVoix
import work.igor.commun.explorer.guidage.RefusVoix
import work.igor.commun.explorer.guidage.Synthese
import work.igor.explorer.ecrans.etat.EssaiVoix
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.Memoire
import work.igor.explorer.ecrans.etat.Navigation
import work.igor.explorer.ecrans.etat.Parleur
import work.igor.explorer.ecrans.etat.ParleurIgor
import java.util.Locale

/**
 * L'écran d'Explorer et le moteur du guidage : l'écran s'attache à la session du processus ([MoteurDeFond]) le temps
 * qu'il est là, et lui dit s'il est visible. Le moteur lui-même (Navigation, la voix, la trame de l'autoradio) vit dans
 * la session : il continue si l'on quitte Explorer pendant un guidage. Rien sans igor-geo (appareil non appairé,
 * captures) ni en mode d'inspection : ni voix, ni réseau.
 */
@Composable
fun MoteurGuidage(etat: ExplorerEtat, ctx: ContexteExplorer) {
    if (LocalInspectionMode.current) return
    val geo = ctx.geo ?: return
    val contexte = LocalContext.current.applicationContext
    val cycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(etat, ctx.carte, cycle) {
        val s = MoteurDeFond.session(contexte, etat, geo, ctx.igor)
        s.attache(ctx.carte)
        // Visible : activité démarrée (la carte de Mapbox donne alors la position) ; arrêtée, la position de fond.
        val observe = LifecycleEventObserver { _, _ -> s.visible(cycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
        cycle.addObserver(observe)
        s.demarre()
        onDispose {
            cycle.removeObserver(observe)
            s.detache(ctx.carte)
        }
    }
}

/**
 * La session du guidage du processus (SessionGuidage) : une seule, créée par le premier écran d'Explorer, gardée tant
 * qu'un écran est là ou qu'un guidage tourne. Le service permanent d'Igor (module telephone) tient le processus et
 * montre la notification « Guidage en cours » (commun : GuidageEnCours). Tout ici se fait sur le fil principal.
 */
object MoteurDeFond {
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    // Une session par application : Explorer et Igor Sport ne se prennent ni ne s'arrêtent leur guidage (PlacesGuidage).
    private val places = PlacesGuidage<SessionGuidage>({ it.finie }, { it.termine() })
    /** L'état rendu à Explorer (par [etat]) : il désigne la place d'Explorer ; tout autre état est celui d'Igor Sport. */
    private var etatExplorer: ExplorerEtat? = null

    /**
     * L'état d'Explorer qui s'ouvre : celui de sa session en cours (un guidage qui continue), sinon [nouvel]. Jamais
     * celui d'Igor Sport (retour du 20 décembre : la carte rouverte par la voiture restait en mode Sport, sans GPS).
     */
    fun etat(nouvel: () -> ExplorerEtat): ExplorerEtat =
        (places.en(PlacesGuidage.Place.EXPLORER)?.etat ?: nouvel()).also { etatExplorer = it }

    internal fun session(contexte: Context, etat: ExplorerEtat, geo: Geo, igor: IgorPourExplorer?): SessionGuidage {
        val place = if (etat === etatExplorer) PlacesGuidage.Place.EXPLORER else PlacesGuidage.Place.SPORT
        return places.pour(place, { it.etat === etat }) { nouvelle(contexte, etat, geo, igor, place == PlacesGuidage.Place.EXPLORER) }
    }

    private fun nouvelle(contexte: Context, etat: ExplorerEtat, geo: Geo, igor: IgorPourExplorer?, explorer: Boolean): SessionGuidage {
        val app = contexte.applicationContext
        val telephone = ParleurAndroid(app)
        val memoire = MemoireAndroid(app)
        val position = PositionDeFond(app, etat)
        val s = SessionGuidage(
            etat, portee,
            moteur = { carte ->
                coroutineScope {
                    val parleur = ParleurIgor(
                        this,
                        // Sans le site (appareil non appairé) : comme un réseau absent, le téléphone parle.
                        synthese = { texte -> igor?.voix(texte) ?: Synthese.Refus(RefusVoix.RESEAU) },
                        lecteur = LecteurMp3(app),
                        telephone = telephone,
                        choix = { etat.voix.choix.value },
                        surRefus = { etat.voix.refus.value = it },
                    )
                    try {
                        // « Voix d'Igor » choisie de nouveau : on la redemande au site, même après un refus.
                        launch { etat.voix.choix.drop(1).collect { if (it == ChoixVoix.IGOR) parleur.oublie() } }
                        Navigation(etat, geo, carte, parleur, memoire, principal = explorer).suis()
                    } finally { parleur.ferme() }
                }
            },
            positionDeFond = position::allume,
            surFin = { position.allume(false); telephone.ferme() },
            publieGuidage = explorer,
        )
        return s
    }
}

/**
 * La position du téléphone pour le guidage quand l'écran d'Explorer n'est pas visible (la carte de Mapbox ne la donne
 * plus) : le GPS d'Android, une par seconde, avec vitesse, cap et précision. Elle arrive en arrière-plan parce que le
 * service permanent d'Igor est au premier plan avec le type « position » pendant le guidage (ConnectionService) ;
 * sans l'autorisation de position, rien.
 */
private class PositionDeFond(private val contexte: Context, private val etat: ExplorerEtat) : LocationListener {
    private var ecoute = false

    @SuppressLint("MissingPermission")
    fun allume(oui: Boolean) {
        // Sans service de position (un banc d'essai, layoutlib) : rien, sans planter.
        val lm = runCatching { contexte.getSystemService(LocationManager::class.java) }.getOrNull() ?: return
        if (!oui) {
            if (ecoute) runCatching { lm.removeUpdates(this) }
            ecoute = false
            return
        }
        if (ecoute) return
        val fine = permis(Manifest.permission.ACCESS_FINE_LOCATION)
        if (!fine && !permis(Manifest.permission.ACCESS_COARSE_LOCATION)) return
        val fournisseur = if (fine && lm.allProviders.contains(LocationManager.GPS_PROVIDER)) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
        ecoute = runCatching { lm.requestLocationUpdates(fournisseur, 1_000L, 0f, this, Looper.getMainLooper()) }.isSuccess
    }

    private fun permis(p: String) = contexte.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    override fun onLocationChanged(l: Location) {
        etat.carte.recoitPosition(PositionCarte(
            PointGeo(l.latitude, l.longitude),
            if (l.hasBearing()) l.bearing.toDouble() else null,
            if (l.hasSpeed()) l.speed.toDouble() else null,
            if (l.hasAccuracy()) l.accuracy.toDouble() else null,
            System.currentTimeMillis(),
        ))
    }
    @Deprecated("Android < 10") override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {}
    override fun onProviderEnabled(p: String) {}
    override fun onProviderDisabled(p: String) {}
}

/** Les choix du guidage (voix, carburant, mode, évitements), gardés dans les préférences de l'appareil. */
private class MemoireAndroid(contexte: Context) : Memoire {
    private val prefs = contexte.getSharedPreferences(work.igor.commun.guidage.ItineraireGarde.PREFS, Context.MODE_PRIVATE)
    override fun lis(cle: String): String? = prefs.getString(cle, null)
    override fun ecris(cle: String, valeur: String) { prefs.edit().putString(cle, valeur).apply() }
}

/**
 * La voix du téléphone : le TextToSpeech d'Android en français, comme un guidage (la musique baisse pendant la phrase).
 * C'est le repli de la voix d'Igor (ParleurIgor), qui lui donne les phrases une à une et attend la fin de chacune.
 *
 * Le moteur de voix démarre en arrière-plan (onInit) : une phrase demandée avant qu'il soit prêt est gardée et dite dès
 * qu'il l'est. S'il ne démarre pas (aucun moteur, moteur invisible), si le français n'y est pas ou si le volume est à
 * zéro, « Essayer la voix » le dit ([essaie]) ; un moteur en échec est relancé à l'essai suivant.
 */
private class ParleurAndroid(private val contexte: Context) : Parleur {
    private enum class Moteur { DEMARRE, PRET, ECHEC }

    private val principal = Handler(Looper.getMainLooper())
    private val audio = contexte.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus: AudioFocusRequest? = if (Build.VERSION.SDK_INT >= 26)
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributs).build() else null

    // Tout ce qui suit se lit et s'écrit sur le fil principal (onInit et les retours du moteur y sont renvoyés).
    private var moteur = Moteur.DEMARRE
    private var tts: TextToSpeech? = null
    /** Pourquoi la voix ne peut pas parler (langue absente…), ou null. */
    private var defaut: String? = null
    /** La phrase demandée pendant que le moteur démarre, et qui l'attend (l'essai seulement). */
    private var enAttente: Pair<String, ((EssaiVoix) -> Unit)?>? = null
    /** Qui attend la fin de la phrase en cours (l'essai). */
    private var suiteEnCours: ((EssaiVoix) -> Unit)? = null
    private var numero = 0
    private var ferme = false

    private val son = work.igor.theme.BipDoux(contexte, work.igor.commun.explorer.guidage.BipRadar.son(), work.igor.commun.explorer.guidage.BipRadar.FREQUENCE)
    override fun bip() { if (!ferme) principal.post { son.joue() } }

    init { demarre() }

    private fun demarre() {
        moteur = Moteur.DEMARRE; defaut = null
        runCatching { tts?.shutdown() }
        var cree: TextToSpeech? = null
        cree = runCatching {
            TextToSpeech(contexte) { statut -> principal.post { if (!ferme && tts === cree) pret(statut) } }
        }.getOrNull()
        tts = cree
        if (cree == null) principal.post { if (!ferme && tts == null) pret(TextToSpeech.ERROR) }
    }

    private fun pret(statut: Int) {
        val t = tts
        if (statut != TextToSpeech.SUCCESS || t == null) {
            moteur = Moteur.ECHEC
            defaut = SANS_MOTEUR
        } else {
            runCatching {
                t.setAudioAttributes(attributs)
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { principal.post { if (id == "guidage$numero") suiteEnCours?.invoke(EssaiVoix.Parle) } }
                    override fun onDone(id: String?) { fini(id, null) }
                    @Deprecated("Deprecated in Java") override fun onError(id: String?) { fini(id, "Le moteur de voix d'Android a échoué en parlant.") }
                    override fun onError(id: String?, code: Int) { fini(id, "Le moteur de voix d'Android a échoué en parlant (erreur $code).") }
                    override fun onStop(id: String?, interrompu: Boolean) { fini(id, null) }
                })
            }
            // Le français de France, sinon un autre français ; sans lui, on ne parle pas dans une autre langue.
            val langue = listOf(Locale.FRANCE, Locale.FRENCH).firstOrNull { l ->
                runCatching { t.setLanguage(l) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
            }
            moteur = Moteur.PRET
            defaut = if (langue == null) SANS_FRANCAIS else null
        }
        enAttente?.let { (texte, suite) -> enAttente = null; parle(texte, suite) }
    }

    private fun fini(id: String?, erreur: String?) = principal.post {
        if (id != "guidage$numero") return@post
        rends()
        val s = suiteEnCours ?: return@post
        suiteEnCours = null
        s(if (erreur == null) EssaiVoix.Dit else EssaiVoix.Echec(erreur))
    }

    /** Le guidage : dit si la voix le peut, se tait sinon (l'onglet « Voix » dit pourquoi à l'essai). */
    override fun dis(texte: String) { principal.post { if (!ferme && moteur == Moteur.PRET) parle(texte, null) } }

    override fun essaie(texte: String, suite: (EssaiVoix) -> Unit) {
        principal.post {
            if (ferme) return@post
            when (moteur) {
                Moteur.PRET -> parle(texte, suite)
                Moteur.DEMARRE -> { enAttente = texte to suite; suite(EssaiVoix.Prepare) }
                // Un moteur installé ou activé depuis : on le relance, et la phrase l'attend.
                Moteur.ECHEC -> { enAttente = texte to suite; suite(EssaiVoix.Prepare); demarre() }
            }
        }
    }

    private fun parle(texte: String, suite: ((EssaiVoix) -> Unit)?) {
        val t = tts
        if (texte.isBlank()) return
        defaut?.let { suite?.invoke(EssaiVoix.Echec(it)); return }
        if (t == null || moteur != Moteur.PRET) { suite?.invoke(EssaiVoix.Echec(SANS_MOTEUR)); return }
        // La voix du guidage sort sur le volume « multimédia » : à zéro, elle parle sans qu'on l'entende.
        if (suite != null && runCatching { audio.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1) == 0) {
            suite(EssaiVoix.Echec(SANS_VOLUME)); return
        }
        focus?.let { runCatching { audio.requestAudioFocus(it) } }
        numero++
        suiteEnCours = suite
        val ok = runCatching { t.speak(texte, TextToSpeech.QUEUE_FLUSH, null, "guidage$numero") }.getOrDefault(TextToSpeech.ERROR)
        if (ok != TextToSpeech.SUCCESS) {
            // Le moteur a été arrêté par Android : la prochaine fois, on le relance.
            rends(); suiteEnCours = null; moteur = Moteur.ECHEC
            suite?.invoke(EssaiVoix.Echec("Le moteur de voix d'Android a refusé la phrase : touchez de nouveau « Essayer la voix »."))
        } else suite?.invoke(EssaiVoix.Parle)
    }

    private fun rends() { focus?.let { runCatching { audio.abandonAudioFocusRequest(it) } } }

    fun ferme() {
        ferme = true
        enAttente = null; suiteEnCours = null
        runCatching { tts?.stop(); tts?.shutdown() }
        rends()
    }

    private companion object {
        const val SANS_MOTEUR = "La voix d'Android ne démarre pas : aucun moteur de synthèse vocale n'est installé ou activé " +
            "(Paramètres d'Android → Synthèse vocale)."
        const val SANS_FRANCAIS = "La voix française n'est pas installée dans le moteur de synthèse vocale " +
            "(Paramètres d'Android → Synthèse vocale → installer les données vocales en français)."
        const val SANS_VOLUME = "Le volume « multimédia » est à zéro : montez-le pour entendre la voix."
    }
}
