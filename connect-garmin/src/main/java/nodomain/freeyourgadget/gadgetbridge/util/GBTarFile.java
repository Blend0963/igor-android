/*  Repris de Gadgetbridge (commit 00d8747), modifié pour Igor Connect :
    - java.util.Arrays au lieu d'org.bouncycastle.shaded.util.Arrays ;
    - la lecture des en-têtes s'arrête sur une taille illisible, négative ou qui sort du fichier (un fichier fabriqué ne
      peut ni lever d'exception ni faire tourner la boucle sans fin) ;
    - sans journal.
    Le fichier d'origine n'a pas d'en-tête ; Gadgetbridge est sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.util;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;


public class GBTarFile {
    private final byte[] tarBytes;
    public static final int TAR_MAGIC_BYTES_OFFSET = 257;
    public static final byte[] TAR_MAGIC_BYTES = new byte[]{
            'u', 's', 't', 'a', 'r', '\0'
    };
    public static final int TAR_BLOCK_SIZE = 512;
    public static final int TAR_HEADER_FILE_NAME_OFFSET = 0;
    public static final int TAR_HEADER_FILE_NAME_LENGTH = 100;
    public static final int TAR_HEADER_FILE_SIZE_OFFSET = 124;
    public static final int TAR_HEADER_FILE_SIZE_LENGTH = 12;


    public GBTarFile(byte[] tarBytes) {
        this.tarBytes = tarBytes;
    }

    public static boolean isTarFile(byte[] data) {
        return ArrayUtils.equals(data, TAR_MAGIC_BYTES, TAR_MAGIC_BYTES_OFFSET);
    }

    public List<String> listFileNames() {
        final List<String> fileNames = new ArrayList<>();
        for (TarHeader header: listHeaders()) {
            fileNames.add(header.fileName);
        }
        return fileNames;
    }

    public boolean containsFile(String fileName) {
        for (TarHeader header: listHeaders()) {
            if (fileName.equals(header.fileName)) {
                return true;
            }
        }
        return false;
    }

    private List<TarHeader> listHeaders() {
        final List<TarHeader> headers = new ArrayList<>();
        long offset = 0;
        while (offset + TAR_BLOCK_SIZE <= tarBytes.length
                && ArrayUtils.equals(tarBytes, TAR_MAGIC_BYTES, (int) offset + TAR_MAGIC_BYTES_OFFSET)) {
            final TarHeader tarHeader;
            try {
                tarHeader = new TarHeader(Arrays.copyOfRange(tarBytes, (int) offset, (int) offset + TAR_BLOCK_SIZE));
            } catch (final NumberFormatException e) {
                break; // Igor Connect : une taille illisible arrête la lecture
            }
            if (tarHeader.fileSize < 0) {
                break; // Igor Connect : une taille négative ferait reculer la lecture
            }
            headers.add(tarHeader);
            offset += (((tarHeader.fileSize + TAR_BLOCK_SIZE - 1) / TAR_BLOCK_SIZE) + 1) * TAR_BLOCK_SIZE;
        }
        return headers;
    }

    private static class TarHeader {
        final String fileName;
        final long fileSize;

        public TarHeader(byte[] header) {
            fileName = parseString(header, TAR_HEADER_FILE_NAME_OFFSET, TAR_HEADER_FILE_NAME_LENGTH);
            fileSize = Long.parseLong(parseString(header, TAR_HEADER_FILE_SIZE_OFFSET, TAR_HEADER_FILE_SIZE_LENGTH).trim(), 8);
        }

        private static String parseString(final byte[] data, final int offset, final int maxLength) {
            int length = 0;
            while (length < maxLength && offset + length < data.length && data[offset + length] != 0) {
                length++;
            }
            return new String(data, offset, length, StandardCharsets.US_ASCII);
        }
    }
}
