/*  Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect : sans evaluate (la Session le lit).
    Le fichier d'origine n'a pas d'en-tête ; Gadgetbridge est sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents;

import java.util.List;

import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEvent;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.RecordDefinition;


public class IncomingFitDefinitionDeviceEvent extends GBDeviceEvent {
    public List<RecordDefinition> getRecordDefinitions() {
        return recordDefinitions;
    }

    private final List<RecordDefinition> recordDefinitions;

    public IncomingFitDefinitionDeviceEvent(List<RecordDefinition> recordDefinitions) {
        this.recordDefinitions = recordDefinitions;
    }
}
