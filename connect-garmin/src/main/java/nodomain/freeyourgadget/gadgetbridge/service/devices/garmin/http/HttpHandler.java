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
// n'en aura jamais (pas de permission INTERNET ; aucune connexion n'est ouverte ici). Seuls trois intercepteurs sont
// repris, qui répondent eux-mêmes : WeatherInterceptor (la météo donnée par Igor), OauthInterceptor (de faux jetons,
// pour que la montre demande la météo) et AgpsInterceptor (les données satellites que l'utilisateur a choisies dans
// Igor, servies depuis le dépôt de Connect). FirewallInterceptor n'est pas repris : tout le reste est refusé par défaut,
// comme le faisait Gadgetbridge pour une requête bloquée (NETWORK_REQUEST_TIMED_OUT). Ne sont lues que les ressources
// brutes (RawResourceRequest, celles de la montre elle-même) ; les requêtes des applications Connect IQ, les envois
// de formulaires et les réponses par data_xfer (DataTransferHandler n'est pas repris) sont refusés. La page web à
// ouvrir (OpenWebpageNotification) est ignorée, comme dans Gadgetbridge. Aucune adresse n'est écrite au journal.
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http;

import com.google.protobuf.ByteString;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiHttp;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.GarminSupport;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.interceptors.AgpsInterceptor;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.interceptors.HttpInterceptor;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.interceptors.OauthInterceptor;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.interceptors.WeatherInterceptor;

public class HttpHandler {
    private static final Logger LOG = LoggerFactory.getLogger(HttpHandler.class);

    private final List<HttpInterceptor> interceptors;

    public HttpHandler(final GarminSupport deviceSupport) {
        this.interceptors = Arrays.asList(
                new AgpsInterceptor(deviceSupport.getAgpsSource()),
                new WeatherInterceptor(deviceSupport),
                new OauthInterceptor()
        );
    }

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
        LOG.debug("Got rawRequest {}", messageRequestId);

        if (rawRequest.getFormsCount() > 0 || (rawRequest.hasUseDataXfer() && rawRequest.getUseDataXfer())) {
            LOG.debug("Refusing rawRequest {} (form or data_xfer)", messageRequestId);
            return refused();
        }

        final GarminHttpRequest request;
        try {
            request = new GarminHttpRequest(rawRequest, messageRequestId);
        } catch (final Exception e) {
            LOG.debug("Refusing rawRequest {} (unreadable url)", messageRequestId);
            return refused();
        }

        final GarminHttpResponse response = handleRequest(request);

        if (response == null || !response.isComplete()) {
            LOG.debug("Refusing rawRequest {}", messageRequestId);
            return refused();
        }

        final GdiHttp.RawResourceResponse raw = createRawResponse(request, response);
        return raw != null ? raw : refused();
    }

    private static GdiHttp.RawResourceResponse refused() {
        return GdiHttp.RawResourceResponse.newBuilder()
                .setStatus(GdiHttp.RawResourceResponse.ResponseStatus.NETWORK_REQUEST_TIMED_OUT)
                .build();
    }

    private GarminHttpResponse handleRequest(final GarminHttpRequest request) {
        for (final HttpInterceptor interceptor : interceptors) {
            if (interceptor.supports(request)) {
                LOG.debug("Handling request to {}", interceptor.getClass().getSimpleName());
                try {
                    return interceptor.handle(request);
                } catch (final Exception e) {
                    LOG.warn("Interceptor failed: {}", e.getClass().getSimpleName());
                    return null;
                }
            }
        }
        return null;
    }

    public static GdiHttp.RawResourceResponse createRawResponse(
            final GarminHttpRequest request,
            final GarminHttpResponse response
    ) {
        final List<GdiHttp.RawResourceResponse.HTTPHeader> responseHeaders = new ArrayList<>();
        for (final Map.Entry<String, String> h : response.getHeaders().entrySet()) {
            responseHeaders.add(
                    GdiHttp.RawResourceResponse.HTTPHeader.newBuilder()
                            .setKey(h.getKey())
                            .setValue(h.getValue())
                            .build()
            );
        }

        final byte[] responseBody;
        if ("gzip".equals(request.getHeaders().get("accept-encoding"))) {
            LOG.debug("Compressing response");
            responseHeaders.add(
                    GdiHttp.RawResourceResponse.HTTPHeader.newBuilder()
                            .setKey("Content-Encoding")
                            .setValue("gzip")
                            .build()
            );

            final ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (GZIPOutputStream gzos = new GZIPOutputStream(baos)) {
                gzos.write(response.getBody());
                gzos.finish();
                gzos.flush();
                responseBody = baos.toByteArray();
            } catch (final Exception e) {
                LOG.error("Failed to compress response");
                return null;
            }
        } else {
            responseBody = response.getBody();
        }

        return GdiHttp.RawResourceResponse.newBuilder()
                .setStatus(GdiHttp.RawResourceResponse.ResponseStatus.OK)
                .setHttpStatusCode(response.getStatus())
                .setResourceData(ByteString.copyFrom(responseBody))
                .addAllHeaders(responseHeaders)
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
