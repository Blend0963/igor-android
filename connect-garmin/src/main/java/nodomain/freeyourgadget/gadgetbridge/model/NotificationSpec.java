/*  Igor Connect : remplaçant minimal, au même nom, d'une classe du cœur de Gadgetbridge (voir GADGETBRIDGE.md).
    Ce fichier fait partie d'Igor Connect, sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.model;

import java.util.ArrayList;

/** Une notification à montrer (les champs lus par NotificationsHandler, rien de plus). */
public class NotificationSpec {
    private final int id;
    private long when;
    private String sender;
    private String phoneNumber;
    private String title;
    private String subject;
    private String body;
    private NotificationType type = NotificationType.UNKNOWN;
    private ArrayList<Action> attachedActions;
    private String sourceAppId;
    private String picturePath;

    public NotificationSpec(final int id) {
        this.id = id;
    }

    public int getId() { return id; }
    public long getWhen() { return when; }
    public void setWhen(final long when) { this.when = when; }
    public String getSender() { return sender; }
    public void setSender(final String sender) { this.sender = sender; }
    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(final String phoneNumber) { this.phoneNumber = phoneNumber; }
    public String getTitle() { return title; }
    public void setTitle(final String title) { this.title = title; }
    public String getSubject() { return subject; }
    public void setSubject(final String subject) { this.subject = subject; }
    public String getBody() { return body; }
    public void setBody(final String body) { this.body = body; }
    public NotificationType getType() { return type; }
    public void setType(final NotificationType type) { this.type = type; }
    public ArrayList<Action> getAttachedActions() { return attachedActions; }
    public void setAttachedActions(final ArrayList<Action> attachedActions) { this.attachedActions = attachedActions; }
    public String getSourceAppId() { return sourceAppId; }
    public void setSourceAppId(final String sourceAppId) { this.sourceAppId = sourceAppId; }
    public String getPicturePath() { return picturePath; }
    public void setPicturePath(final String picturePath) { this.picturePath = picturePath; }

    public static class Action {
        public static final int TYPE_UNDEFINED = -1;
        public static final int TYPE_WEARABLE_SIMPLE = 0;
        public static final int TYPE_WEARABLE_REPLY = 1;
        public static final int TYPE_SYNTHETIC_REPLY_PHONENR = 2;
        public static final int TYPE_SYNTHETIC_DISMISS = 3;
        public static final int TYPE_SYNTHETIC_DISMISS_ALL = 4;
        public static final int TYPE_SYNTHETIC_MUTE = 5;
        public static final int TYPE_SYNTHETIC_OPEN = 6;
        public static final int TYPE_CUSTOM_SIMPLE = 7;
        public static final int TYPE_CUSTOM_REPLY = 8;

        private int type = TYPE_UNDEFINED;
        private long handle;
        private String title;

        public Action() {
        }

        public Action(final int type, final long handle, final String title) {
            this.type = type;
            this.handle = handle;
            this.title = title;
        }

        public int getType() { return type; }
        public long getHandle() { return handle; }
        public String getTitle() { return title; }

        public boolean isReply() {
            return type == TYPE_WEARABLE_REPLY || type == TYPE_SYNTHETIC_REPLY_PHONENR || type == TYPE_CUSTOM_REPLY;
        }
    }
}
