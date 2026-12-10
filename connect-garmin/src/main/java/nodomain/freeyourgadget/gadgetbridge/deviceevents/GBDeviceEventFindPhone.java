/*  Igor Connect : remplaçant minimal, au même nom, d'une classe du cœur de Gadgetbridge (voir GADGETBRIDGE.md).
    Ce fichier fait partie d'Igor Connect, sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.deviceevents;

public class GBDeviceEventFindPhone extends GBDeviceEvent {
    public Event event = Event.UNKNOWN;

    public enum Event {
        UNKNOWN,
        START,
        START_VIBRATE,
        STOP,
        VIBRATE,
        RING,
    }
}
