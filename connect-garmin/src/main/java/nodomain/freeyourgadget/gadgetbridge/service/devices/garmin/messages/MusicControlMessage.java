/*  Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect : PLAY et PAUSE donnent un événement.
    Le fichier d'origine n'a pas d'en-tête ; Gadgetbridge est sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages;


import java.util.Collections;
import java.util.List;

import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEvent;
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventMusicControl;

public class MusicControlMessage extends GFDIMessage {

    private static final MusicControlCapabilitiesMessage.GarminMusicControlCommand[] commands = MusicControlCapabilitiesMessage.GarminMusicControlCommand.values();
    private final GBDeviceEventMusicControl event;

    public MusicControlMessage(GarminMessage garminMessage, MusicControlCapabilitiesMessage.GarminMusicControlCommand command) {
        this.event = new GBDeviceEventMusicControl();
        this.garminMessage = garminMessage;
        switch (command) {
            case TOGGLE_PLAY_PAUSE:
                event.event = GBDeviceEventMusicControl.Event.PLAYPAUSE;
                break;
            case SKIP_TO_NEXT_ITEM:
                event.event = GBDeviceEventMusicControl.Event.NEXT;
                break;
            case SKIP_TO_PREVIOUS_ITEM:
                event.event = GBDeviceEventMusicControl.Event.PREVIOUS;
                break;
            case VOLUME_UP:
                event.event = GBDeviceEventMusicControl.Event.VOLUMEUP;
                break;
            case VOLUME_DOWN:
                event.event = GBDeviceEventMusicControl.Event.VOLUMEDOWN;
                break;
            // Igor Connect : lecture et pause seules (Gadgetbridge les laisse sans événement).
            case PLAY:
                event.event = GBDeviceEventMusicControl.Event.PLAY;
                break;
            case PAUSE:
                event.event = GBDeviceEventMusicControl.Event.PAUSE;
                break;
        }

        this.statusMessage = this.getStatusMessage();
    }

    public static MusicControlMessage parseIncoming(MessageReader reader, GarminMessage garminMessage) {
        MusicControlCapabilitiesMessage.GarminMusicControlCommand command = commands[reader.readByte()];

        return new MusicControlMessage(garminMessage, command);
    }

    @Override
    public List<GBDeviceEvent> getGBDeviceEvent() {
        return Collections.singletonList(event);
    }

    @Override
    protected boolean generateOutgoing() {
        return false;
    }
}
