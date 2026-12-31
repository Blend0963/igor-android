package work.igor.telephone.musique

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.SiteClient
import work.igor.commun.SiteException
import work.igor.telephone.voiture.MusiqueLocale
import work.igor.voiture.ecrans.CommandeMusique
import work.igor.voiture.ecrans.MusiqueVue
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.EnceinteVoiture
import work.igor.voiture.musique.OrdreEnceinte
import work.igor.voiture.musique.OuvertureSon
import work.igor.voiture.musique.Platine
import work.igor.voiture.musique.QuoiEnceinte
import work.igor.voiture.musique.PlaceDuTitre
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.SonRepris
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Le titre que Music Assistant donne à ce qui joue ici ; [cle] : sa pochette ; [lecteur] : l'enceinte à commander. */
internal data class TitreEnceinte(
    val titre: String?, val artiste: String?, val album: String? = null, val dureeS: Int? = null, val positionS: Int? = null,
    val cle: String? = null, val lecteur: String? = null,
)

/** D'où vient le titre : l'autoradio ne voit que son lecteur, le téléphone cherche le sien parmi les quatre enceintes. */
internal interface SourceTitre {
    suspend fun titre(): TitreEnceinte?
    suspend fun pochette(t: TitreEnceinte): ByteArray?
}

/**
 * Cet appareil, enceinte de Music Assistant (l'autoradio, le téléphone) : les ordres et le son viennent du site d'Igor, signés comme le reste. Les
 * décisions sont dans [EnceinteVoiture] (essayée sans Android) ; ici, le lecteur d'Android et le flux des ordres. Tout se
 * passe sur le fil principal, sauf la lecture du son.
 */
@OptIn(UnstableApi::class)
internal class EnceinteAppareil(
    private val ctx: Context,
    private val client: () -> SiteClient?,
    private val portee: CoroutineScope,
    /** Le débranchement des écouteurs met en pause : le téléphone, jamais l'autoradio. */
    private val ecouteurs: Boolean = false,
    /** L'autoradio s'éteint avec le contact : la musique se met en pause, et attend un geste au retour. */
    private val contact: Boolean = false,
    /** La voiture roule : un écran éteint n'est alors pas le contact. */
    private val roule: () -> Boolean = { false },
    /** null : ce que dit le lecteur par défaut du site. */
    private val titres: SourceTitre? = null,
    /** Où mène la carte de lecture du système ; null : nulle part (l'autoradio, plein écran). */
    private val ouvre: () -> android.app.PendingIntent? = { null },
    /** Ce qui joue a changé. */
    private val change: () -> Unit,
) : MusiqueLocale.Interne {
    val musique = ClientMusique(work.igor.voiture.musique.ImagesGardees(java.io.File(ctx.cacheDir, "pochettes")), { titre?.lecteur }) { client()?.porte() }
    private val source = titres ?: object : SourceTitre {
        private var l: work.igor.voiture.musique.LectureVue? = null
        override suspend fun titre() = (musique.lecture() as? ReponseMusique.Ok)?.valeur?.also { l = it }?.let { TitreEnceinte(it.titre, it.artiste, it.album, it.dureeS, it.positionS, it.pochette) }
        override suspend fun pochette(t: TitreEnceinte) = l?.takeIf { it.pochette == t.cle }?.let { musique.pochette(it) }
    }
    private val main = Handler(Looper.getMainLooper())
    private val dits = Channel<Triple<String, QuoiEnceinte, Long?>>(64)
    private val reveil = Channel<Unit>(Channel.CONFLATED)
    private var platine: PlatineExo? = null
    private var enceinte: EnceinteVoiture? = null
    private var travaux: Job? = null
    var session: MediaSession? = null
        private set
    var titre: TitreEnceinte? = null
        private set
    var pochette: Bitmap? = null
        private set
    private var pochetteDe: String? = null
    private var titreDe: String? = null
    private var demandeDe: String? = null
    private var lecture: Job? = null
    private val place = PlaceDuTitre()

    /** Le son sort vraiment (ni en attente du réseau, ni sous un appel). */
    val sonne: Boolean get() = platine?.sonne == true
    /** Un autre appareil du même genre écoute déjà les ordres (409 `occupe`). */
    var occupee = false
        private set
    /** La prochaine ouverture du flux prend la place d'un autre appareil : une seule fois, jamais à une reconnexion. */
    private var prendreAvant = 0L
    private var branchee = false
    val allumee: Boolean get() = travaux?.isActive == true
    /** Où en est le titre, en millisecondes. */
    val position: Long get() = place.position(platine?.position() ?: 0)

    /** [prendre] : sur un geste ou un ordre qui veut la musique ici. */
    fun demarre(prendre: Boolean = false) {
        if (prendre && !branchee) prendreAvant = android.os.SystemClock.elapsedRealtime() + GESTE_MS
        if (travaux?.isActive == true) { reveil.trySend(Unit); return }
        val e = enceinte ?: prepare()
        travaux = portee.launch {
            launch { for ((id, quoi, ms) in dits) musique.dit(id, quoi, ms) }
            launch { while (true) { delay(POSITION_MS); veille?.tic(platine?.lance == true); e.ouEnEst() } }
            launch { while (true) { if (lecture?.isActive != true) litTitre(); delay(TITRE_MS) } }
            ecoute(e)
        }
    }

    /** Le tunnel quitté, ou l'appareil oublié : le son s'arrête, l'enceinte s'éteint. */
    fun arrete() {
        travaux?.cancel()
        travaux = null
        suites?.cancel()
        prendreAvant = 0; occupee = false
        platine?.vide()
        while (dits.tryReceive().isSuccess) Unit // ce qui n'est pas parti ne vaut plus rien
        lecture?.cancel()
        titre = null
        titreDe = null
        demandeDe = null
        pose(null, null)
        place.vide()
        montre()
    }

    /** Ce qui joue ici ; null : rien en main. */
    override fun vue(): MusiqueVue? {
        val p = platine?.takeIf { it.ids.isNotEmpty() } ?: return null
        val t = titre?.takeIf { titreDe == p.ids.first() }
        return MusiqueVue("Igor", t?.titre, t?.artiste, p.lance && !p.finie)
    }

    override fun relance() { veille?.verifie(); enceinte?.relance() }
    fun lecture() { veille?.verifie(); enceinte?.lecture() }
    fun pause() { enceinte?.pause() }

    /** Une autre place dans le titre : dite à Music Assistant, qui renvoie le son à partir de là. */
    fun va(ms: Long) {
        if (platine?.ids.isNullOrEmpty()) return
        place.va(ms, platine?.position() ?: 0, android.os.SystemClock.elapsedRealtime())
        montre()
        portee.launch { musique.commande("position", (ms / 1_000).toDouble()) }
    }

    override fun commande(c: CommandeMusique) { portee.launch { demande(c) } }

    /** La même, avec la raison d'un refus. Rien en main ici : c'est Music Assistant qui reprend sa file. */
    suspend fun demande(c: CommandeMusique): String? {
        val p = platine?.takeIf { it.ids.isNotEmpty() && !it.finie }
        if (c == CommandeMusique.LecturePause && p != null) { if (p.lance) enceinte?.pause() else lecture(); return null }
        suites?.cancel()
        // Sans le nom de cette enceinte, la commande irait à une autre de la maison.
        if (titres != null && titre?.lecteur == null) titre = titres.titre()?.takeIf { it.lecteur != null } ?: return "Igor est hors ligne."
        val r = when (c) {
            CommandeMusique.LecturePause -> musique.commande("basculer")
            CommandeMusique.Suivant -> musique.commande("suivant")
            CommandeMusique.Precedent -> musique.commande("precedent")
        }
        return (r as? ReponseMusique.Refus)?.phrase
    }

    /** Le contact, vu par l'écran et l'horloge ; null : cet appareil n'en a pas. */
    private val veille: VeilleContact? = if (contact) VeilleContact(ctx, roule, coupe = { enceinte?.endort() }, revient = ::rouvre) else null
    private var suites: Job? = null
    @Volatile private var ouvert: work.igor.commun.StreamAnswer? = null

    /** Au réveil, la liaison d'avant est morte sans le dire : elle se rouvre tout de suite. */
    private fun rouvre() {
        ouvert?.let { a -> portee.launch(Dispatchers.IO) { runCatching { a.close() } } }
        reveil.trySend(Unit)
    }

    /** Le cœur ne connaît plus ce morceau : Music Assistant reprend sa file, le temps qu'il retrouve cette enceinte. */
    private fun suite(fini: Boolean) {
        val e = enceinte ?: return
        val tour = e.tour
        suites?.cancel()
        suites = portee.launch {
            // Un « oui » du site ne prouve rien : seul un nouveau morceau arrête les essais. « Suivant » ne part qu'une fois.
            var demande = !fini
            for (attente in SUITE_MS) {
                delay(attente)
                if (e.tour != tour || e.endormie) return@launch
                if (e.relie && musique.commande(if (demande) "lecture" else "suivant") is ReponseMusique.Ok) demande = true
            }
        }
    }

    private fun prepare(): EnceinteVoiture {
        val p = PlatineExo(ctx, { e, octet -> ouvre(e, octet) }, main, ecouteurs)
        val e = EnceinteVoiture(p, ::suite) { id, quoi, ms -> dits.trySend(Triple(id, quoi, ms)) }
        p.enceinte = e
        p.change = { montre(); if (demandeDe != p.ids.firstOrNull()) relit() }
        platine = p
        enceinte = e
        veille?.branche()
        // Les touches du volant et le bandeau d'Android.
        session = runCatching {
            MediaSession(ctx, "Igor").apply {
                ouvre()?.let(::setSessionActivity)
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() = lecture()
                    override fun onPause() { enceinte?.pause() }
                    override fun onStop() { enceinte?.pause() }
                    override fun onSeekTo(pos: Long) = va(pos)
                    override fun onSkipToNext() = commande(CommandeMusique.Suivant)
                    override fun onSkipToPrevious() = commande(CommandeMusique.Precedent)
                }, main)
            }
        }.getOrNull()
        return e
    }

    /** Le flux des ordres, rouvert tant que l'enceinte est voulue. */
    private suspend fun ecoute(e: EnceinteVoiture) {
        var echecs = 0
        while (true) {
            val debut = android.os.SystemClock.elapsedRealtime()
            val attente = try {
                val a = (client() ?: throw SiteException(401, "non appairé")).flux(if (debut < prendreAvant) "$ORDRES?prendre=1" else ORDRES)
                ouvert = a
                try {
                    occupe(a.status == 409)
                    // La musique est chez l'autre : elle se tait ici.
                    if (a.status == 409) e.perdue()
                    if (a.status != 200) throw SiteException(a.status, "refus")
                    prendreAvant = 0
                    branchee = true
                    a.lines.collect { OrdreEnceinte.lit(it)?.let(e::ordre) }
                } finally {
                    branchee = false
                    ouvert = null
                    a.close()
                }
                null
            } catch (x: CancellationException) {
                throw x
            } catch (x: SiteException) {
                // Le rôle n'a pas l'enceinte, ou le site est plus ancien : inutile d'insister.
                when (x.status) { 403, 404 -> REFUS_MS; 409 -> OCCUPE_MS; else -> null }
            } catch (_: Exception) {
                null
            }
            echecs = if (android.os.SystemClock.elapsedRealtime() - debut > TENU_MS) 0 else echecs + 1
            withTimeoutOrNull(attente ?: minOf(1_000L shl minOf(echecs, 6), ATTENTE_MAX_MS)) { reveil.receive() }?.let { echecs = 0 }
        }
    }

    private fun occupe(oui: Boolean) { if (occupee != oui) { occupee = oui; change() } }

    /** Un autre morceau : Music Assistant met parfois quelques secondes à en donner le titre. */
    private fun relit() {
        val id = platine?.ids?.firstOrNull() ?: return
        lecture?.cancel()
        demandeDe = id
        place.nouveau(android.os.SystemClock.elapsedRealtime())
        lecture = portee.launch {
            val avant = titre
            for ((i, attente) in RELECTURES.withIndex()) { delay(attente); litTitre { it.titre != avant?.titre || i == RELECTURES.lastIndex }; if (titre != null && titre?.titre != avant?.titre) return@launch }
        }
    }

    /** Le titre vient de Music Assistant, par la page : l'enceinte, elle, ne reçoit que du son. */
    private suspend fun litTitre(sur: (TitreEnceinte) -> Boolean = { true }) {
        val id = platine?.ids?.firstOrNull() ?: return
        val l = source.titre() ?: return
        val p = platine?.takeIf { it.ids.firstOrNull() == id } ?: return
        l.positionS?.let { place.site(it * 1_000L, p.position(), sur(l)) }
        titreDe = id
        titre = l
        montre()
        if (l.cle == pochetteDe) return
        val image = l.cle?.let { source.pochette(l) }?.let { o -> withContext(Dispatchers.Default) { petite(o) } }
        // Une image perdue en route se redemande à la lecture suivante.
        if (titre === l) { pose(image, l.cle.takeIf { image != null }); montre() }
    }

    private fun pose(b: Bitmap?, de: String?) { pochette = b; pochetteDe = de }

    /** Pour l'écran verrouillé : jamais une grande image en mémoire. */
    private fun petite(o: ByteArray): Bitmap? = runCatching {
        val t = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(o, 0, o.size, t)
        var n = 1
        while (minOf(t.outWidth, t.outHeight) / (n * 2) >= POCHETTE) n *= 2
        BitmapFactory.decodeByteArray(o, 0, o.size, BitmapFactory.Options().apply { inSampleSize = n })
    }.getOrNull()

    private fun montre() {
        val v = vue()
        session?.runCatching {
            val etat = when { v == null -> PlaybackState.STATE_NONE; v.joue -> PlaybackState.STATE_PLAYING; else -> PlaybackState.STATE_PAUSED }
            val duree = titre?.dureeS?.takeIf { v != null && it > 0 }?.let { it * 1_000L }
            // Un son en attente (réseau, appel) n'avance pas.
            setPlaybackState(PlaybackState.Builder().setActions(if (duree != null) ACTIONS or PlaybackState.ACTION_SEEK_TO else ACTIONS).setState(etat, position, if (sonne) 1f else 0f).build())
            setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, v?.titre).putString(MediaMetadata.METADATA_KEY_ARTIST, v?.artiste)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, titre?.album.takeIf { v?.titre != null })
                // Sans durée (une radio) : -1, « inconnue » pour Android.
                .putLong(MediaMetadata.METADATA_KEY_DURATION, duree ?: -1L)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, pochette.takeIf { v?.titre != null }).build())
            isActive = v != null
        }
        change()
    }

    /** Une lecture signée du morceau, depuis cet octet (fil de chargement). */
    private fun ouvre(id: String, octet: Long): OuvertureSon {
        val site = client() ?: return OuvertureSon.PlusTard
        for (essai in 0..1) {
            val l = site.lectureSignee("$FLUX/$id/$octet") ?: return OuvertureSon.Perdu(401)
            val c = URL(l.url).openConnection() as? HttpsURLConnection ?: return OuvertureSon.Perdu(0)
            var rendu = false
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 10_000
                c.readTimeout = 15_000
                // Le compte des octets doit être celui du site : jamais de compression en route.
                c.setRequestProperty("Accept-Encoding", "identity")
                l.entetes.forEach(c::setRequestProperty)
                val code = c.responseCode
                if (code == HttpURLConnection.HTTP_OK) { rendu = true; return OuvertureSon.Son(c.inputStream) { c.disconnect() } }
                if (code != 401) return OuvertureSon.refus(code)
                val corps = c.errorStream?.use { f -> ByteArray(2_048).let { t -> t.decodeToString(0, f.read(t).coerceAtLeast(0)) } }.orEmpty()
                if (essai == 1 || !site.apprendHeure(corps)) return OuvertureSon.Perdu(401)
            } finally {
                if (!rendu) c.disconnect()
            }
        }
        return OuvertureSon.Perdu(401)
    }

    private companion object {
        const val ORDRES = "/site/app/musique/enceinte/ordres"
        const val FLUX = "/site/app/musique/enceinte/flux"
        const val POSITION_MS = 5_000L
        val SUITE_MS = listOf(0L, 2_000L, 4_000L, 8_000L, 15_000L)
        const val TITRE_MS = 20_000L
        val RELECTURES = listOf(0L, 1_500L, 3_000L)
        const val POCHETTE = 480
        const val TENU_MS = 30_000L
        const val ATTENTE_MAX_MS = 60_000L
        /** Hors ligne au moment du geste : passé ce délai, il ne vaut plus. */
        const val GESTE_MS = 45_000L
        const val OCCUPE_MS = 90_000L
        const val REFUS_MS = 10 * 60_000L
        const val ACTIONS = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS
    }
}

/** La [Platine] sur ExoPlayer : une réserve de plusieurs minutes, le focus audio d'Android, rien de décidé ici. */
@OptIn(UnstableApi::class)
private class PlatineExo(ctx: Context, private val ouvre: (id: String, octet: Long) -> OuvertureSon, private val main: Handler, ecouteurs: Boolean) : Platine, Player.Listener {
    lateinit var enceinte: EnceinteVoiture
    var change: () -> Unit = {}
    /** Le morceau dont le son a commencé. */
    private var commence: String? = null

    private val audio = ctx.getSystemService(android.media.AudioManager::class.java)
    private val source = ProgressiveMediaSource.Factory(DataSource.Factory { SourceSon(ouvre) { id -> main.post { enceinte.charge(id) } } })
    private val lecteur = ExoPlayer.Builder(ctx)
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(RESERVE_MS, RESERVE_MS, 1_000, 2_000).setTargetBufferBytes(RESERVE_OCTETS).setPrioritizeTimeOverSizeThresholds(false).build())
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setHandleAudioBecomingNoisy(ecouteurs)
        .build().also { it.addListener(this) }

    override val ids: List<String> get() = (lecteur.currentMediaItemIndex until lecteur.mediaItemCount).map { lecteur.getMediaItemAt(it).mediaId }
    // Après une erreur, ExoPlayer garde playWhenReady : rien ne sort pourtant, tant qu'il n'est pas préparé de nouveau.
    override val lance: Boolean get() = lecteur.playWhenReady && lecteur.mediaItemCount > 0 && !panne
    override val panne: Boolean get() = lecteur.playerError != null
    override val finie: Boolean get() = lecteur.playbackState == Player.STATE_ENDED && lecteur.mediaItemCount > 0
    /** Le son sort vraiment, maintenant. */
    val sonne: Boolean get() = lecteur.isPlaying
    override fun position(): Long = lecteur.currentPosition.coerceAtLeast(0)

    override fun remplace(id: String, lance: Boolean) {
        commence = null
        lecteur.setMediaSource(morceau(id))
        lecteur.playWhenReady = lance
        lecteur.prepare()
        change()
    }

    override fun enfile(id: String) {
        if (finie || lecteur.playerError != null) { remplace(id, lecteur.playWhenReady); return }
        val i = lecteur.currentMediaItemIndex
        if (lecteur.mediaItemCount > i + 1) lecteur.removeMediaItems(i + 1, lecteur.mediaItemCount)
        lecteur.addMediaSource(morceau(id))
    }

    override fun lance() { if (panne) lecteur.prepare(); lecteur.playWhenReady = true; change() }
    override fun pause() { lecteur.playWhenReady = false; change() }
    override fun vide() {
        commence = null
        lecteur.clearMediaItems()
        lecteur.stop()
        lecteur.playWhenReady = false
        change()
    }
    override fun volume(v: Float) { lecteur.volume = v }
    // Un autre numéro de session oblige Android à créer une sortie neuve ; ce qui est déjà chargé reste.
    override fun renoue() { runCatching { audio?.generateAudioSessionId()?.takeIf { it > 0 }?.let { lecteur.audioSessionId = it } } }

    private fun morceau(id: String) = source.createMediaSource(MediaItem.Builder().setMediaId(id).setUri(Uri.Builder().scheme("enceinte").authority(id).build()).build())
    private fun ici(): String? = ids.firstOrNull()

    override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
            Player.STATE_READY -> ici()?.let(enceinte::pret)
            Player.STATE_ENDED -> if (lecteur.mediaItemCount > 0) enceinte.fini()
            else -> return
        }
        change()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying) debute(); change() }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) return
        if (lecteur.isPlaying) debute()
        // Le morceau fini ne reste pas en main.
        if (lecteur.currentMediaItemIndex > 0) lecteur.removeMediaItems(0, lecteur.currentMediaItemIndex)
        change()
    }

    private fun debute() {
        val id = ici() ?: return
        if (id == commence) return
        commence = id
        enceinte.debute(id)
        change()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        // Le focus perdu pour de bon (une autre application joue) passe aussi par ici. Le premier départ est dit par [debute].
        if (commence != null && commence == ici()) { if (playWhenReady) enceinte.repart() else enceinte.enPause() }
        // Le son refusé avant sa première note (un appel en cours) : dit, sinon le cœur croirait qu'il joue.
        else if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) enceinte.enPause()
        change()
    }

    override fun onPlayerError(error: PlaybackException) { ici()?.let(enceinte::erreur); change() }

    private companion object {
        const val RESERVE_MS = 10 * 60_000
        /** Environ sept minutes en MP3 à 320 kbit/s. */
        const val RESERVE_OCTETS = 16 * 1024 * 1024
    }
}

/** Le son d'un morceau pour ExoPlayer ; les coupures sont affaire de [SonRepris]. */
@OptIn(UnstableApi::class)
private class SourceSon(private val ouvre: (id: String, octet: Long) -> OuvertureSon, private val lu: (id: String) -> Unit) : BaseDataSource(true) {
    private var son: SonRepris? = null
    private var uri: Uri? = null

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        val id = dataSpec.uri.authority ?: throw IOException("morceau sans nom")
        uri = dataSpec.uri
        son = SonRepris({ octet -> ouvre(id, octet) }, dataSpec.position)
        transferStarted(dataSpec)
        return C.LENGTH_UNSET.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val n = (son ?: throw IOException("fermé")).lis(buffer, offset, length)
        if (n < 0) { uri?.authority?.let(lu); return C.RESULT_END_OF_INPUT }
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        val s = son ?: return
        son = null
        uri = null
        s.close()
        transferEnded()
    }
}
