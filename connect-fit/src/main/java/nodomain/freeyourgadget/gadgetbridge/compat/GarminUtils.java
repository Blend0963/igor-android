/*  Ce fichier fait partie de Gadgetbridge (le fichier d'origine n'a pas d'en-tête), sous licence GNU Affero General
    Public License, version 3 ou ultérieure : voir connect-fit/LICENSE. */
// Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect : seulement la conversion des semicercles de
// service/devices/garmin/GarminUtils.java (sans Android, sans protobuf), dans compat/ pour ne pas cacher le fichier
// d'origine, que le protocole (:connect-garmin) reprend en entier.
package nodomain.freeyourgadget.gadgetbridge.compat;

public final class GarminUtils {
    private GarminUtils() {
        // utility class
    }

    /** Watch lat/lon resolution: 180° spans the signed-32-bit range, so 1 semicircle = 180/2^31 degrees. */
    public static final double SEMICIRCLE_DEGREES = 180.0D / 0x80000000L;

    public static double semicirclesToDegrees(final int semicircles) {
        return semicircles * SEMICIRCLE_DEGREES;
    }

    public static int degreesToSemicircles(final double degrees) {
        return (int) Math.round(degrees / SEMICIRCLE_DEGREES);
    }
}
