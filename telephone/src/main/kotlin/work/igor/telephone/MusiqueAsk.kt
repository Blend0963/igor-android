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
import work.igor.telephone.actions.MediaAbility

/**
 * « C'est quoi cette chanson ? » dans le volet ([AskActivity], conception du 6 décembre 2026, § 1) : d'abord ce que le
 * téléphone sait (sa session multimédia qui joue, avec un titre et un artiste) ; sinon 10 s d'écoute au micro brut
 * ([Micro.sourcesMusique]), sans prendre le focus ; sous le seuil, rien ne part ; sinon l'extrait va au site
 * ([ClientMusique]). Rend toujours une phrase à dire. Rien n'est gardé : ni l'extrait (le fichier est effacé par
 * [Recorder.stop]), ni le titre (il n'entre pas dans la conversation).
 *
 * Non essayé sur un vrai téléphone : le micro brut, son niveau devant une enceinte, la qualité pour ACRCloud.
 */
internal object MusiqueAsk {
    suspend fun repond(ctx: Context, recorder: Recorder, autoradio: Boolean): String {
        val joue = runCatching { MediaAbility.state(ctx) }.getOrNull()
        joue?.let { PhraseMusique.deCeQuiJoue(it.app, it.title, it.artist, it.playing) }?.let { return it }
        if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return EcouteMusique.PAS_DE_MICRO
        val audio = try {
            ecoute(recorder, autoradio) ?: return EcouteMusique.PAS_DE_MUSIQUE
        } catch (e: CancellationException) {
            recorder.stopQuietly(); throw e
        } catch (_: Exception) {
            recorder.stopQuietly(); return EcouteMusique.PAS_DE_MICRO
        }
        val client = Site.client(ctx, readTimeoutMs = ATTENTE_SITE_MS) ?: return "Ce téléphone n'est pas appairé."
        try {
            return ClientMusique(client.porte()).identifie(audio, EcouteMusique.FORMAT).phrase
        } finally {
            Site.keep(ctx, client)
        }
    }

    /**
     * L'extrait, ou null s'il n'y a rien à entendre. L'enregistreur s'arrête de lui-même une seconde après la durée
     * voulue au plus (garde-fou) ; on l'arrête nous-mêmes à [EcouteMusique.EXTRAIT_MS].
     */
    private suspend fun ecoute(r: Recorder, autoradio: Boolean): ByteArray? {
        r.start(Micro.sourcesMusique(autoradio), maxMs = EcouteMusique.EXTRAIT_MS + 1_000, debit = EcouteMusique.DEBIT) {}
        var max = 0
        val t0 = SystemClock.elapsedRealtime()
        while (r.recording && SystemClock.elapsedRealtime() - t0 < EcouteMusique.EXTRAIT_MS) {
            delay(100)
            max = maxOf(max, r.amplitude())
        }
        val audio = r.stop()
        return audio?.takeIf { EcouteMusique.entendue(max, autoradio) }
    }

    /** L'attente du site (la conception, § 1 : 20 s ; le cœur attend ACRCloud 8 s au plus). */
    private const val ATTENTE_SITE_MS = 20_000
}
