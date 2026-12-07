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
// - seulement la réception des fichiers (l'envoi vers la montre n'est pas repris) ;
// - le fichier reçu est remis à GarminSupport.onFileDownloaded (au lieu d'être écrit sur le stockage) ;
// - pas de synchronisation « V2 » (protobuf) ni de repli RFCOMM ; onDirectoryParsed signale la fin du répertoire ;
// - pas de réglage « fichiers inconnus » (éteint par défaut dans Gadgetbridge) ;
// - les erreurs d'un morceau (décalage, CRC) font échouer ce fichier au lieu de lever une exception.
package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin;

import static nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.FilterMessage.FilterType.ONLY_NEW_3;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.io.File;
import java.util.Date;

import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.deviceevents.FileDownloadedDeviceEvent;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.DownloadRequestMessage;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.FileAvailableMessage;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.FileTransferDataMessage;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.FilterMessage;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.GFDIMessage;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.SynchronizationMessage;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.status.DownloadRequestStatusMessage;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.status.FilterStatusMessage;

public class FileTransferHandler implements MessageHandler {
    private static final Logger LOG = LoggerFactory.getLogger(FileTransferHandler.class);
    private final GarminSupport deviceSupport;
    private final Download download;
    private int maxPacketSize = 375;
    /** Igor Connect : au-delà, le fichier est refusé (une séance de plusieurs heures fait quelques Mo). */
    public static final int MAX_FILE_SIZE = 64 * 1024 * 1024;

    public FileTransferHandler(GarminSupport deviceSupport) {
        this.deviceSupport = deviceSupport;
        this.download = new Download();
    }

    public boolean isDownloading() {
        return download.getCurrentlyDownloading() != null;
    }

    public void setMaxPacketSize(final int maxPacketSize) {
        this.maxPacketSize = maxPacketSize;
    }

    @Override
    public GFDIMessage handle(GFDIMessage message) {
        if (message instanceof DownloadRequestStatusMessage)
            download.processDownloadRequestStatusMessage((DownloadRequestStatusMessage) message);
        else if (message instanceof FileTransferDataMessage)
            download.processDownloadChunkedMessage((FileTransferDataMessage) message);
        else if (message instanceof SynchronizationMessage)
            return processSynchronizationMessage((SynchronizationMessage) message);
        else if (message instanceof FilterStatusMessage)
            return initiateDownload();
        else if (message instanceof FileAvailableMessage available) {
            conditionallyDownload(available.getDirectoryEntry());
            return null;
        }
        return null;
    }

    private FilterMessage processSynchronizationMessage(SynchronizationMessage message) {
        if (!message.shouldProceed())
            return null;
        // Igor Connect n'envoie pas de fichier à la montre : le filtre part tout de suite.
        return new FilterMessage(ONLY_NEW_3);
    }

    public DownloadRequestMessage downloadDirectoryEntry(DirectoryEntry directoryEntry) {
        download.setCurrentlyDownloading(new FileFragment(directoryEntry));
        return new DownloadRequestMessage(directoryEntry.getFileIndex(), 0, DownloadRequestMessage.REQUEST_TYPE.NEW, 0, 0, 0);
    }

    public DownloadRequestMessage initiateDownload() {
        download.setCurrentlyDownloading(new FileFragment(new DirectoryEntry(0, FileType.FILETYPE.DIRECTORY, 0, 0, 0, 0, null)));
        return new DownloadRequestMessage(0, 0, DownloadRequestMessage.REQUEST_TYPE.NEW, 0, 0, 0);
    }

    public DirectoryEntry getDeviceXmlDirectoryEntry() {
        return new DirectoryEntry(0xFFFD, FileType.FILETYPE.DEVICE_XML, 0xFFFD, 0, 0, 0, new Date());
    }

    public class Download {
        private FileFragment currentlyDownloading;

        public FileFragment getCurrentlyDownloading() {
            return currentlyDownloading;
        }

        public void setCurrentlyDownloading(FileFragment currentlyDownloading) {
            this.currentlyDownloading = currentlyDownloading;
        }

        private void processDownloadChunkedMessage(FileTransferDataMessage fileTransferDataMessage) {
            if (!isDownloading()) {
                LOG.warn("Received file transfer of unknown file");
                return;
            }

            try {
                currentlyDownloading.append(fileTransferDataMessage);
            } catch (final IllegalStateException e) {
                // Igor Connect : un morceau faux (décalage, CRC) fait échouer ce fichier, sans lever d'exception.
                LOG.warn("Invalid chunk, aborting download: {}", e.getMessage());
                fileTransferDataMessage.setStatusMessage(new nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.status.FileTransferDataStatusMessage(
                        GFDIMessage.GarminMessage.FILE_TRANSFER_DATA,
                        GFDIMessage.Status.ACK,
                        nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.messages.status.FileTransferDataStatusMessage.TransferStatus.ABORT,
                        fileTransferDataMessage.getDataOffset()
                ));
                final FileDownloadedDeviceEvent failed = new FileDownloadedDeviceEvent();
                failed.directoryEntry = currentlyDownloading.directoryEntry;
                failed.success = false;
                currentlyDownloading = null;
                deviceSupport.evaluateGBDeviceEvent(failed);
                return;
            }
            if (!currentlyDownloading.dataHolder.hasRemaining())
                processCompleteDownload();
            else
                deviceSupport.onFileDownloadProgress(currentlyDownloading.dataHolder.position());
        }

        private void processCompleteDownload() {
            currentlyDownloading.dataHolder.flip();

            if (FileType.FILETYPE.DIRECTORY.equals(currentlyDownloading.directoryEntry.filetype)) { //is a directory
                parseDirectoryEntries();
            } else {
                saveFileToExternalStorage();
            }

            currentlyDownloading = null;
        }

        public void processDownloadRequestStatusMessage(DownloadRequestStatusMessage downloadRequestStatusMessage) {
            if (null == currentlyDownloading) {
                LOG.warn("Received download status of unknown file");
                return;
            }
            if (downloadRequestStatusMessage.canProceed() && downloadRequestStatusMessage.getMaxFileSize() >= 0
                    && downloadRequestStatusMessage.getMaxFileSize() <= MAX_FILE_SIZE)
                currentlyDownloading.setSize(downloadRequestStatusMessage);
            else {
                // Signal to the support class that the download failed so it can also continue to the next one
                FileDownloadedDeviceEvent fileDownloadedDeviceEvent = new FileDownloadedDeviceEvent();
                fileDownloadedDeviceEvent.directoryEntry = currentlyDownloading.directoryEntry;
                fileDownloadedDeviceEvent.success = false;
                deviceSupport.evaluateGBDeviceEvent(fileDownloadedDeviceEvent);
                currentlyDownloading = null;
            }
        }

        private void saveFileToExternalStorage() {
            // Igor Connect : le fichier entier est remis à la Session, qui le range (Rangement) puis l'archive.
            deviceSupport.onFileDownloaded(currentlyDownloading.directoryEntry, currentlyDownloading.dataHolder.array());
        }

        private void parseDirectoryEntries() {
            LOG.debug("Parsing directory entries for {}", currentlyDownloading.directoryEntry);
            if ((currentlyDownloading.getDataSize() % 16) != 0) {
                LOG.warn("Invalid directory data length");
                currentlyDownloading = null;
                deviceSupport.onDirectoryParsed();
                return;
            }
            final GarminByteBufferReader reader = new GarminByteBufferReader(currentlyDownloading.dataHolder.array());
            reader.setByteOrder(ByteOrder.LITTLE_ENDIAN);
            boolean hasFitFiles = false;
            while (reader.remaining() > 0) {
                final int fileIndex = reader.readShort();//2
                final int fileDataType = reader.readByte();//3
                final int fileSubType = reader.readByte();//4
                hasFitFiles |= fileDataType == 128;
                final FileType.FILETYPE filetype = FileType.FILETYPE.fromDataTypeSubType(fileDataType, fileSubType);
                final int fileNumber = reader.readShort();//6
                final int specificFlags = reader.readByte();//7
                final int fileFlags = reader.readByte();//8
                final int fileSize = reader.readInt();//12
                // Wire 0 is the watch's "no date" sentinel; surface
                // it as null so {@link DirectoryEntry#fileDate} stays
                // unambiguous (no real activity recorded at the
                // Garmin epoch).
                final int wireTimestamp = reader.readInt();//16
                final Date fileDate = wireTimestamp == 0 ? null
                        : new Date(GarminTimeUtils.garminTimestampToJavaMillis(wireTimestamp));
                final DirectoryEntry directoryEntry = new DirectoryEntry(fileIndex, filetype, fileNumber, specificFlags, fileFlags, fileSize, fileDate);
                final FileType.FILETYPE fileType = directoryEntry.getFiletype();
                if (filetype == null) {
                    // discard unsupported files
                    LOG.warn("Unsupported directory entry of type {}/{}: {}", fileDataType, fileSubType, directoryEntry);
                    continue;
                }
                conditionallyDownload(directoryEntry);
            }
            currentlyDownloading = null;
            if (!hasFitFiles) {
                LOG.info("Directory lists no FIT files");
            }
            deviceSupport.onDirectoryParsed();
        }
    }

    private void conditionallyDownload(@Nullable final DirectoryEntry entry) {
        if (entry == null){
            LOG.warn("Directory entry is null");
            return;
        }

        if (entry.isAllNull()) {
            LOG.warn("Ignoring directory entry to avoid infinite loop: {}", entry);
            return;
        }

        final FileType.FILETYPE fileType = entry.getFiletype();
        if (fileType == null){
            LOG.warn("Directory entry has unknown file type: {}", entry);
            return;
        }

        final boolean fetchUnknownFiles = false;
        if (fileType != FileType.FILETYPE.DIRECTORY && !fileType.pull && !fetchUnknownFiles) {
            LOG.debug("Skipping directory entry: {}", entry);
            return;
        }

        LOG.debug("Queueing {} for download", entry);
        deviceSupport.addFileToDownloadList(entry);
    }

    public class FileFragment {
        private final DirectoryEntry directoryEntry;
        private int dataSize;
        private ByteBuffer dataHolder;
        private int runningCrc;

        FileFragment(DirectoryEntry directoryEntry) {
            this.directoryEntry = directoryEntry;
            this.setRunningCrc(0);
        }

        private void setSize(DownloadRequestStatusMessage downloadRequestStatusMessage) {
            if (0 != getDataSize())
                throw new IllegalStateException("Data size already set");
            if (downloadRequestStatusMessage.getMaxFileSize() < 0 || downloadRequestStatusMessage.getMaxFileSize() > MAX_FILE_SIZE)
                throw new IllegalStateException("File too large");

            this.setDataSize(downloadRequestStatusMessage.getMaxFileSize());
            this.dataHolder = ByteBuffer.allocate(getDataSize());
        }

        private void append(FileTransferDataMessage fileTransferDataMessage) {
            if (fileTransferDataMessage.getDataOffset() != dataHolder.position())
                throw new IllegalStateException("Received message that was already received");

            final int dataCrc = ChecksumCalculator.computeCrc(getRunningCrc(), fileTransferDataMessage.getMessage(), 0, fileTransferDataMessage.getMessage().length);
            if (fileTransferDataMessage.getCrc() != dataCrc)
                throw new IllegalStateException("Received message with invalid CRC");
            setRunningCrc(dataCrc);

            this.dataHolder.put(fileTransferDataMessage.getMessage());
        }

        private int getDataSize() {
            return dataSize;
        }

        private void setDataSize(int dataSize) {
            this.dataSize = dataSize;
        }

        private int getRunningCrc() {
            return runningCrc;
        }

        private void setRunningCrc(int runningCrc) {
            this.runningCrc = runningCrc;
        }
    }

    public static class DirectoryEntry {
        private final int fileIndex;
        private final FileType.FILETYPE filetype;
        private final int fileNumber;
        private final int specificFlags;
        private final int fileFlags;
        private final int fileSize;
        /** Null for entries whose wire timestamp was the watch's
         *  "no date" sentinel (0). Drives the missing-date fallback
         *  shape in {@link #getOutputPath}. */
        @Nullable
        private final Date fileDate;

        public DirectoryEntry(int fileIndex, FileType.FILETYPE filetype, int fileNumber, int specificFlags, int fileFlags, int fileSize, @Nullable Date fileDate) {
            this.fileIndex = fileIndex;
            this.filetype = filetype;
            this.fileNumber = fileNumber;
            this.specificFlags = specificFlags;
            this.fileFlags = fileFlags;
            this.fileSize = fileSize;
            this.fileDate = fileDate;
        }

        public boolean isAllNull() {
            return fileIndex == 0
                    && (filetype == null || filetype == FileType.FILETYPE.DIRECTORY)
                    && fileNumber == 0
                    && specificFlags == 0
                    && fileFlags == 0
                    && fileSize == 0
                    && fileDate == null;
        }

        public int getFileIndex() {
            return fileIndex;
        }

        public FileType.FILETYPE getFiletype() {
            return filetype;
        }

        @Nullable
        public Date getFileDate() {
            return fileDate;
        }

        public int getFileSize() {
            return fileSize;
        }

        /**
         * Builds the output path.
         * Format: [FILE_TYPE]/[YEAR]/[FILE_TYPE]_[yyyy-MM-dd_HH-mm-ss]_[INDEX].[fit/bin]
         * (or [FILE_TYPE]/[FILE_TYPE]_[INDEX].[fit/bin] when the file has no valid date)
         */
        public String getOutputPath() {
            return GarminUtils.buildExportPath(getFiletype(), fileDate,
                    String.valueOf(getFileIndex()),
                    getFiletype().isFitFile() ? "fit" : "bin");
        }

        /** Just the basename of {@link #getOutputPath()}. */
        public String getFileName() {
            final String path = getOutputPath();
            return path.substring(path.lastIndexOf(File.separator) + 1);
        }

        @NonNull
        @Override
        public String toString() {
            return "DirectoryEntry{" +
                    "fileIndex=" + fileIndex +
                    ", fileType=" + filetype +
                    ", fileNumber=" + fileNumber +
                    ", specificFlags=" + specificFlags +
                    ", fileFlags=" + fileFlags +
                    ", fileSize=" + fileSize +
                    ", fileDate=" + fileDate +
                    '}';
        }
    }
}
