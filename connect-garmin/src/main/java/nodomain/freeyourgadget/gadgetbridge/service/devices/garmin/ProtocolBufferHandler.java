/*  Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect.
    Le fichier d'origine n'a pas d'en-tête ; Gadgetbridge est sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin;

import androidx.annotation.Nullable;

import com.google.protobuf.InvalidProtocolBufferException;

import org.apache.commons.lang3.ArrayUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import nodomain.freeyourgadget.gadgetbridge.deviceevents.GBDeviceEventBatteryInfo;
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCalendar;
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiCore;
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiDeviceStatus;
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiFindMyWatch;
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiHttp;
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiSmartProto.Smart;
import nodomain.freeyourgadget.gadgetbridge.proto.garmin.GdiSmsNotification;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.HttpHandler;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.GFDIMessage;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.ProtobufMessage;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.status.ProtobufStatusMessage;

public class ProtocolBufferHandler implements MessageHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ProtocolBufferHandler.class);
    private final GarminSupport deviceSupport;
    private final Map<Integer, ProtobufFragment> chunkedFragmentsMap;
    private int maxChunkSize = 375; //tested on Vívomove Style
    private int lastProtobufRequestId;
    private final HttpHandler httpHandler;

    private final Map<GdiSmsNotification.CannedListType, String[]> cannedListTypeMap = new HashMap<>();

    public ProtocolBufferHandler(GarminSupport deviceSupport) {
        this.deviceSupport = deviceSupport;
        chunkedFragmentsMap = new HashMap<>();
        httpHandler = new HttpHandler(deviceSupport);
    }

    private int getNextProtobufRequestId() {
        lastProtobufRequestId = (lastProtobufRequestId + 1) % 65536;
        return lastProtobufRequestId;
    }

    @Override
    public ProtobufMessage handle(GFDIMessage protobufMessage) {
        if (protobufMessage instanceof ProtobufMessage) {
            return processIncoming((ProtobufMessage) protobufMessage);
        } else if (protobufMessage instanceof ProtobufStatusMessage) {
            return processIncoming((ProtobufStatusMessage) protobufMessage);
        }
        return null;
    }

    private ProtobufMessage processIncoming(ProtobufMessage message) {
        ProtobufFragment protobufFragment = processChunkedMessage(message);

        if (protobufFragment.isComplete()) { //message is now complete
            LOG.info("Received protobuf message #{}, {}B", message.getRequestId(), protobufFragment.totalLength);
            chunkedFragmentsMap.remove(message.getRequestId());

            final Smart smart;
            try {
                smart = Smart.parseFrom(protobufFragment.fragmentBytes);
            } catch (InvalidProtocolBufferException e) {
                LOG.error("Failed to parse protobuf message ({})", e.getLocalizedMessage());
                return null;
            }
            boolean processed = false;
            if (smart.hasCoreService()) {
                // Gadgetbridge : SyncResponse et ConnectionReadyNotification ne reçoivent pas de réponse.
                // Igor Connect (montre-fin, § 4) : la position demandée par la montre vient de la Session (celle que
                // l'application Igor a donnée, si le réglage le permet) ; le suivi en direct est refusé (NOT_AVAILABLE),
                // comme Gadgetbridge quand « envoyer le GPS à la montre » est éteint.
                final Smart reponse = processProtobufCoreRequest(smart.getCoreService());
                return reponse == null ? null : prepareProtobufResponse(reponse, message.getRequestId());
            }
            if (smart.hasCalendarEventsService()) {
                final GdiCalendar.CalendarService cal = smart.getCalendarEventsService();
                if (cal.hasCalendarEventsRequest()) {
                    final GdiCalendar.CalendarEventsResponse r = deviceSupport.onCalendarEventsRequest(cal.getCalendarEventsRequest());
                    return prepareProtobufResponse(Smart.newBuilder().setCalendarEventsService(
                            GdiCalendar.CalendarService.newBuilder().setCalendarEventsResponse(r)).build(), message.getRequestId());
                }
                return prepareProtobufResponse(Smart.newBuilder().setCalendarEventsService(
                        GdiCalendar.CalendarService.newBuilder().setCalendarEventsResponse(GdiCalendar.CalendarEventsResponse.newBuilder()
                                .setStatus(GdiCalendar.CalendarEventsResponse.ResponseStatus.UNKNOWN_RESPONSE_STATUS))).build(), message.getRequestId());
            }
            if (smart.hasFindMyWatchService()) {
                final GdiFindMyWatch.FindMyWatchService f = smart.getFindMyWatchService();
                if (f.hasFindResponse()) deviceSupport.onFindMyWatchResponse(f.getFindResponse().getStatus() == GdiFindMyWatch.ResponseStatus.OK);
                if (f.hasCancelResponse()) deviceSupport.onFindMyWatchResponse(f.getCancelResponse().getStatus() == GdiFindMyWatch.ResponseStatus.OK);
                processed = true;
            }
            if (smart.hasSmsNotificationService()) {
                return prepareProtobufResponse(processProtobufSmsNotificationMessage(smart.getSmsNotificationService()), message.getRequestId());
            }
            if (smart.hasConnectIqHttpService()) {
                final GdiHttp.ConnectIQHTTPService response = httpHandler.handle(smart.getConnectIqHttpService(), message.getRequestId());
                if (response != null) {
                    return prepareProtobufResponse(Smart.newBuilder().setConnectIqHttpService(response).build(), message.getRequestId());
                }
                processed = true;
            }
            if (smart.hasDeviceStatusService()) {
                processed = true;
                processProtobufDeviceStatusResponse(smart.getDeviceStatusService());
            }
            if (processed) {
                message.setStatusMessage(new ProtobufStatusMessage(
                        message.getMessageType(),
                        GFDIMessage.Status.ACK,
                        message.getRequestId(),
                        message.getDataOffset(),
                        ProtobufStatusMessage.ProtobufChunkStatus.KEPT,
                        ProtobufStatusMessage.ProtobufStatusCode.NO_ERROR
                ));
            } else {
                LOG.warn("Unknown protobuf request");
                message.setStatusMessage(new ProtobufStatusMessage(
                        message.getMessageType(),
                        GFDIMessage.Status.ACK,
                        message.getRequestId(),
                        message.getDataOffset(),
                        ProtobufStatusMessage.ProtobufChunkStatus.DISCARDED,
                        ProtobufStatusMessage.ProtobufStatusCode.UNKNOWN_REQUEST_ID
                ));
            }
        }
        return null;
    }

    private ProtobufMessage processIncoming(ProtobufStatusMessage statusMessage) {
        //TODO: check status and react accordingly, right now we blindly proceed to next chunk
        if (statusMessage.isOK()) {
            if (chunkedFragmentsMap.containsKey(statusMessage.getRequestId())) {
                final ProtobufFragment protobufFragment = chunkedFragmentsMap.get(statusMessage.getRequestId());
                LOG.debug("Protobuf message #{} found in queue", statusMessage.getRequestId());

                if (protobufFragment.totalLength <= (statusMessage.getDataOffset() + maxChunkSize)) {
                    chunkedFragmentsMap.remove(statusMessage.getRequestId());
                    return null;
                }
                return protobufFragment.getNextChunk(statusMessage);
            }
        }
        return null;
    }

    private ProtobufFragment processChunkedMessage(ProtobufMessage message) {
        if (message.isComplete()) //comment this out if for any reason also smaller messages should end up in the map
            return new ProtobufFragment(message.getMessageBytes());

        if (message.getDataOffset() == 0) { //store new messages beginning at 0, overwrite old messages
            chunkedFragmentsMap.put(message.getRequestId(), new ProtobufFragment(message));
            LOG.info("Protobuf request put in queue: #{}", message.getRequestId());
        } else {
            if (chunkedFragmentsMap.containsKey(message.getRequestId())) {
                ProtobufFragment oldFragment = chunkedFragmentsMap.get(message.getRequestId());
                chunkedFragmentsMap.put(message.getRequestId(),
                        new ProtobufFragment(oldFragment, message));
            }
        }
        return chunkedFragmentsMap.get(message.getRequestId());
    }

    /**
     * Igor Connect (montre-fin, § 4), d'après les faits de Gadgetbridge (processProtobufCoreRequest) : GetLocationRequest
     * reçoit la position que la Session donne ; LocationUpdatedSetEnabledRequest reçoit OK avec chaque demande
     * NOT_AVAILABLE (pas de suivi en direct) ; le reste ne reçoit rien.
     */
    @Nullable
    private Smart processProtobufCoreRequest(final GdiCore.CoreService core) {
        if (core.hasGetLocationRequest()) {
            return Smart.newBuilder().setCoreService(GdiCore.CoreService.newBuilder()
                    .setGetLocationResponse(deviceSupport.onLocationRequest())).build();
        }
        if (core.hasLocationUpdatedSetEnabledRequest()) {
            final GdiCore.LocationUpdatedSetEnabledRequest demande = core.getLocationUpdatedSetEnabledRequest();
            final GdiCore.LocationUpdatedSetEnabledResponse.Builder r = GdiCore.LocationUpdatedSetEnabledResponse.newBuilder()
                    .setStatus(GdiCore.LocationUpdatedSetEnabledResponse.Status.OK);
            if (demande.getEnabled()) {
                for (final GdiCore.LocationUpdatedSetEnabledRequest.Request q : demande.getRequestsList()) {
                    r.addRequests(GdiCore.LocationUpdatedSetEnabledResponse.RequestStatus.newBuilder()
                            .setRequested(q.getRequested())
                            .setStatus(GdiCore.LocationUpdatedSetEnabledResponse.RequestStatus.Status.NOT_AVAILABLE));
                }
            }
            return Smart.newBuilder().setCoreService(GdiCore.CoreService.newBuilder().setLocationUpdatedSetEnabledResponse(r)).build();
        }
        return null;
    }

    /** Igor Connect (montre-fin, § 4) : « trouver la montre » (start) ou son arrêt, comme onFindDevice de Gadgetbridge (60 s). */
    public ProtobufMessage prepareFindMyWatch(final boolean start) {
        final GdiFindMyWatch.FindMyWatchService.Builder f = GdiFindMyWatch.FindMyWatchService.newBuilder();
        if (start) f.setFindRequest(GdiFindMyWatch.FindMyWatchRequest.newBuilder().setTimeout(60));
        else f.setCancelRequest(GdiFindMyWatch.FindMyWatchCancelRequest.newBuilder());
        return prepareProtobufRequest(Smart.newBuilder().setFindMyWatchService(f).build());
    }

    /** Igor Connect : sur le chargeur (CHARGING, FULLY_CHARGED), non (NORMAL, LOW, CRITICAL), ou inconnu (null). */
    static Boolean enCharge(final GdiDeviceStatus.RemoteDeviceBatteryStatusBatteryStatus status) {
        switch (status) {
            case CHARGING:
            case FULLY_CHARGED:
                return Boolean.TRUE;
            case NORMAL:
            case LOW:
            case CRITICAL:
                return Boolean.FALSE;
            default:
                return null;
        }
    }

    private void processProtobufDeviceStatusResponse(GdiDeviceStatus.DeviceStatusService deviceStatusService) {
        if (deviceStatusService.hasRemoteDeviceBatteryStatusResponse()) {
            final GdiDeviceStatus.RemoteDeviceBatteryStatusResponse batteryStatusResponse = deviceStatusService.getRemoteDeviceBatteryStatusResponse();
            final int batteryLevel = batteryStatusResponse.getCurrentBatteryLevel();
            LOG.info("Received remote battery status {}: level={}", batteryStatusResponse.getStatus(), batteryLevel);
            final GBDeviceEventBatteryInfo batteryEvent = new GBDeviceEventBatteryInfo();
            batteryEvent.level = (short) batteryLevel;
            if (batteryStatusResponse.hasBatteryStatus()) {
                batteryEvent.charging = enCharge(batteryStatusResponse.getBatteryStatus());
            }
            deviceSupport.evaluateGBDeviceEvent(batteryEvent);
            return;
        }
        // Igor Connect : la montre annonce d'elle-même un changement (posée sur le chargeur, retirée) : seulement l'état.
        if (deviceStatusService.hasRemoteDeviceBatteryStatusChangedNotification()) {
            final GdiDeviceStatus.RemoteDeviceBatteryStatusChangedNotification n = deviceStatusService.getRemoteDeviceBatteryStatusChangedNotification();
            if (n.hasStatus()) {
                final GBDeviceEventBatteryInfo batteryEvent = new GBDeviceEventBatteryInfo();
                batteryEvent.charging = enCharge(n.getStatus());
                deviceSupport.evaluateGBDeviceEvent(batteryEvent);
            }
            return;
        }
        if (deviceStatusService.hasActivityStatusResponse()) {
            final GdiDeviceStatus.GetCurrentActivityStatusResponse activityStatusResponse = deviceStatusService.getActivityStatusResponse();
            LOG.info("Received activity status: {}", activityStatusResponse.getActivityStatus());
            return;
        }
        LOG.warn("Unknown DeviceStatusService response: {}", deviceStatusService);
    }

    private Smart processProtobufSmsNotificationMessage(GdiSmsNotification.SmsNotificationService smsNotificationService) {
        if (smsNotificationService.hasSmsCannedListRequest()) {
            LOG.debug("Got request for sms canned list");

            List<GdiSmsNotification.CannedListType> requestedTypes = smsNotificationService.getSmsCannedListRequest().getRequestedTypesList();

            // Igor Connect : pas de liste de réponses préenregistrées (les réponses viennent avec chaque notification).

            GdiSmsNotification.SmsCannedListResponse.Builder builder = GdiSmsNotification.SmsCannedListResponse.newBuilder()
                    .setStatus(GdiSmsNotification.SmsCannedListResponse.ResponseStatus.SUCCESS);
            boolean found = false;
            for (GdiSmsNotification.CannedListType requestedType : requestedTypes) {
                if (this.cannedListTypeMap.containsKey(requestedType)) {
                    found = true;
                    builder.addLists(GdiSmsNotification.SmsCannedList.newBuilder()
                            .addAllResponses(Arrays.asList(Objects.requireNonNull(this.cannedListTypeMap.get(requestedType))))
                            .setType(requestedType)
                    );
                } else {
                    LOG.warn("Missing canned messages data for type {}", requestedType);
                }
            }
            if (!found)
                builder.setStatus(GdiSmsNotification.SmsCannedListResponse.ResponseStatus.GENERIC_ERROR);

            return Smart.newBuilder().setSmsNotificationService(GdiSmsNotification.SmsNotificationService.newBuilder().setSmsCannedListResponse(builder)).build();
        } else {
            LOG.warn("Protobuf smsNotificationService request not implemented");
            return null;
        }
    }

    public ProtobufMessage prepareProtobufRequest(Smart protobufPayload) {
        if (null == protobufPayload)
            return null;
        final int requestId = getNextProtobufRequestId();
        return prepareProtobufMessage(protobufPayload.toByteArray(), GFDIMessage.GarminMessage.PROTOBUF_REQUEST, requestId);
    }

    public void setMaxPacketSize(final int maxPacketSize) {
        // 20 = 18 bytes for ProtobufMessage header + 2 bytes for CRC
        maxChunkSize = maxPacketSize - 20;
        LOG.debug("Protobuf max chunk size: {}", maxChunkSize);
    }

    public ProtobufMessage prepareProtobufResponse(Smart protobufPayload, int requestId) {
        if (null == protobufPayload)
            return null;
        return prepareProtobufMessage(protobufPayload.toByteArray(), GFDIMessage.GarminMessage.PROTOBUF_RESPONSE, requestId);
    }

    private ProtobufMessage prepareProtobufMessage(byte[] bytes, GFDIMessage.GarminMessage garminMessage, int requestId) {
        if (bytes == null || bytes.length == 0)
            return null;
        LOG.info("Preparing protobuf message. Type {}, #{}, {}B", garminMessage, requestId, bytes.length);

        if (bytes.length > maxChunkSize) {
            chunkedFragmentsMap.put(requestId, new ProtobufFragment(bytes));
            return new ProtobufMessage(garminMessage,
                    requestId,
                    0,
                    bytes.length,
                    maxChunkSize,
                    ArrayUtils.subarray(bytes, 0, maxChunkSize));
        }
        return new ProtobufMessage(garminMessage, requestId, 0, bytes.length, bytes.length, bytes);
    }

    private class ProtobufFragment {
        private final byte[] fragmentBytes;
        private final int totalLength;

        public ProtobufFragment(byte[] fragmentBytes) {
            this.fragmentBytes = fragmentBytes;
            this.totalLength = fragmentBytes.length;
        }

        public ProtobufFragment(ProtobufMessage message) {
            if (message.getDataOffset() != 0)
                throw new IllegalArgumentException("Cannot create fragment if message is not the first of the sequence");
            this.fragmentBytes = message.getMessageBytes();
            this.totalLength = message.getTotalProtobufLength();
        }

        public ProtobufFragment(ProtobufFragment existing, ProtobufMessage toMerge) {
            if (toMerge.getDataOffset() != existing.fragmentBytes.length)
                throw new IllegalArgumentException("Cannot merge fragment: incoming message has different offset than needed");
            this.fragmentBytes = ArrayUtils.addAll(existing.fragmentBytes, toMerge.getMessageBytes());
            this.totalLength = existing.totalLength;
        }

        public ProtobufMessage getNextChunk(ProtobufStatusMessage protobufStatusMessage) {
            int start = protobufStatusMessage.getDataOffset() + maxChunkSize;
            int length = Math.min(maxChunkSize, this.fragmentBytes.length - start);

            return new ProtobufMessage(protobufStatusMessage.getMessageType(),
                    protobufStatusMessage.getRequestId(),
                    start,
                    this.totalLength,
                    length,
                    ArrayUtils.subarray(this.fragmentBytes, start, start + length));
        }

        public boolean isComplete() {
            return totalLength == fragmentBytes.length;
        }
    }


}
