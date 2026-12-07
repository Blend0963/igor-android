/*  Igor Connect : remplaçant minimal, au même nom, d'une classe du cœur de Gadgetbridge (voir GADGETBRIDGE.md).
    Ce fichier fait partie d'Igor Connect, sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.deviceevents;

public class GBDeviceEventNotificationControl extends GBDeviceEvent {
    public long handle;
    public String phoneNumber;
    public String reply;
    public String title;
    public Event event = Event.UNKNOWN;

    public enum Event {
        UNKNOWN,
        DISMISS,
        DISMISS_ALL,
        OPEN,
        MUTE,
        REPLY,
    }
}
