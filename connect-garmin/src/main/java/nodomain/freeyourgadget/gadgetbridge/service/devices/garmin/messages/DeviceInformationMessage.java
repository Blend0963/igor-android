/*  Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect : nom de l'hôte fixe (sans Android), accesseurs du nom
// et du numéro de série, journal sans numéro de série.
    Le fichier d'origine n'a pas d'en-tête ; Gadgetbridge est sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages;


import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEvent;
import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventVersionInfo;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents.MaxPacketSizeDeviceEvent;

public class DeviceInformationMessage extends GFDIMessage {
    public static final String HOST_NAME = "Igor Connect";
    public static final String HOST_MANUFACTURER = "Igor";
    public static final String HOST_DEVICE = "Igor";

    final int ourUnitNumber = -1;
    final int ourSoftwareVersion = 7791;
    final int ourMaxPacketSize = -1;
    private final int incomingProtocolVersion;
    private final int ourProtocolVersion = 150;
    private final int incomingProductNumber;
    private final int ourProductNumber = -1;
    private final String incomingUnitNumber;
    private final int incomingSoftwareVersion;
    private final int incomingMaxPacketSize;
    private final String bluetoothFriendlyName;
    private final String deviceName;
    private final String deviceModel;
    // dual-pairing flags & MAC addresses...
    private final boolean generateOutgoing;
    private String classicAddress;

    public DeviceInformationMessage(GarminMessage garminMessage, int protocolVersion, int productNumber, String unitNumber, int softwareVersion, int maxPacketSize, String bluetoothFriendlyName, String deviceName, String deviceModel, boolean generateOutgoing) {
        this.garminMessage = garminMessage;
        this.incomingProtocolVersion = protocolVersion;
        this.incomingProductNumber = productNumber;
        this.incomingUnitNumber = unitNumber;
        this.incomingSoftwareVersion = softwareVersion;
        this.incomingMaxPacketSize = maxPacketSize;
        this.bluetoothFriendlyName = bluetoothFriendlyName;
        this.deviceName = deviceName;
        this.deviceModel = deviceModel;
        this.statusMessage = getStatusMessage();
        this.generateOutgoing = generateOutgoing;
    }

    public DeviceInformationMessage(GarminMessage garminMessage, int protocolVersion, int productNumber, String unitNumber, int softwareVersion, int maxPacketSize, String bluetoothFriendlyName, String deviceName, String deviceModel) {
        this(garminMessage, protocolVersion, productNumber, unitNumber, softwareVersion, maxPacketSize, bluetoothFriendlyName, deviceName, deviceModel, false);
    }

    public static DeviceInformationMessage parseIncoming(MessageReader reader, GarminMessage garminMessage) {
        final int protocolVersion = reader.readShort();
        final int productNumber = reader.readShort();
        final String unitNumber = Long.toString(reader.readInt() & 0xFFFFFFFFL);
        final int softwareVersion = reader.readShort();
        final int maxPacketSize = reader.readShort();
        final String bluetoothFriendlyName = reader.readString();
        final String deviceName = reader.readString();
        final String deviceModel = reader.readString();
        String classicAddress = null;
        if (0 < reader.remaining()) {
            final int hasMac = reader.readByte();
            if (hasMac == 1) {
                byte[] ble = reader.readBytes(6);
                byte[] bt = reader.readBytes(6);
                // little endian
                classicAddress = String.format("%02X:%02X:%02X:%02X:%02X:%02X", bt[5], bt[4], bt[3], bt[2], bt[1], bt[0]);
            }
            if (0 < reader.remaining()) {
                final int unk = reader.readByte();
            }
        }

        // send reply so "Connected with X" shows
        final DeviceInformationMessage message = new DeviceInformationMessage(garminMessage, protocolVersion, productNumber, unitNumber, softwareVersion, maxPacketSize, bluetoothFriendlyName, deviceName, deviceModel, true);
        message.classicAddress = classicAddress;
        return message;
    }

    /**
     * @return the Classic Bluetooth address of the device, if it reported one
     */
    public String getDeviceName() {
        return deviceName;
    }

    public String getBluetoothFriendlyName() {
        return bluetoothFriendlyName;
    }

    public String getUnitNumber() {
        return incomingUnitNumber;
    }

    public int getProtocolVersion() {
        return incomingProtocolVersion;
    }

    public String getClassicAddress() {
        return classicAddress;
    }

    @Override
    protected boolean generateOutgoing() {
        final int protocolFlags = this.incomingProtocolVersion / 100 == 1 ? 1 : 0;

        final MessageWriter writer = new MessageWriter(response);
        writer.writeShort(0); // placeholder for packet size
        writer.writeShort(GarminMessage.RESPONSE.getId());
        writer.writeShort(this.garminMessage.getId());
        writer.writeByte(Status.ACK.ordinal());
        writer.writeShort(ourProtocolVersion);
        writer.writeShort(ourProductNumber);
        writer.writeInt(ourUnitNumber);
        writer.writeShort(ourSoftwareVersion);
        writer.writeShort(ourMaxPacketSize);
        // Igor Connect : le nom de l'hôte n'est pas lu d'Android ; ces trois textes sont fixes et neutres
        // (Gadgetbridge envoie le nom Bluetooth du téléphone, son fabricant et son modèle).
        writer.writeString(HOST_NAME);
        writer.writeString(HOST_MANUFACTURER);
        writer.writeString(HOST_DEVICE);
        writer.writeByte(protocolFlags);
        return this.generateOutgoing;
    }

    @Override
    public List<GBDeviceEvent> getGBDeviceEvent() {
        LOG.info(
                "Received device information: protocol {}, product {}, SW {}, max packet {}, device model {}",
                incomingProtocolVersion,
                incomingProductNumber,
                getSoftwareVersionStr(),
                incomingMaxPacketSize,
                deviceModel
        );

        GBDeviceEventVersionInfo versionCmd = new GBDeviceEventVersionInfo();
        versionCmd.fwVersion = getSoftwareVersionStr();
        versionCmd.fwVersion2 = incomingUnitNumber;
        versionCmd.hwVersion = deviceModel;

        final MaxPacketSizeDeviceEvent maxPacketSizeDeviceEvent = new MaxPacketSizeDeviceEvent(incomingMaxPacketSize);

        return Arrays.asList(
                versionCmd,
                maxPacketSizeDeviceEvent
        );
    }

    private String getSoftwareVersionStr() {
        int softwareVersionMajor = incomingSoftwareVersion / 100;
        int softwareVersionMinor = incomingSoftwareVersion % 100;
        return String.format(Locale.ROOT, "%d.%02d", softwareVersionMajor, softwareVersionMinor);
    }
}
