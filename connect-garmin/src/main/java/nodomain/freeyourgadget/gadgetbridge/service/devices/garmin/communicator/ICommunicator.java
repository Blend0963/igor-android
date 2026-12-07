/*  Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect : sans les types Android (BluetoothGatt,
    TransactionBuilder) ; la montre se décrit par la liste de ses caractéristiques, les écritures passent par
    GarminSupport.write.
    Le fichier d'origine n'a pas d'en-tête ; Gadgetbridge est sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator;

import java.util.Set;
import java.util.UUID;

public interface ICommunicator {
    void sendMessage(String taskName, byte[] message);

    void onMtuChanged(int mtu);

    /** @param characteristics les caractéristiques trouvées sur la montre ; false si ce protocole n'y est pas. */
    boolean initializeDevice(Set<UUID> characteristics);

    void dispose();

    boolean onCharacteristicChanged(UUID characteristic, byte[] value);

    void onEnableRealtimeHeartRateMeasurement(final boolean enable);

    /** La plus grande écriture possible pour un MTU (AbstractBTLEDeviceSupport.calcMaxWriteChunk). */
    static int calcMaxWriteChunk(int mtu) {
        // the minimum MTU is 23 (Bluetooth spec)
        int safeMtu = Math.max(23, mtu);

        // GATT_MAX_ATTR_LEN: no larger than 512 (Bluetooth spec)
        // MTU: overhead of simple write must be supported. Some other operations like
        //      ATT_PREPARE_WRITE_REQ have even larger overhead so the max BLE MTU is larger than 512+3
        return Math.min(512, safeMtu - 3);
    }

    interface Callback {
        void onMessage(byte[] message);
    }
}
