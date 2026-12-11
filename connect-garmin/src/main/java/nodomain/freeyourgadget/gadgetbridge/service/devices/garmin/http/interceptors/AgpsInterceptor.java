/*  Copyright (C) 2024-2026 kuhy, José Rebelo, Daniele Gobbetti, Thomas Kuehne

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
// Repris de Gadgetbridge (commit 00d8747), modifié pour Igor Connect :
// - seulement api.gcs.garmin.com (pas le domaine chinois), et seulement les chemins /ephemeris/… et /rxnetworks/…
//   (DonneesAgps.cheminValide : pas de « .. », caractères simples) ; tout le reste est refusé comme avant ;
// - le fichier vient d'AgpsSource (le dépôt privé de Connect, rempli par l'application Igor), rangé par chemin SANS la
//   requête, au lieu d'un DocumentFile rangé par adresse complète ; aucun accès à Internet ;
// - chaque demande est rapportée à AgpsSource.onAgpsRequest (chemin et résultat) au lieu des préférences
//   (saveKnownUrl, reportError, l'écouteur d'envoi réussi) ;
// - 1 Mo au plus : un fichier plus gros est refusé (Gadgetbridge levait une exception à la lecture) ;
// - un RxNetworks trop vieux et un RxNetworks daté dans le futur sont distingués d'un format faux, pour le dire à
//   l'utilisateur ; l'heure vient d'AgpsSource.nowMillis ;
// - journaux sans adresse ni contenu.
// Restent ceux de Gadgetbridge : etag MD5 entre guillemets, 304 si If-None-Match est le même, « cache-control:
// max-age=14400 », contrôle du format selon la demande (tar filtré par les constellations demandées, RxNetworks en
// gzip de 7 jours au plus, CPE Sony), Content-Type repris d'Accept.

package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.interceptors;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.Objects;

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.agps.AgpsSource;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.agps.GarminAgpsFile;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.GarminHttpRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.GarminHttpResponse;
import nodomain.freeyourgadget.gadgetbridge.util.GB;
import work.igor.connect.contrat.DonneesAgps;
import work.igor.connect.contrat.ResultatAgps;

public class AgpsInterceptor implements HttpInterceptor {
    private static final Logger LOG = LoggerFactory.getLogger(AgpsInterceptor.class);
    private static final String QUERY_CONSTELLATIONS = "constellations";
    public static final String DOMAIN = "api.gcs.garmin.com";
    private final AgpsSource source;

    public AgpsInterceptor(final AgpsSource source) {
        this.source = source;
    }

    @Override
    public boolean supports(@NonNull final GarminHttpRequest request) {
        return DOMAIN.equals(request.getDomain()) && DonneesAgps.Companion.cheminValide(request.getPath());
    }

    @Override
    @Nullable
    public GarminHttpResponse handle(@NonNull final GarminHttpRequest request) {
        final String path = request.getPath();
        final String result;
        final GarminHttpResponse response;
        final byte[] rawBytes = source.getAgpsFile(path);
        if (rawBytes == null) {
            LOG.warn("No AGPS data for the requested path");
            result = ResultatAgps.ABSENT;
            response = null;
        } else if (rawBytes.length > DonneesAgps.TAILLE_MAX) {
            LOG.warn("AGPS data is too big");
            result = ResultatAgps.TROP_GROS;
            response = null;
        } else {
            response = new GarminHttpResponse();
            result = answer(request, rawBytes, response);
        }
        source.onAgpsRequest(path, result);
        if (ResultatAgps.SERVI.equals(result) || ResultatAgps.INCHANGE.equals(result)) {
            return response;
        }
        return null;
    }

    /** La réponse de Gadgetbridge, remplie dans [response] ; rend le résultat (servi, inchangé ou la raison du refus). */
    private String answer(final GarminHttpRequest request, final byte[] rawBytes, final GarminHttpResponse response) {
        final String fileHash = GB.hexdump(md5(rawBytes)).toLowerCase(Locale.ROOT);
        final String etag = "\"" + fileHash + "\"";
        response.getHeaders().put("etag", etag);

        if (request.getHeaders().containsKey("if-none-match")) {
            // Check checksum
            final String ifNoneMatch = request.getHeaders().get("if-none-match");
            if (etag.equals(ifNoneMatch)) {
                response.setBody(new byte[0]);
                response.setStatus(304);
                return ResultatAgps.INCHANGE;
            }
        }
        response.getHeaders().put("cache-control", "max-age=14400");

        // Run some sanity checks on known agps file formats
        final GarminAgpsFile garminAgpsFile = new GarminAgpsFile(rawBytes, source.nowMillis());
        if (request.getQuery().containsKey(QUERY_CONSTELLATIONS)) {
            final String[] requestedConstellations = Objects.requireNonNull(request.getQuery().get(QUERY_CONSTELLATIONS)).split(",");
            if (!garminAgpsFile.isValidTar(requestedConstellations)) {
                return ResultatAgps.FORMAT;
            }
        } else if (request.getPath().contains(("/rxnetworks/"))) {
            final Long timestamp = garminAgpsFile.getRxNetworksTimestamp();
            if (timestamp == null) {
                return ResultatAgps.FORMAT;
            }
            if (!garminAgpsFile.isValidRxNetworks()) {
                return timestamp > source.nowMillis() ? ResultatAgps.DATE_FUTURE : ResultatAgps.TROP_VIEUX;
            }
        } else if (request.getPath().startsWith(("/ephemeris/cpe/sony"))) {
            if (!garminAgpsFile.isValidSonyCpe()) {
                return ResultatAgps.FORMAT;
            }
        } else {
            LOG.warn("Refusing to send agps for unknown url");
            return ResultatAgps.INCONNU;
        }

        LOG.info("Sending new AGPS data (length: {}) to the device", rawBytes.length);

        if (request.getHeaders().containsKey("accept")) {
            response.getHeaders().put("Content-Type", request.getHeaders().get("accept"));
        } else {
            response.getHeaders().put("Content-Type", "application/octet-stream");
        }

        response.setStatus(200);
        response.setBody(rawBytes);
        return ResultatAgps.SERVI;
    }

    /** CheckSums.md5 de Gadgetbridge. */
    private static byte[] md5(final byte[] data) {
        try {
            return MessageDigest.getInstance("MD5").digest(data);
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
