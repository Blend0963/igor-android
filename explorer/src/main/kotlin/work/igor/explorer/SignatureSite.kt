package work.igor.explorer

import com.mapbox.common.DownloadOptions
import com.mapbox.common.DownloadOptionsContinuation
import com.mapbox.common.HttpMethod
import com.mapbox.common.HttpRequest
import com.mapbox.common.HttpResponse
import com.mapbox.common.HttpServiceFactory
import com.mapbox.common.HttpServiceInterceptorInterface
import com.mapbox.common.HttpServiceInterceptorRequestContinuation
import com.mapbox.common.HttpServiceInterceptorResponseContinuation
import com.mapbox.common.RequestOrResponse
import work.igor.commun.explorer.Geo

/**
 * Les fonds servis par igor-geo (carte d'Igor, TomTom, hors ligne) passent par la porte signée du site : chaque
 * requête du moteur de carte vers « https://<site>/site/app/geo/… » reçoit ici les en-têtes signés de l'appareil
 * (Geo.entetes). Toute autre adresse (Mapbox, l'IGN) part telle quelle : Geo.entetes ne signe rien d'autre
 * (même hôte exact, https, sans port ni identifiant, chemin admis par le site ; GET seulement).
 *
 * L'intercepteur est celui de tout le moteur (un seul par processus) : posé à l'ouverture d'Explorer, retiré à sa fin.
 */
class SignatureSite(private val geo: Geo) : HttpServiceInterceptorInterface {
    override fun onRequest(request: HttpRequest, continuation: HttpServiceInterceptorRequestContinuation) {
        if (request.method == HttpMethod.GET) {
            runCatching { geo.entetes("GET", request.url) }.getOrNull()?.let { request.headers.putAll(it) }
        }
        continuation.run(RequestOrResponse(request))
    }

    override fun onDownload(download: DownloadOptions, continuation: DownloadOptionsContinuation) {
        // Les téléchargements hors ligne de Mapbox ne vont jamais au site : rien à signer.
        continuation.run(download)
    }

    override fun onResponse(response: HttpResponse, continuation: HttpServiceInterceptorResponseContinuation) {
        continuation.run(response)
    }

    companion object {
        fun pose(geo: Geo?) = HttpServiceFactory.setHttpServiceInterceptor(geo?.let(::SignatureSite))
        fun retire() = HttpServiceFactory.setHttpServiceInterceptor(null)
    }
}
