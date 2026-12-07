package work.igor.telephone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import work.igor.commun.musique.ClientMusique
import work.igor.commun.musique.EcouteMusique
import work.igor.commun.musique.PhraseMusique
import work.igor.commun.musique.ReponseMusique
import work.igor.telephone.actions.MediaAbility

/**
 * « C'est quoi cette chanson ? » dans le volet ([AskActivity], conception du 6 décembre 2026, § 1) : d'abord ce que le
 * téléphone sait (sa session multimédia qui joue, avec un titre et un artiste) ; sinon 10 s d'écoute au micro brut
 * ([Micro.sourcesMusique]), sans prendre le focus ; sous le seuil, rien ne part ; sinon l'extrait va au site
 * ([ClientMusique]). Rend toujours une phrase à dire. Rien n'est gardé : ni l'extrait (le fichier est effacé par
 * [Recorder.stop]), ni le titre (il n'entre pas dans la conversation). Rend aussi le numéro Deezer du morceau reconnu par
 * le site (« Ouvrir dans Deezer »), jamais pour ce que le téléphone savait déjà.
 *
 * Non essayé sur un vrai téléphone : le micro brut, son niveau devant une enceinte, la qualité pour ACRCloud.
 */
internal object MusiqueAsk {
    /** [cherche] : l'extrait part au site (l'écran passe à « Je cherche le morceau… »). */
    suspend fun repond(ctx: Context, recorder: Recorder, autoradio: Boolean, cherche: () -> Unit = {}): ReponseMusique {
        val joue = runCatching { MediaAbility.state(ctx) }.getOrNull()
        joue?.let { PhraseMusique.deCeQuiJoue(it.app, it.title, it.artist, it.playing) }?.let { return ReponseMusique(true, it) }
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return ReponseMusique(false, EcouteMusique.PAS_DE_MICRO)
        if (enAppel(ctx)) return ReponseMusique(false, PENDANT_APPEL)
        val audio = try {
            ecoute(ctx, recorder, autoradio) ?: return ReponseMusique(false, if (enAppel(ctx)) PENDANT_APPEL else EcouteMusique.PAS_DE_MUSIQUE)
        } catch (e: CancellationException) {
            recorder.stopQuietly(); throw e
        } catch (_: Exception) {
            recorder.stopQuietly(); return ReponseMusique(false, EcouteMusique.PAS_DE_MICRO)
        }
        val client = Site.client(ctx, readTimeoutMs = ATTENTE_SITE_MS) ?: return ReponseMusique(false, "Ce téléphone n'est pas appairé.")
        cherche()
        try {
            return ClientMusique(client.porte()).identifie(audio, EcouteMusique.FORMAT)
        } finally {
            Site.keep(ctx, client)
        }
    }

    /**
     * L'extrait, ou null s'il n'y a rien à entendre. L'enregistreur s'arrête de lui-même une seconde après la durée
     * voulue au plus (garde-fou) ; on l'arrête nous-mêmes à [EcouteMusique.EXTRAIT_MS].
     */
    private suspend fun ecoute(ctx: Context, r: Recorder, autoradio: Boolean): ByteArray? {
        r.start(Micro.sourcesMusique(autoradio), maxMs = EcouteMusique.EXTRAIT_MS + 1_000, debit = EcouteMusique.DEBIT) {}
        var max = 0
        val t0 = SystemClock.elapsedRealtime()
        while (r.recording && SystemClock.elapsedRealtime() - t0 < EcouteMusique.EXTRAIT_MS) {
            delay(100)
            max = maxOf(max, r.amplitude())
            // Un appel arrive : l'extrait est jeté, la voix de l'appel ne part jamais chez ACRCloud.
            if (enAppel(ctx)) { r.stopQuietly(); return null }
        }
        val audio = r.stop()
        return audio?.takeIf { EcouteMusique.entendue(max, autoradio) }
    }

    /** Un appel en cours ou une sonnerie : on n'écoute pas. */
    private fun enAppel(ctx: Context): Boolean {
        val mode = runCatching { ctx.getSystemService(android.media.AudioManager::class.java)?.mode }.getOrNull()
        return mode == android.media.AudioManager.MODE_IN_CALL || mode == android.media.AudioManager.MODE_IN_COMMUNICATION ||
            mode == android.media.AudioManager.MODE_RINGTONE
    }

    private const val PENDANT_APPEL = "Je n'écoute pas la musique pendant un appel."

    /** L'attente du site (la conception, § 1 : 20 s ; le cœur attend ACRCloud 8 s au plus). */
    private const val ATTENTE_SITE_MS = 20_000
}
