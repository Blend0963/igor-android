/*  Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect : sans evaluate(Context, GBDevice), lu par la Session.
    Le fichier d'origine n'a pas d'en-tête ; Gadgetbridge est sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents;


import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEvent;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.FileTransferHandler;

public class FileDownloadedDeviceEvent extends GBDeviceEvent {
    public boolean success = true;
    public FileTransferHandler.DirectoryEntry directoryEntry;
    public String localPath;

}
