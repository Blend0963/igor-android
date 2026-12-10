/*  Repris de Gadgetbridge (commit 87c7c32), sans changement.
    Le fichier d'origine n'a pas d'en-tête ; Gadgetbridge est sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.interceptors

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.GarminHttpRequest
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.GarminHttpResponse

interface HttpInterceptor {
    fun supports(request: GarminHttpRequest): Boolean
    fun handle(request: GarminHttpRequest): GarminHttpResponse?
}
