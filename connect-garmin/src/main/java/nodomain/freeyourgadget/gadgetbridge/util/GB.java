/*  Igor Connect : remplaçant minimal, au même nom, d'une classe du cœur de Gadgetbridge (voir GADGETBRIDGE.md).
    Ce fichier fait partie d'Igor Connect, sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.util;

/** Les seuls outils de GB employés par le code repris : les vidages hexadécimaux pour le journal. */
public final class GB {
    private GB() {
    }

    public static String hexdump(final byte[] buffer) {
        return buffer == null ? "(null)" : hexdump(buffer, 0, buffer.length);
    }

    public static String hexdump(final byte[] buffer, final int offset, final int length) {
        if (buffer == null) {
            return "(null)";
        }
        final StringBuilder sb = new StringBuilder();
        for (int i = offset; i < Math.min(buffer.length, offset + Math.max(length, 0)); i++) {
            sb.append(String.format("%02x", buffer[i] & 0xff));
        }
        return sb.toString();
    }

    /** Évalué seulement si le journal écrit le message. */
    public static Object lazyHexdump(final byte[] buffer) {
        return new Object() {
            @Override
            public String toString() {
                return hexdump(buffer);
            }
        };
    }

    public static byte[] hexStringToByteArray(final String s) {
        final int len = s.length();
        final byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(s.charAt(i), 16) << 4) + Character.digit(s.charAt(i + 1), 16));
        }
        return data;
    }
}
