/*  Copyright (C) 2024-2026 José Rebelo, kuhy, Daniele Gobbetti, Thomas Kuehne

    This file is part of Gadgetbridge.

    Gadgetbridge is free software: you can redistribute it and/or modify
    it under the terms of the GNU Affero General Public License as published
    by the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    Gadgetbridge is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Affero General Public License for more details.

    You should have received a copy of the GNU Affero General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>. */
// Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect : Igor Connect n'a pas accès à Internet et
// refuse TOUTES les requêtes web de la montre. Dans Gadgetbridge, une requête bloquée par FirewallInterceptor
// (domaines de Garmin, pare-feu, pas d'Internet) donne un intercepteur qui rend null, et la montre reçoit
// NETWORK_REQUEST_TIMED_OUT : c'est ce que fait ici chaque requête. Aucun intercepteur n'est repris (ni OAuth, ni
// météo, ni AGPS : ils viendront plus tard par Igor). La page web à ouvrir (OpenWebpageNotification) est ignorée,
// comme dans Gadgetbridge.
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiHttp;

public class HttpHandler {
    private static final Logger LOG = LoggerFactory.getLogger(HttpHandler.class);

    public GdiHttp.ConnectIQHTTPService handle(final GdiHttp.ConnectIQHTTPService httpService, final int messageRequestId) {
        if (httpService.hasRawResourceRequest()) {
            final GdiHttp.RawResourceResponse rawResponse = handleRawRequest(httpService.getRawResourceRequest(), messageRequestId);
            if (rawResponse != null) {
                return GdiHttp.ConnectIQHTTPService.newBuilder()
                        .setRawResourceResponse(rawResponse)
                        .build();
            }
            return null;
        } else if (httpService.hasConnectIqHttpRequest()) {
            final GdiHttp.ConnectIQHTTPResponse webResponse = handleWebRequest(httpService.getConnectIqHttpRequest(), messageRequestId);
            if (webResponse != null) {
                return GdiHttp.ConnectIQHTTPService.newBuilder()
                        .setConnectIqHttpResponse(webResponse)
                        .build();
            }
            return null;
        } else if (httpService.hasOpenWebpageNotification()) {
            LOG.warn("Got unsupported ShowUrlNotification {}", messageRequestId);
            return null;
        }

        LOG.warn("Unsupported http service request {}", messageRequestId);

        return null;
    }

    public GdiHttp.RawResourceResponse handleRawRequest(final GdiHttp.RawResourceRequest rawRequest,
                                                        final int messageRequestId) {
        // Igor Connect : l'adresse n'est pas écrite au journal (elle peut porter une position ou un identifiant).
        LOG.debug("Refusing rawRequest {}", messageRequestId);
        return GdiHttp.RawResourceResponse.newBuilder()
                .setStatus(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT)
                .build();
    }

    public GdiHttp.ConnectIQHTTPResponse handleWebRequest(final GdiHttp.ConnectIQHTTPRequest webRequest,
                                                          final int messageRequestId) {
        LOG.debug("Refusing webRequest {}", messageRequestId);
        return GdiHttp.ConnectIQHTTPResponse.newBuilder()
                .setStatus(GdiHttp.ConnectIQHTTPResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT)
                .setHttpStatusCode(0)
                .build();
    }
}
