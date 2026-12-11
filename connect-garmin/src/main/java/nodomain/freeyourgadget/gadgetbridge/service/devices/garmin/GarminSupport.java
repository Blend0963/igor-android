/*  Igor Connect : remplaçant, au même nom, de GarminSupport de Gadgetbridge (voir GADGETBRIDGE.md).
    Dans Gadgetbridge, GarminSupport est la classe Android qui tient la montre (file BLE, base, préférences).
    Ici, ce n'est plus que ce que le code repris appelle sur elle ; l'enchaînement lui-même (ouverture,
    synchronisation, archivage) est réécrit en Kotlin dans work.igor.connect.montre.Session, en suivant
    GarminSupport.java du commit 87c7c32.
    Ce fichier fait partie d'Igor Connect, sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin;

import java.util.UUID;

import androidx.annotation.Nullable;

import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEvent;
import nodomain.freeyourgadget.gadgetbridge.model.WeatherSpec;
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCalendar;
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCore;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.agps.AgpsSource;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.GFDIMessage;

public interface GarminSupport {
    /** Un message GFDI complet (décodé de COBS), ou null s'il n'est pas encore complet. */
    void onMessage(byte[] message);

    /** Écrire des octets sur une caractéristique de la montre (mis en file, dans l'ordre). */
    void write(UUID characteristic, byte[] value);

    void sendOutgoingMessage(String taskName, GFDIMessage message);

    void evaluateGBDeviceEvent(GBDeviceEvent deviceEvent);

    void addFileToDownloadList(FileTransferHandler.DirectoryEntry directoryEntry);

    void onFileDownloadProgress(int progress);

    /** Remplace l'écriture du fichier sur le stockage (saveFileToExternalStorage) : le fichier est entier. */
    void onFileDownloaded(FileTransferHandler.DirectoryEntry directoryEntry, byte[] contents);

    /** Le répertoire de la montre est lu (ses fichiers sont en file). */
    void onDirectoryParsed();

    /** Le pouls en direct (canal REALTIME_HR) : [type][bpm][repos]. */
    void onRealtimeHeartRate(int type, int heartRate, int resting);

    /** Un gestionnaire temporaire (FitLocalMessageHandler) a fini : il se retire de la liste. */
    void unregisterHandler(MessageHandler handler);

    /** Remplace le singleton Weather de Gadgetbridge : la météo donnée par Igor, ou null s'il n'y en a pas. */
    @Nullable
    WeatherSpec getWeatherSpec();

    /** La montre a demandé la météo (HTTP) ; [served] : une réponse lui a été donnée. */
    void onWeatherRequested(boolean served);

    /**
     * Igor Connect, pour le diagnostic : chaque entrée du répertoire de la montre, telle qu'elle est lue (même celles
     * qui ne sont pas téléchargées). [flags] : les drapeaux du fichier (0x10 : archivé).
     */
    default void onDirectoryEntry(int dataType, int subType, int size, int flags) {
    }

    /** Remplace getAgpsFile de Gadgetbridge : les fichiers AGPS gardés par Connect ; par défaut, aucun. */
    default AgpsSource getAgpsSource() {
        return AgpsSource.NONE;
    }

    /**
     * Igor Connect (montre-fin, § 4) : la montre demande les événements de l'agenda. La réponse est faite tout de
     * suite, avec ce qui est gardé ; par défaut, aucun événement (comme Gadgetbridge quand l'agenda est éteint).
     */
    default GdiCalendar.CalendarEventsResponse onCalendarEventsRequest(GdiCalendar.CalendarEventsRequest request) {
        return GdiCalendar.CalendarEventsResponse.newBuilder().setStatus(GdiCalendar.CalendarEventsResponse.ResponseStatus.OK).build();
    }

    /** Igor Connect (montre-fin, § 4) : la montre demande la position du téléphone ; par défaut, aucune. */
    default GdiCore.GetLocationResponse onLocationRequest() {
        return GdiCore.GetLocationResponse.newBuilder().setStatus(GdiCore.GetLocationResponse.Status.NO_VALID_LOCATION).build();
    }

    /** Igor Connect (montre-fin, § 4) : la réponse de la montre à « trouver la montre » (ou à son arrêt). */
    default void onFindMyWatchResponse(boolean ok) {
    }
}
