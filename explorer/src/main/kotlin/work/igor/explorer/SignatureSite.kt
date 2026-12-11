package work.igor.explorer

import com.mapbox.common.HttpMethod
import com.mapbox.common.HttpRequest
import com.mapbox.common.HttpRequestOrResponse
import com.mapbox.common.HttpResponse
import com.mapbox.common.HttpServiceFactory
import com.mapbox.common.HttpServiceInterceptorInterface
import com.mapbox.common.HttpServiceInterceptorRequestContinuation
import com.mapbox.common.HttpServiceInterceptorResponseContinuation
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.PoseUnique

/**
 * Les fonds servis par igor-geo (la carte de secours d'Igor, quand Mapbox ne charge pas ; les styles Lagune et Ardoise,
 * leur JSON et leurs polices sous « styles/fonts/… ») passent par la porte signée du site : chaque
 * requête du moteur de carte vers un fond de « https://<site>/site/app/geo/… » (basemap/, spare/, offline/, styles/) reçoit ici
 * les en-têtes signés de l'appareil (Geo.entetes). Toute autre adresse part telle quelle : Geo.entetes ne signe rien
 * d'autre (même hôte exact, https, sans port ni identifiant, chemin admis par le site et sous un fond du moteur ;
 * GET seulement), ni les lieux gardés, ni les trajets, ni les services.
 *
 * L'intercepteur est celui de tout le moteur (un seul par processus) : posé seulement quand le fond passe par le site
 * (la carte de secours, un thème à soi du site, Lagune et Ardoise ; jamais pour les thèmes Igor et Mapbox, tous deux sur
 * Mapbox Standard, ni pour le repli de Lagune et Ardoise sur Standard), retiré sinon et à la fin de la carte. Les tuiles
 * « mapbox:// » de Lagune et Ardoise partent telles quelles (Geo.entetes ne les signe pas). [retire] n'enlève que
 * l'intercepteur qu'on a soi-même posé (une ancienne carte ne retire pas celui de la nouvelle).
 */
class SignatureSite private constructor(private val geo: Geo) : HttpServiceInterceptorInterface {
    override fun onRequest(request: HttpRequest, continuation: HttpServiceInterceptorRequestContinuation) {
        if (request.method == HttpMethod.GET) {
            val entetes = runCatching { geo.entetes("GET", request.url) }.getOrNull()
            // Une table d'en-têtes qui refuserait l'ajout : la requête part sans signature (le site la refusera), sans casser le moteur.
            if (entetes != null) runCatching { request.headers.putAll(entetes) }
        }
        continuation.run(HttpRequestOrResponse(request))
    }

    override fun onResponse(response: HttpResponse, continuation: HttpServiceInterceptorResponseContinuation) {
        continuation.run(response)
    }

    companion object {
        private val unique = PoseUnique<SignatureSite> { HttpServiceFactory.setHttpServiceInterceptor(it) }

        /** Pose la signature pour [geo] (rien sans igor-geo) ; le jeton rendu sert à la retirer. */
        fun pose(geo: Geo?): SignatureSite? = unique.pose(geo?.let(::SignatureSite))

        /** Retire la signature si [jeton] est encore celle qui est posée ; sinon ne fait rien. */
        fun retire(jeton: SignatureSite?) = unique.retire(jeton)
    }
}
