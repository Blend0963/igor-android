/*  Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect :
    - seulement les ressources brutes (RawResourceRequest) : les requêtes web des applications Connect IQ restent
      refusées par HttpHandler, sans être lues ;
    - java.net.URI au lieu d'android.net.Uri (une simple lecture de l'adresse : aucune connexion n'est ouverte) ;
    - la lecture de la requête (query) est faite ici au lieu d'HttpUtils ;
    - pas d'envoi du corps vers Internet (getBodyToSend n'est pas repris).
    Le fichier d'origine n'a pas d'en-tête ; Gadgetbridge est sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiHttp;

public class GarminHttpRequest {
    private final GdiHttp.RawResourceRequest rawRequest;

    private final int messageRequestId;

    private final String method;
    private final URI uri;
    private final Map<String, String> headers;

    /** Lève URISyntaxException si l'adresse n'est pas lisible (la requête est alors refusée). */
    public GarminHttpRequest(final GdiHttp.RawResourceRequest rawRequest,
                             final int messageRequestId) throws URISyntaxException {
        this.messageRequestId = messageRequestId;
        this.rawRequest = rawRequest;
        this.method = rawRequest.getMethod().name();
        this.uri = new URI(rawRequest.getUrl());
        this.headers = headersToMap(rawRequest.getHeadersList());
    }

    public int getMessageRequestId() {
        return messageRequestId;
    }

    public GdiHttp.RawResourceRequest getRawRequest() {
        return rawRequest;
    }

    public String getDomain() {
        return uri.getHost();
    }

    public String getPath() {
        final String path = uri.getPath();
        return path == null ? "" : path;
    }

    public byte[] getBody() {
        return rawRequest.getRawBody().toByteArray();
    }

    public String getMethod() {
        return method;
    }

    public Map<String, String> getQuery() {
        final Map<String, String> ret = new LinkedHashMap<>();
        final String query = uri.getRawQuery();
        if (query == null || query.isEmpty()) {
            return ret;
        }
        for (final String pair : query.split("&")) {
            final int eq = pair.indexOf('=');
            final String key = eq < 0 ? pair : pair.substring(0, eq);
            final String value = eq < 0 ? "" : pair.substring(eq + 1);
            try {
                ret.put(URLDecoder.decode(key, "UTF-8"), URLDecoder.decode(value, "UTF-8"));
            } catch (final Exception e) {
                // un paramètre illisible est ignoré
            }
        }
        return ret;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    private static Map<String, String> headersToMap(final List<GdiHttp.RawResourceRequest.HTTPHeader> headers) {
        final Map<String, String> ret = new HashMap<>();
        for (final GdiHttp.RawResourceRequest.HTTPHeader header : headers) {
            ret.put(header.getKey().toLowerCase(Locale.ROOT), header.getValue());
        }
        return ret;
    }
}
