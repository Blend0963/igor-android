/*  Igor Connect : remplace, pour l'intercepteur AGPS, ce que Gadgetbridge lit dans GarminSupport (getAgpsFile, un
    DocumentFile choisi dans un dossier) et dans les préférences de l'appareil (adresses connues, état, heure de mise à
    jour). Ici, le fichier vient du dépôt privé de Connect, choisi par l'utilisateur dans l'application Igor, et chaque
    demande est rapportée sans sa requête (le chemin seul).
    Ce fichier fait partie d'Igor Connect, sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.agps;

import androidx.annotation.Nullable;

public interface AgpsSource {
    /** Le fichier gardé pour ce chemin (sans la requête), ou null s'il n'y en a pas. */
    @Nullable
    byte[] getAgpsFile(String path);

    /**
     * La montre a demandé ce chemin ; [result] dit ce qui lui a été répondu : une valeur de
     * work.igor.connect.contrat.ResultatAgps (« servi », « inchange », « absent », « trop_vieux »…).
     */
    void onAgpsRequest(String path, String result);

    /** L'heure (ms), pour l'âge d'un fichier RxNetworks. */
    default long nowMillis() {
        return System.currentTimeMillis();
    }

    /** Aucun fichier : toute demande est refusée (comme avant l'AGPS). */
    AgpsSource NONE = new AgpsSource() {
        @Override
        public byte[] getAgpsFile(final String path) {
            return null;
        }

        @Override
        public void onAgpsRequest(final String path, final String result) {
        }
    };
}
