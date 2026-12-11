/*  Repris de Gadgetbridge (commit 00d8747), modifié pour Igor Connect :
    - l'heure vient d'une horloge donnée (nowMillis), pour les essais, au lieu de System.currentTimeMillis ;
    - getRxNetworksTimestamp : l'heure (ms) écrite dans un fichier RxNetworks, que Connect donne à Igor pour l'âge ;
    - isKnownFormat : un des trois formats connus (tar, RxNetworks, CPE Sony), contrôlé dès que le fichier arrive ;
    - journaux sans contenu du fichier.
    Le fichier d'origine n'a pas d'en-tête ; Gadgetbridge est sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.agps;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

import nodomain.freeyourgadget.gadgetbridge.util.ArrayUtils;
import nodomain.freeyourgadget.gadgetbridge.util.GBTarFile;


public class GarminAgpsFile {
    private static final Logger LOG = LoggerFactory.getLogger(GarminAgpsFile.class);
    private final byte[] bytes;
    private final long nowMillis;

    public static final byte[] GZ_HEADER = new byte[]{(byte) 0x1f, (byte) 0x8b};
    public static final byte[] CPE_RXNETWORKS_HEADER = new byte[]{(byte) 0x01, (byte) 0x00};
    public static final byte[] CPE_SONY_HEADER = new byte[]{(byte) 0x2a, (byte) 0x12, (byte) 0xa0, (byte) 0x02};
    /** 7 jours, en secondes : au-delà, un fichier RxNetworks est refusé (comme Gadgetbridge). */
    public static final int RXNETWORKS_MAX_AGE_S = 604800;

    public GarminAgpsFile(final byte[] bytes) {
        this(bytes, System.currentTimeMillis());
    }

    public GarminAgpsFile(final byte[] bytes, final long nowMillis) {
        this.bytes = bytes;
        this.nowMillis = nowMillis;
    }

    public boolean isValidTar(final String[] constellations) {
        if (!GBTarFile.isTarFile(bytes)) {
            return false;
        }

        final GBTarFile tarFile = new GBTarFile(bytes);
        for (final String constellation : constellations) {
            try {
                final GarminAgpsDataType garminAgpsDataType = GarminAgpsDataType.valueOf(constellation);
                if (!tarFile.containsFile(garminAgpsDataType.getFileName())) {
                    LOG.error("AGPS archive is missing requested file: {}", garminAgpsDataType.getFileName());
                    return false;
                }
            } catch (final IllegalArgumentException e) {
                LOG.error("Device requested unsupported AGPS data type");
                return false;
            }
        }

        return true;
    }

    public boolean isValidRxNetworks() {
        final Long agpsTimestamp = readRxNetworksTimestamp();
        if (agpsTimestamp == null) {
            return false;
        }
        final long agpsAge = nowMillis / 1000L - agpsTimestamp;
        if (agpsAge < 0) {
            LOG.error("rxnetworks AGPS timestamp is in the future");
            return false;
        }
        if (agpsAge > RXNETWORKS_MAX_AGE_S) {
            LOG.error("rxnetworks AGPS timestamp is older than 7 days");
            return false;
        }
        LOG.debug("rx networks AGPS age: {}", agpsAge);
        return true;
    }

    /** Igor Connect : l'heure (ms) écrite dans un fichier RxNetworks, ou null si ce n'en est pas un. */
    public Long getRxNetworksTimestamp() {
        final Long s = readRxNetworksTimestamp();
        return s == null ? null : s * 1000L;
    }

    /** L'heure (s) d'un fichier RxNetworks : gzip, en-tête 01 00, puis 4 octets gros-boutistes (la lecture de Gadgetbridge). */
    private Long readRxNetworksTimestamp() {
        if (!ArrayUtils.startsWith(bytes, GZ_HEADER)) {
            return null;
        }

        try (GZIPInputStream gzis = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            final byte[] header = new byte[CPE_RXNETWORKS_HEADER.length];
            int read = gzis.readNBytes(header, 0, header.length);
            if (read != CPE_RXNETWORKS_HEADER.length || !Arrays.equals(header, CPE_RXNETWORKS_HEADER)) {
                LOG.error("Header in gz file is not agps rxnetworks");
                return null;
            }
            final byte[] timestampBytes = new byte[4];
            read = gzis.readNBytes(timestampBytes, 0, timestampBytes.length);
            if (read != timestampBytes.length) {
                LOG.error("Failed to read rxnetworks timestamp");
                return null;
            }
            // Gadgetbridge lit un int signé : gardé tel quel (une heure d'après 2038 serait lue dans le passé lointain).
            return (long) ByteBuffer.wrap(timestampBytes).order(ByteOrder.BIG_ENDIAN).getInt();
        } catch (final IOException e) {
            LOG.error("Failed to decompress file as gzip");
        }

        return null;
    }

    public boolean isValidSonyCpe() {
        return ArrayUtils.startsWith(bytes, CPE_SONY_HEADER);
    }

    /**
     * Igor Connect : un des formats que l'intercepteur sait servir (archive tar, RxNetworks gzip, CPE Sony). L'âge et
     * les constellations sont vérifiés à chaque demande de la montre, quand on sait ce qu'elle demande.
     */
    public boolean isKnownFormat() {
        return GBTarFile.isTarFile(bytes) || readRxNetworksTimestamp() != null || isValidSonyCpe();
    }

    public byte[] getBytes() {
        return bytes.clone();
    }
}
