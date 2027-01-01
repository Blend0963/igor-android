package work.igor.voiture.android.gps

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import work.igor.voiture.gps.PuceUsb
import work.igor.voiture.gps.SerieUsb

/**
 * Une ligne série en USB, pour un récepteur GPS (lu seulement) et pour le boîtier du portail ([write]). Pas de contrôle de flux, 8 bits de données,
 * pas de parité, 1 bit d'arrêt, au débit donné à [open]. Porté de l'ancienne application de la voiture.
 *
 * - CDC (u-blox et la plupart des récepteurs, Prolific PL2303 aussi) : la requête standard « set line coding » ;
 * - Silicon Labs CP210x : ses requêtes propres (activer, débit, 8N1) ;
 * - WCH CH340 et CH341 : son initialisation, son diviseur et son contrôle de ligne (comme le pilote ch341 de Linux).
 */
internal class UsbSerialPort(private val device: UsbDevice, private val conn: UsbDeviceConnection) {
    val chip: PuceUsb = SerieUsb.puce(device.vendorId, (0 until device.interfaceCount).map { device.getInterface(it).interfaceClass })
    private var dataInterface: UsbInterface? = null
    private var controlIndex = 0
    private var inEndpoint: UsbEndpoint? = null
    private var outEndpoint: UsbEndpoint? = null

    /** Prend l'interface qui porte une entrée « bulk » et règle la ligne. Faux s'il n'y en a pas. */
    fun open(baud: Int): Boolean {
        if (inEndpoint == null) {
            for (i in 0 until device.interfaceCount) {
                val itf = device.getInterface(i)
                if (itf.interfaceClass == UsbConstants.USB_CLASS_COMM) controlIndex = itf.id
                for (e in 0 until itf.endpointCount) {
                    val ep = itf.getEndpoint(e)
                    if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK && ep.direction == UsbConstants.USB_DIR_IN) {
                        if (inEndpoint == null) { inEndpoint = ep; dataInterface = itf }
                    }
                }
            }
            outEndpoint = dataInterface?.let { itf ->
                (0 until itf.endpointCount).map(itf::getEndpoint).firstOrNull { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK && it.direction == UsbConstants.USB_DIR_OUT }
            }
            val itf = dataInterface ?: return false
            if (!conn.claimInterface(itf, true)) { inEndpoint = null; dataInterface = null; return false }
            // Un appareil CDC veut aussi son interface de contrôle pour les requêtes de ligne.
            if (chip == PuceUsb.CDC && controlIndex != itf.id) {
                (0 until device.interfaceCount).map { device.getInterface(it) }
                    .firstOrNull { it.id == controlIndex }?.let { conn.claimInterface(it, true) }
            }
        }
        setBaud(baud)
        return true
    }

    fun setBaud(baud: Int) {
        when (chip) {
            PuceUsb.CDC -> {
                val coding = byteArrayOf(
                    (baud and 0xFF).toByte(), (baud shr 8 and 0xFF).toByte(),
                    (baud shr 16 and 0xFF).toByte(), (baud shr 24 and 0xFF).toByte(),
                    0, 0, 8,  // 1 bit d'arrêt, pas de parité, 8 bits de données
                )
                conn.controlTransfer(0x21, 0x22, 0x03, controlIndex, null, 0, TIMEOUT)  // DTR et RTS
                conn.controlTransfer(0x21, 0x20, 0, controlIndex, coding, coding.size, TIMEOUT)
            }
            PuceUsb.CP210X -> {
                conn.controlTransfer(0x41, 0x00, 0x0001, 0, null, 0, TIMEOUT)  // IFC_ENABLE
                val b = byteArrayOf(
                    (baud and 0xFF).toByte(), (baud shr 8 and 0xFF).toByte(),
                    (baud shr 16 and 0xFF).toByte(), (baud shr 24 and 0xFF).toByte(),
                )
                conn.controlTransfer(0x41, 0x1E, 0, 0, b, 4, TIMEOUT)          // SET_BAUDRATE
                conn.controlTransfer(0x41, 0x03, 0x0800, 0, null, 0, TIMEOUT)  // SET_LINE_CTL 8N1
            }
            PuceUsb.CH34X -> {
                conn.controlTransfer(0x40, 0xA1, 0, 0, null, 0, TIMEOUT)       // initialisation série
                val divisor = SerieUsb.ch34xDivisor(baud) ?: SerieUsb.ch34xDivisor(9600)!!
                conn.controlTransfer(0x40, 0x9A, 0x1312, divisor or 0x80, null, 0, TIMEOUT)  // prédiviseur et diviseur
                conn.controlTransfer(0x40, 0x9A, 0x2518, 0xC3, null, 0, TIMEOUT)  // réception et émission, 8 bits
                conn.controlTransfer(0x40, 0xA4, 0xFFFF xor 0x60, 0, null, 0, TIMEOUT)  // DTR et RTS (actifs à l'état bas)
            }
        }
    }

    /** Les octets reçus dans le délai (0 : rien encore ; −1 : l'appareil est parti). */
    fun read(buffer: ByteArray, timeoutMs: Int): Int {
        val ep = inEndpoint ?: return -1
        return conn.bulkTransfer(ep, buffer, buffer.size, timeoutMs)
    }

    /** Vrai si tout est parti dans le délai. */
    fun write(octets: ByteArray, timeoutMs: Int): Boolean {
        val ep = outEndpoint ?: return false
        return conn.bulkTransfer(ep, octets, octets.size, timeoutMs) == octets.size
    }

    fun close() {
        runCatching { dataInterface?.let { conn.releaseInterface(it) } }
        runCatching { conn.close() }
    }

    companion object {
        private const val TIMEOUT = 1000

        /** Un appareil qui peut être un récepteur GPS : une puce connue, ou une interface série CDC. */
        fun looksLikeSerial(device: UsbDevice): Boolean = SerieUsb.ressembleASerie(
            device.vendorId, device.deviceClass, (0 until device.interfaceCount).map { device.getInterface(it).interfaceClass },
        )
    }
}
