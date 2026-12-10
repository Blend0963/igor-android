/*  Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect :
    - toujours actif (Gadgetbridge le soumet à la préférence « Send fake OAuth responses ») : la montre se croit
      authentifiée, sans Internet, et demande alors la météo ;
    - sans la notification « authentification expirée » (ni préférences, ni Android) ;
    - les journaux n'écrivent ni adresse ni jeton.
    Les jetons sont des UUID aléatoires, inventés à chaque réponse ; seul le jeton de renouvellement envoyé par la
    montre lui est rendu tel quel (comme Gadgetbridge), sans jamais quitter le téléphone.
    Le fichier d'origine n'a pas d'en-tête ; Gadgetbridge est sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.interceptors;


import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiHttp;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.GarminHttpRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.GarminHttpResponse;

public class OauthInterceptor implements HttpInterceptor {
    private static final Logger LOG = LoggerFactory.getLogger(OauthInterceptor.class);

    private static final Gson GSON = new GsonBuilder()
            //.serializeNulls()
            .create();

    public OauthInterceptor() {
    }

    @Override
    public boolean supports(@NonNull final GarminHttpRequest request) {
        return request.getPath().startsWith("/api/oauth/") ||
                request.getPath().startsWith("/oauth/") ||
                request.getPath().startsWith("/oauthTokenExchangeService/");
    }

    @Override
    @Nullable
    public GarminHttpResponse handle(@NonNull final GarminHttpRequest request) {
        if (request.getRawRequest().getMethod() != GdiHttp.RawResourceRequest.HTTPMethod.POST) {
            LOG.warn("Known OAuth requests should be POST");
            return null;
        }

        final Set<String> scopes = new LinkedHashSet<>(Arrays.asList(
                // Swim 2
                "GCS_EPHEMERIS_SONY_READ",
                // Venu 3
                "GCS_CIQ_APPSTORE_MOBILE_READ",
                "GCS_EMERGENCY_ASSISTANCE_CREATE",
                "GCS_GEOLOCATION_ELEVATION_READ",
                "GCS_IMAGE_READ",
                "GCS_LIVETRACK_FIT_CREATE",
                "GCS_LIVETRACK_FIT_READ",
                "GCS_LIVETRACK_FIT_UPDATE",
                "OMT_GOLF_SUBSCRIPTION_READ",
                "OMT_SUBSCRIPTION_READ",
                // Enduro 3
                "CSE_CDS_ACCOUNT_READ",
                "GCS_CIQ_APPSTORE_MOBILE_READ",
                "GCS_DEVICE_INSTRUCTION_OUTDOOR_READ",
                "GCS_EMERGENCY_ASSISTANCE_CREATE",
                "GCS_EPHEMERIS_SONY_READ",
                "GCS_GEOLOCATION_ELEVATION_READ",
                "GCS_IMAGE_STORAGE_READ",
                "GCS_LIVETRACK_FIT_CREATE",
                "GCS_LIVETRACK_FIT_READ",
                "GCS_LIVETRACK_FIT_UPDATE",
                "GCS_LIVE_EVENT_SHARING_CREATE",
                "GCS_LTE_SIGNAL_UPDATE",
                "GCS_MESSAGING_FITNESS_CREATE",
                "GCS_MESSAGING_FITNESS_READ",
                "GCS_MESSAGING_FITNESS_UPDATE",
                "GCS_STOCKS_READ",
                "GCS_TIDE_READ",
                "GCS_WEATHER_RACEDAY_READ",
                "MARINE_SERVER_ACCESS",
                "MARINE_SERVER_CHARTS_SUBSCRIPTION_READ",
                "MARINE_SERVER_CHARTS_SUBSCRIPTION_WRITE",
                "OMT_BIRDSEYE_READ",
                "OMT_OUTDOOR_MAP_SUBSCRIPTION_CREATE",
                "OMT_OUTDOOR_MAP_SUBSCRIPTION_DELETE",
                "OMT_OUTDOOR_MAP_SUBSCRIPTION_READ",
                "OMT_SUBSCRIPTION_READ",
                "YAR_BILLING_SUBSCRIBER_READ",
                "YAR_INREACH_HERMES_READ",
                "YAR_INREACH_IRIS_CREATE",
                "YAR_INREACH_IRIS_READ",
                "YAR_INREACH_IRIS_UPDATE",
                "YAR_INREACH_VOICE_EVENT_CREATE"
        ));

        if (request.getPath().equals("/oauth/connect_exchange/token")) {
            // The connect_exchange endpoint belongs to the same service as /oauth/refresh_token/token
            // and expects a regular snake_case OAuth response. With the camelCase connectToIT format,
            // the watch discards the token, retries every minute and never requests weather (#6537).
            final RefreshResponse exchangeResponse = new RefreshResponse();
            exchangeResponse.access_token = UUID.randomUUID().toString();
            exchangeResponse.token_type = "Bearer";
            exchangeResponse.expires_in = 7776000;
            exchangeResponse.scope = String.join(" ", scopes);
            exchangeResponse.refresh_token = UUID.randomUUID().toString();
            exchangeResponse.refresh_token_expires_in = "31536000";
            exchangeResponse.customerId = UUID.randomUUID().toString();

            final GarminHttpResponse response = new GarminHttpResponse();
            response.setStatus(200);
            response.setBody(GSON.toJson(exchangeResponse).getBytes(StandardCharsets.UTF_8));
            response.getHeaders().put("Content-Type", "application/json");
            return response;
        } else if (request.getPath().equals("/oauthTokenExchangeService/connectToIT")) {
            final AuthorizationResponse authorizationResponse = new AuthorizationResponse();
            authorizationResponse.accessToken = UUID.randomUUID().toString();
            authorizationResponse.tokenType = "Bearer";
            authorizationResponse.refreshToken = UUID.randomUUID().toString();
            authorizationResponse.expiresIn = 7776000;
            authorizationResponse.scope = String.join(" ", scopes);
            authorizationResponse.refreshTokenExpiresIn = "31536000";
            authorizationResponse.customerId = UUID.randomUUID().toString();

            final GarminHttpResponse response = new GarminHttpResponse();
            response.setStatus(200);
            response.setBody(GSON.toJson(authorizationResponse).getBytes(StandardCharsets.UTF_8));
            response.getHeaders().put("Content-Type", "application/json");
            return response;
        } else if (request.getPath().equals("/api/oauth/token") || request.getPath().equals("/oauth/refresh_token/token")) {
            // Attempt to keep the same refresh token
            final String refreshToken;
            if (request.getRawRequest().hasRawBody()) {
                // grant_type=refresh_token&refresh_token=xxxxxxx&client_id=yyyyyyyy
                final String body = request.getRawRequest().getRawBody().toStringUtf8();
                final String[] args = body.split("&");
                final Map<String, String> queryParameters = Arrays.stream(args)
                        .map(a -> a.split("="))
                        .filter(a -> a.length == 2)
                        .collect(Collectors.toMap(a -> a[0], a -> a[1]));
                if (queryParameters.containsKey("refresh_token")) {
                    refreshToken = queryParameters.get("refresh_token");
                } else {
                    LOG.warn("Failed to find refresh_token in parameters");
                    refreshToken = UUID.randomUUID().toString();
                }
            } else {
                LOG.warn("Oauth refresh request has no body");
                refreshToken = UUID.randomUUID().toString();
            }

            final RefreshResponse refreshResponse = new RefreshResponse();
            refreshResponse.access_token = UUID.randomUUID().toString();
            refreshResponse.token_type = "Bearer";
            refreshResponse.expires_in = 7776000;
            refreshResponse.scope = String.join(" ", scopes);
            refreshResponse.refresh_token = refreshToken;
            refreshResponse.refresh_token_expires_in = "31536000";
            refreshResponse.customerId = UUID.randomUUID().toString();

            final GarminHttpResponse response = new GarminHttpResponse();
            response.setStatus(200);
            response.setBody(GSON.toJson(refreshResponse).getBytes(StandardCharsets.UTF_8));
            response.getHeaders().put("Content-Type", "application/json");
            return response;
        } else {
            LOG.warn("Unknown OAuth path");
        }

        return null;
    }

    public static class AuthorizationResponse {
        public String accessToken;
        public String tokenType;
        public String refreshToken;
        public int expiresIn;
        public String scope;
        public String refreshTokenExpiresIn;
        public String customerId;
    }

    public static class RefreshResponse {
        public String access_token;
        public String token_type;
        public int expires_in;
        public String scope;
        public String refresh_token;
        public String refresh_token_expires_in;
        public String customerId;
    }
}
