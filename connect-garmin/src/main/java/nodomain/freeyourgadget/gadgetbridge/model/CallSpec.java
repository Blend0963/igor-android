/*  Igor Connect : remplaçant minimal, au même nom, d'une classe du cœur de Gadgetbridge (voir GADGETBRIDGE.md).
    Ce fichier fait partie d'Igor Connect, sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.model;

/** Un appel du téléphone (les champs lus par NotificationsHandler). */
public class CallSpec {
    public static final int CALL_UNDEFINED = 0;
    public static final int CALL_ACCEPT = 1;
    public static final int CALL_INCOMING = 2;
    public static final int CALL_OUTGOING = 3;
    public static final int CALL_REJECT = 4;
    public static final int CALL_START = 5;
    public static final int CALL_END = 6;

    private String number;
    private String name;
    private String sourceAppId;
    private int command = CALL_UNDEFINED;

    public String getNumber() { return number; }
    public void setNumber(final String number) { this.number = number; }
    public String getName() { return name; }
    public void setName(final String name) { this.name = name; }
    public String getSourceAppId() { return sourceAppId; }
    public void setSourceAppId(final String sourceAppId) { this.sourceAppId = sourceAppId; }
    public int getCommand() { return command; }
    public void setCommand(final int command) { this.command = command; }
}
