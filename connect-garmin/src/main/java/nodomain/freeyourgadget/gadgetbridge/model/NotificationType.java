/*  Igor Connect : remplaçant minimal, au même nom, d'une classe du cœur de Gadgetbridge (voir GADGETBRIDGE.md).
    Ce fichier fait partie d'Igor Connect, sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.model;

import java.util.Locale;

/** Les seules sortes de notification employées par Igor Connect. */
public enum NotificationType {
    UNKNOWN,
    GENERIC_EMAIL,
    GENERIC_PHONE,
    GENERIC_SMS,
    GENERIC_CHAT,
    ;

    public String getFixedValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Comme dans Gadgetbridge : « generic_phone », « generic_sms »… ; le reste est « generic ». */
    public String getGenericType() {
        switch (this) {
            case GENERIC_EMAIL:
            case GENERIC_SMS:
            case GENERIC_PHONE:
                return getFixedValue();
            case GENERIC_CHAT:
                return "generic_chat";
            default:
                return "generic";
        }
    }
}
