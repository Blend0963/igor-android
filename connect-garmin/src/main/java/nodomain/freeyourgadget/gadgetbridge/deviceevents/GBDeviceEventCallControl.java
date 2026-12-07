/*  Igor Connect : remplaçant minimal, au même nom, d'une classe du cœur de Gadgetbridge (voir GADGETBRIDGE.md).
    Ce fichier fait partie d'Igor Connect, sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.deviceevents;

public class GBDeviceEventCallControl extends GBDeviceEvent {
    public Event event = Event.UNKNOWN;

    public GBDeviceEventCallControl() {
    }

    public GBDeviceEventCallControl(final Event event) {
        this.event = event;
    }

    public enum Event {
        UNKNOWN,
        ACCEPT,
        END,
        INCOMING,
        OUTGOING,
        REJECT,
        START,
        IGNORE,
    }
}
