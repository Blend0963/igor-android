/*  Repris de Gadgetbridge (commit 00d8747), sans changement.
    Le fichier d'origine n'a pas d'en-tête ; Gadgetbridge est sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.agps;

public enum GarminAgpsDataType {
    GLONASS("CPE_GLO.BIN"), QZSS("CPE_QZSS.BIN"), GPS("CPE_GPS.BIN"),
    GALILEO("CPE_GAL.BIN");

    private final String fileName;

    GarminAgpsDataType(String fileName) {
        this.fileName = fileName;
    }

    public String getFileName() {
        return fileName;
    }

    public static boolean isValidAgpsDataFileName(String fileName) {
        for (GarminAgpsDataType type: GarminAgpsDataType.values()) {
            if (fileName.equals(type.fileName)) {
                return true;
            }
        }
        return false;
    }
}
