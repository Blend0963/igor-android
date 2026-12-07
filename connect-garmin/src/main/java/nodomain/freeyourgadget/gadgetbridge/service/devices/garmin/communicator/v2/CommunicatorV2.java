/*  Copyright (C) 2024-2026 Daniele Gobbetti, José Rebelo, Thomas Kuehne

    This file is part of Gadgetbridge.

    Gadgetbridge is free software: you can redistribute it and/or modify
    it under the terms of the GNU Affero General Public License as published
    by the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    Gadgetbridge is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Affero General Public License for more details.

    You should have received a copy of the GNU Affero General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>. */
// Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect :
// - sans les types Android ni la base : la montre se décrit par ses caractéristiques, les écritures passent par
//   GarminSupport.write, le pouls en direct va à GarminSupport.onRealtimeHeartRate ;
// - multilink simple (ML) seulement : les canaux sont demandés sans le mode fiable (MLR), comme dans Gadgetbridge
//   quand le réglage « MLR » est éteint ; le seul canal temps réel gardé est REALTIME_HR ; pas de transfert de
//   fichiers par canal ML (synchronisation « V2 » protobuf, éteinte par défaut dans Gadgetbridge) ;
// - la caractéristique unique à double sens (Forerunner 235) n'est pas reprise (ses propriétés ne sont pas connues
//   ici, et l'Instinct 2 a la paire 2810/2820).
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.v2;

import androidx.annotation.Nullable;

import org.apache.commons.lang3.ArrayUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.GarminSupport;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.CobsCoDec;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.communicator.ICommunicator;
import nodomain.freeyourgadget.gadgetbridge.util.GB;

public class CommunicatorV2 implements ICommunicator {
    private static final Logger LOG = LoggerFactory.getLogger(CommunicatorV2.class);

    public static final UUID UUID_SERVICE_GARMIN_ML_GFDI = UUID.fromString("6a4e2800-667b-11e3-949a-0800200c9a66");

    public static final UUID[] UUID_CHARACTERISITC_GARMIN_ML_RX = {
        UUID.fromString("6a4e2810-667b-11e3-949a-0800200c9a66"),
        UUID.fromString("6a4e2811-667b-11e3-949a-0800200c9a66"),
        UUID.fromString("6a4e2812-667b-11e3-949a-0800200c9a66"),
        UUID.fromString("6a4e2813-667b-11e3-949a-0800200c9a66"),
        UUID.fromString("6a4e2814-667b-11e3-949a-0800200c9a66")
    };

    public static final UUID[] UUID_CHARACTERISITC_GARMIN_ML_TX = {
        UUID.fromString("6a4e2820-667b-11e3-949a-0800200c9a66"),
        UUID.fromString("6a4e2821-667b-11e3-949a-0800200c9a66"),
        UUID.fromString("6a4e2822-667b-11e3-949a-0800200c9a66"),
        UUID.fromString("6a4e2823-667b-11e3-949a-0800200c9a66"),
        UUID.fromString("6a4e2824-667b-11e3-949a-0800200c9a66")
    };

    public static final long GADGETBRIDGE_CLIENT_ID = 2L;

    private UUID characteristicSend;
    private UUID characteristicReceive;

    private final GarminSupport mSupport;

    private final Map<Integer, Service> serviceByHandle = new HashMap<>();
    private final Map<Service, Integer> handleByService = new HashMap<>();
    private final Map<Service, ServiceCallback> serviceCallbacks = new HashMap<>();

    public int maxWriteSize = 20;

    // Set while a CLOSE_ALL_REQ is outstanding, so individual CLOSE_HANDLE_RESP messages that
    // arrive as part of that close-all do not also trigger their own service re-registration -
    // CLOSE_ALL_RESP already re-registers GFDI unconditionally.
    private boolean closingAll = false;

    public CommunicatorV2(final GarminSupport garminSupport) {
        this.mSupport = garminSupport;
    }

    @Override
    public void onMtuChanged(final int mtu) {
        maxWriteSize = ICommunicator.calcMaxWriteChunk(mtu);
    }

    @Override
    public boolean initializeDevice(final Set<UUID> characteristics) {
        // Iterate through the known ML characteristics until we find a known pair
        // send characteristic = read characteristic + 0x10 (eg. 2810 / 2820)
        for (int i = 0; i < UUID_CHARACTERISITC_GARMIN_ML_RX.length; i++) {
            if (characteristics.contains(UUID_CHARACTERISITC_GARMIN_ML_RX[i]) && characteristics.contains(UUID_CHARACTERISITC_GARMIN_ML_TX[i])) {
                characteristicReceive = UUID_CHARACTERISITC_GARMIN_ML_RX[i];
                characteristicSend = UUID_CHARACTERISITC_GARMIN_ML_TX[i];
                LOG.debug("Using characteristics receive/send = {}/{}", characteristicReceive, characteristicSend);

                // Gadgetbridge : builder.notify(characteristicReceive, true) ; ici, l'application s'abonne avant.
                mSupport.write(characteristicSend, closeAllServices());
                closingAll = true;

                return true;
            }
        }

        LOG.warn("Failed to find any known ML characteristics");

        return false;
    }

    public UUID getCharacteristicReceive() {
        return characteristicReceive;
    }

    @Override
    public void dispose() {
    }

    @Override
    public void sendMessage(final String taskName, final byte[] message) {
        if (null == message)
            return;
        final Integer gfdiHandle = handleByService.get(Service.GFDI);
        if (gfdiHandle == null) {
            // Igor Connect : la taille seulement (un message peut porter le texte d'une notification).
            LOG.error("CANNOT SEND GFDI MESSAGE, HANDLE NOT YET SET. {} bytes", message.length);
            return;
        }
        final byte[] payload = CobsCoDec.encode(message);
        int remainingBytes = payload.length;
        if (remainingBytes > maxWriteSize - 1) {
            int position = 0;
            while (remainingBytes > 0) {
                final byte[] fragment = Arrays.copyOfRange(payload, position, position + Math.min(remainingBytes, maxWriteSize - 1));
                mSupport.write(characteristicSend, ArrayUtils.addAll(new byte[]{gfdiHandle.byteValue()}, fragment));
                position += fragment.length;
                remainingBytes -= fragment.length;
            }
        } else {
            mSupport.write(characteristicSend, ArrayUtils.addAll(new byte[]{gfdiHandle.byteValue()}, payload));
        }
    }

    @Override
    public boolean onCharacteristicChanged(final UUID characteristic, final byte[] value) {
        if (!characteristic.equals(characteristicReceive)) {
            // Not ML
            return false;
        }
        if (value == null || value.length == 0) {
            return true;
        }

        final ByteBuffer message = ByteBuffer.wrap(value).order(ByteOrder.LITTLE_ENDIAN);
        final byte handle = message.get();

        if (0x00 == handle) {
            processHandleManagement(message);
            return true;
        }

        final Service service = serviceByHandle.get(handle & 0xff);
        if (service != null) {
            final ServiceCallback serviceCallback = serviceCallbacks.get(service);
            if (serviceCallback != null) {
                serviceCallback.onMessage(Arrays.copyOfRange(value, 1, value.length));
            } else {
                LOG.warn("Got message for {}, but no callback found", service);
            }
        } else {
            LOG.warn("Got message for unknown service on handle {}: {} bytes", handle, value.length); // Igor Connect : sans le contenu
        }

        return true;
    }

    /** Le canal REALTIME_HR est-il ouvert ? */
    public boolean isRealtimeHeartRateEnabled() {
        return handleByService.containsKey(Service.REALTIME_HR);
    }

    public boolean isGfdiRegistered() {
        return handleByService.containsKey(Service.GFDI);
    }

    @Override
    public void onEnableRealtimeHeartRateMeasurement(final boolean enable) {
        toggleService(Service.REALTIME_HR, enable);
    }

    private boolean toggleService(final Service service, final boolean enable) {
        final int currentHandle = Objects.requireNonNull(handleByService.getOrDefault(service, 0));
        if (enable && currentHandle == 0) {
            mSupport.write(characteristicSend, registerService(service, false));
            return true;
        } else if (!enable && currentHandle != 0) {
            mSupport.write(characteristicSend, closeService(service, currentHandle));
            return true;
        } else {
            LOG.debug("Not toggling {}, it is already {}", service, enable ? "enabled" : "disabled");
        }

        return false;
    }

    private void processHandleManagement(final ByteBuffer message) {
        if (message.remaining() < 9) {
            LOG.warn("Handle management message too short");
            return;
        }
        final byte type = message.get();
        final long incomingClientID = message.getLong();

        if (incomingClientID != GADGETBRIDGE_CLIENT_ID) {
            LOG.warn("Ignoring incoming message, client ID {} is not ours. Message: {}", incomingClientID, GB.lazyHexdump(message.array()));
            return;
        }

        final RequestType requestType = RequestType.fromCode(type);
        if (null == requestType) {
            LOG.error("Unknown request type {}. Message: {}", type, GB.lazyHexdump(message.array()));
            return;
        }

        switch (requestType) {
            case REGISTER_ML_REQ:
            case CLOSE_HANDLE_REQ:
            case CLOSE_ALL_REQ:
            case UNK_REQ:
                LOG.warn("Received handle request, expecting responses. Message: {}", GB.lazyHexdump(message.array()));
                return;
            case REGISTER_ML_RESP: {
                final short registeredServiceCode = message.getShort();
                final Service registeredService = Service.fromCode(registeredServiceCode);
                final byte status = message.get();
                if (registeredService == null) {
                    LOG.error("Got register response status={} for unknown service {}", status, registeredServiceCode);
                    return;
                }
                if (status != 0) {
                    LOG.warn("Failed to register {}, status={}", registeredService, status);
                    return;
                }
                final int handle = message.get() & 0xff;
                // Older devices (eg. Forerunner 235) omit the reliable byte - treat as plain ML
                final int reliable = message.hasRemaining() ? message.get() : 0;
                LOG.debug("Got register response for {}, handle={}, reliable={}", registeredService, handle, reliable);

                serviceByHandle.put(handle, registeredService);
                handleByService.put(registeredService, handle);

                final ServiceCallback serviceCallback = switch (registeredService) {
                    case GFDI:
                        yield new GfdiCallback(mSupport);
                    case REALTIME_HR:
                        yield new RealtimeHeartRateCallback();
                    default:
                        LOG.error("Got register response for unknown service {}", registeredService);
                        yield null;
                };

                if (serviceCallback == null) {
                    LOG.error("Got service registration, but got no callback");
                    mSupport.write(characteristicSend, closeService(registeredService, handle));
                    return;
                }

                serviceCallbacks.put(registeredService, serviceCallback);

                if (reliable != 0) {
                    // Igor Connect ne demande jamais le mode fiable : une montre qui l'impose n'est pas gérée.
                    LOG.warn("Watch answered with reliable (MLR) mode for {}, which is not supported", registeredService);
                }
                serviceCallback.onConnect(new MlServiceWriter(handle));
                break;
            }
            case CLOSE_HANDLE_RESP: {
                final short serviceCode = message.getShort();
                final Service service = Service.fromCode(serviceCode);
                final int handle = message.get() & 0xff;
                final byte status = message.get();
                LOG.debug("Received close handle response: service={}, handle={}, status={}", service, handle, status);
                if (service != null) {
                    final ServiceCallback serviceCallback = serviceCallbacks.get(service);
                    if (serviceCallback == null) {
                        LOG.error("Got service registration close, but got no callback");
                    } else {
                        serviceCallback.onClose();
                    }

                    handleByService.remove(service);
                    serviceCallbacks.remove(service);

                    if (service == Service.GFDI && !closingAll) {
                        // The watch closed the main GFDI channel, re-register it, unless we're
                        // waiting for a CLOSE_ALL_RESP, in which case we will re-register it once
                        // we get it.
                        LOG.warn("GFDI handle was closed unexpectedly");
                        mSupport.write(characteristicSend, registerService(Service.GFDI, false));
                    }
                }

                serviceByHandle.remove(handle);

                break;
            }
            case CLOSE_ALL_RESP:
                LOG.debug("Received close all handles response. Message: {}", GB.lazyHexdump(message.array()));
                closingAll = false;
                serviceByHandle.clear();
                handleByService.clear();
                for (ServiceCallback callback : serviceCallbacks.values()) {
                    callback.onClose();
                }
                serviceCallbacks.clear();
                mSupport.write(characteristicSend, registerService(Service.GFDI, false));
                break;
            case UNK_RESP:
                LOG.debug("Received unknown. Message: {}", GB.lazyHexdump(message.array()));
                break;
        }
    }

    private static class GfdiCallback implements ServiceCallback {
        private final CobsCoDec cobsCoDec = new CobsCoDec();
        private final GarminSupport mSupport;

        private GfdiCallback(final GarminSupport support) {
            this.mSupport = support;
        }

        @Override
        public void onMessage(final byte[] value) {
            this.cobsCoDec.receivedBytes(value);
            this.mSupport.onMessage(this.cobsCoDec.retrieveMessage());
        }
    }

    private class RealtimeHeartRateCallback implements ServiceCallback {
        @Override
        public void onMessage(final byte[] value) {
            if (value.length < 3) {
                LOG.warn("Realtime HR message too short");
                return;
            }
            final byte type = value[0]; // 0/2/3? 3 == realtime?
            final int hr = value[1] & 0xff;
            final int resting = value[2] & 0xff;
            // ff ff after
            // Igor Connect : jamais de valeur de santé dans le journal.

            if (hr > 0) {
                mSupport.onRealtimeHeartRate(type, hr, resting);
            }
        }
    }

    public static byte[] closeAllServices() {
        final ByteBuffer toSend = ByteBuffer.allocate(13).order(ByteOrder.LITTLE_ENDIAN);
        toSend.put((byte) 0); // handle
        toSend.put((byte) RequestType.CLOSE_ALL_REQ.ordinal());
        toSend.putLong(GADGETBRIDGE_CLIENT_ID);
        toSend.putShort((short) 0);
        return toSend.array();
    }

    public static byte[] registerService(final Service service, final boolean reliable) {
        final ByteBuffer toSend = ByteBuffer.allocate(13).order(ByteOrder.LITTLE_ENDIAN);
        toSend.put((byte) 0);
        toSend.put((byte) RequestType.REGISTER_ML_REQ.ordinal());
        toSend.putLong(GADGETBRIDGE_CLIENT_ID);
        toSend.putShort(service.getCode());
        toSend.put((byte) (reliable ? 2 : 0));
        return toSend.array();
    }

    public static byte[] closeService(final Service service, final int handle) {
        final ByteBuffer toSend = ByteBuffer.allocate(13).order(ByteOrder.LITTLE_ENDIAN);
        toSend.put((byte) 0);
        toSend.put((byte) RequestType.CLOSE_HANDLE_REQ.ordinal());
        toSend.putLong(GADGETBRIDGE_CLIENT_ID);
        toSend.putShort(service.getCode());
        toSend.put((byte) handle);
        return toSend.array();
    }

    public enum RequestType {
        REGISTER_ML_REQ,
        REGISTER_ML_RESP,
        CLOSE_HANDLE_REQ,
        CLOSE_HANDLE_RESP,
        UNK_HANDLE,
        CLOSE_ALL_REQ,
        CLOSE_ALL_RESP,
        UNK_REQ,
        UNK_RESP;

        @Nullable
        public static RequestType fromCode(final int code) {
            for (final RequestType requestType : RequestType.values()) {
                if (requestType.ordinal() == code) {
                    return requestType;
                }
            }

            return null;
        }
    }

    public enum Service {
        GFDI(1),
        NFC(2),
        HEALTH_SDK(3),
        REGISTRATION(4),
        CONNEXT(5),
        REALTIME_HR(6),
        REALTIME_STEPS(7),
        REALTIME_CALORIES(8),
        REALTIME_FLOORS(9),
        REALTIME_INTENSITY(10),
        REALTIME_HRV(12),
        REALTIME_STRESS(13),
        ECHO(15),
        REALTIME_ACCELEROMETER(16),
        REALTIME_SPO2(19),
        REALTIME_BODY_BATTERY(20),
        REALTIME_RESPIRATION(21),
        KEEP_ALIVE(22),
        REALTIME_ACTIVE_TIME(26),
        FILE_TRANSFER_2(0x2018),
        FILE_TRANSFER_4(0x4018),
        FILE_TRANSFER_6(0x6018),
        FILE_TRANSFER_A(0xa018),
        FILE_TRANSFER_C(0xc018),
        FILE_TRANSFER_E(0xe018),
        ;

        private final short code;

        Service(final int code) {
            this.code = (short) code;
        }

        public short getCode() {
            return code;
        }

        @Nullable
        public static Service fromCode(final int code) {
            for (final Service service : Service.values()) {
                if (service.code == code) {
                    return service;
                }
            }

            return null;
        }
    }

    public interface ServiceCallback {
        default void onConnect(ServiceWriter writer) {

        }

        default void onClose() {

        }

        void onMessage(byte[] value);
    }

    public interface ServiceWriter {
        void write(String taskName, byte[] value);

        /**
         * Close this service's handle. Wait until all data is acknowledged first, else the transfer is truncated.
         */
        default void close() {
        }
    }

    public class MlServiceWriter implements ServiceWriter {
        private final int handle;

        private MlServiceWriter(final int handle) {
            this.handle = handle;
        }

        @Override
        public void write(final String taskName, final byte[] value) {
            final ByteBuffer buf = ByteBuffer.allocate(value.length + 1);
            buf.put((byte) handle);
            buf.put(value);
            mSupport.write(characteristicSend, buf.array());
        }
    }
}
