package com.example.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Real USB Mass Storage Class Bulk-Only Transport (BOT, subclass 0x06 SCSI, protocol 0x50)
 * over Android's UsbDeviceConnection.
 */
class UsbMassStorageTransport(
    private val usbManager: UsbManager,
    private val device: UsbDevice
) : AutoCloseable {

    data class ScsiCapacity(
        val lastLba: Long,
        val blockSize: Int
    ) {
        val totalBlocks: Long get() = lastLba + 1L
        val totalBytes: Long get() = totalBlocks * blockSize.toLong()
    }

    data class ScsiInquiry(
        val vendor: String,
        val product: String,
        val revision: String
    )

    private var connection: UsbDeviceConnection? = null
    private var usbInterface: UsbInterface? = null
    private var inEndpoint: UsbEndpoint? = null
    private var outEndpoint: UsbEndpoint? = null
    private var tagCounter = 1

    fun open() {
        val intf = findMassStorageInterface(device)
            ?: throw IOException("Device does not expose a SCSI Bulk-Only Mass Storage interface.")

        var bulkIn: UsbEndpoint? = null
        var bulkOut: UsbEndpoint? = null
        for (i in 0 until intf.endpointCount) {
            val ep = intf.getEndpoint(i)
            if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                if (ep.direction == UsbConstants.USB_DIR_IN) {
                    bulkIn = ep
                } else {
                    bulkOut = ep
                }
            }
        }

        if (bulkIn == null || bulkOut == null) {
            throw IOException("Missing bulk IN/OUT endpoints on Mass Storage interface.")
        }

        val conn = usbManager.openDevice(device)
            ?: throw IOException("Failed to open USB device connection. Check USB permission.")

        if (!conn.claimInterface(intf, true)) {
            conn.close()
            throw IOException("Unable to claim USB Mass Storage interface.")
        }

        connection = conn
        usbInterface = intf
        inEndpoint = bulkIn
        outEndpoint = bulkOut
    }

    fun testUnitReady(): Boolean {
        val cdb = ByteArray(6)
        return try {
            executeScsiCommand(cdb, ByteArray(0), isRead = true, expectedTransferLength = 0) == 0
        } catch (_: IOException) {
            false
        }
    }

    fun inquiry(): ScsiInquiry {
        val cdb = byteArrayOf(0x12, 0x00, 0x00, 0x00, 36, 0x00)
        val buffer = ByteArray(36)
        val status = executeScsiCommand(cdb, buffer, isRead = true, expectedTransferLength = 36)
        if (status != 0) throw IOException("SCSI INQUIRY failed with status $status")

        val vendor = String(buffer, 8, 8, Charsets.US_ASCII).trim()
        val product = String(buffer, 16, 16, Charsets.US_ASCII).trim()
        val rev = String(buffer, 32, 4, Charsets.US_ASCII).trim()
        return ScsiInquiry(vendor, product, rev)
    }

    fun readCapacity10(): ScsiCapacity {
        val cdb = ByteArray(10)
        cdb[0] = 0x25 // READ CAPACITY (10)
        val buffer = ByteArray(8)
        val status = executeScsiCommand(cdb, buffer, isRead = true, expectedTransferLength = 8)
        if (status != 0) throw IOException("SCSI READ CAPACITY (10) failed with status $status")

        val bb = ByteBuffer.wrap(buffer).order(ByteOrder.BIG_ENDIAN)
        val lastLba = bb.int.toLong() and 0xFFFFFFFFL
        val blockSize = bb.int
        if (blockSize <= 0) throw IOException("Invalid SCSI block size reported: $blockSize")
        return ScsiCapacity(lastLba = lastLba, blockSize = blockSize)
    }

    fun read10(lba: Long, blockCount: Int, blockSize: Int): ByteArray {
        val transferLen = blockCount * blockSize
        val cdb = ByteArray(10)
        val bb = ByteBuffer.wrap(cdb).order(ByteOrder.BIG_ENDIAN)
        bb.put(0x28.toByte())
        bb.put(0x00)
        bb.putInt(lba.toInt())
        bb.put(0x00)
        bb.putShort(blockCount.toShort())

        val buffer = ByteArray(transferLen)
        val status = executeScsiCommand(cdb, buffer, isRead = true, expectedTransferLength = transferLen)
        if (status != 0) throw IOException("SCSI READ (10) at LBA $lba failed (status $status)")
        return buffer
    }

    fun write10(lba: Long, data: ByteArray, blockSize: Int) {
        require(data.size % blockSize == 0) { "Write buffer must align to $blockSize-byte blocks" }
        val maxBlocksPerTransfer = 64 // 32 KB chunks for reliable Android USB host bulk transfers
        val totalBlocks = data.size / blockSize
        var offsetBlocks = 0

        while (offsetBlocks < totalBlocks) {
            val chunkBlocks = min(maxBlocksPerTransfer, totalBlocks - offsetBlocks)
            val byteOffset = offsetBlocks * blockSize
            val chunkBytes = data.copyOfRange(byteOffset, byteOffset + chunkBlocks * blockSize)

            val cdb = ByteArray(10)
            val bb = ByteBuffer.wrap(cdb).order(ByteOrder.BIG_ENDIAN)
            bb.put(0x2A.toByte()) // WRITE (10)
            bb.put(0x00)
            bb.putInt((lba + offsetBlocks).toInt())
            bb.put(0x00)
            bb.putShort(chunkBlocks.toShort())

            val status = executeScsiCommand(
                cdb = cdb,
                data = chunkBytes,
                isRead = false,
                expectedTransferLength = chunkBytes.size
            )
            if (status != 0) {
                throw IOException("SCSI WRITE (10) failed at LBA ${lba + offsetBlocks} (status $status)")
            }
            offsetBlocks += chunkBlocks
        }
    }

    fun synchronizeCache10(): Boolean {
        val cdb = ByteArray(10)
        cdb[0] = 0x35 // SYNCHRONIZE CACHE (10)
        return try {
            executeScsiCommand(cdb, ByteArray(0), isRead = true, expectedTransferLength = 0) == 0
        } catch (_: IOException) {
            false
        }
    }

    private fun executeScsiCommand(
        cdb: ByteArray,
        data: ByteArray,
        isRead: Boolean,
        expectedTransferLength: Int
    ): Int {
        val conn = connection ?: throw IOException("USB connection is not open")
        val outEp = outEndpoint ?: throw IOException("No bulk OUT endpoint")
        val inEp = inEndpoint ?: throw IOException("No bulk IN endpoint")

        val tag = tagCounter++
        val cbw = ByteArray(31)
        val bb = ByteBuffer.wrap(cbw).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(0x43425355) // 'USBC'
        bb.putInt(tag)
        bb.putInt(expectedTransferLength)
        bb.put(if (isRead) 0x80.toByte() else 0x00.toByte())
        bb.put(0x00) // LUN 0
        bb.put(cdb.size.toByte())
        System.arraycopy(cdb, 0, cbw, 15, min(cdb.size, 16))

        val cbwSent = conn.bulkTransfer(outEp, cbw, cbw.size, TIMEOUT_MS)
        if (cbwSent != cbw.size) {
            throw IOException("USB CBW bulkTransfer failed (sent $cbwSent/${cbw.size})")
        }

        if (expectedTransferLength > 0) {
            var transferred = 0
            while (transferred < expectedTransferLength) {
                val chunk = min(16384, expectedTransferLength - transferred)
                val step = if (isRead) {
                    conn.bulkTransfer(inEp, data, transferred, chunk, TIMEOUT_MS)
                } else {
                    conn.bulkTransfer(outEp, data, transferred, chunk, TIMEOUT_MS)
                }
                if (step < 0) {
                    throw IOException("USB data phase transfer stalled at byte $transferred")
                }
                if (step == 0) break
                transferred += step
            }
        }

        val csw = ByteArray(13)
        val cswRead = conn.bulkTransfer(inEp, csw, csw.size, TIMEOUT_MS)
        if (cswRead != csw.size) {
            throw IOException("USB CSW bulkTransfer failed (read $cswRead/${csw.size})")
        }

        val cswBb = ByteBuffer.wrap(csw).order(ByteOrder.LITTLE_ENDIAN)
        val signature = cswBb.int
        val cswTag = cswBb.int
        cswBb.int // residue
        val status = cswBb.get().toInt() and 0xFF

        if (signature != 0x53425355 || cswTag != tag) {
            throw IOException("Invalid USB CSW response signature/tag")
        }
        return status
    }

    override fun close() {
        try {
            usbInterface?.let { intf -> connection?.releaseInterface(intf) }
        } catch (_: Exception) {
        }
        try {
            connection?.close()
        } catch (_: Exception) {
        }
        connection = null
        usbInterface = null
    }

    companion object {
        private const val TIMEOUT_MS = 8000
        private const val SUBCLASS_SCSI = 0x06
        private const val PROTOCOL_BULK_ONLY = 0x50

        fun findMassStorageInterface(device: UsbDevice): UsbInterface? {
            for (i in 0 until device.interfaceCount) {
                val intf = device.getInterface(i)
                if (intf.interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE &&
                    intf.interfaceSubclass == SUBCLASS_SCSI &&
                    intf.interfaceProtocol == PROTOCOL_BULK_ONLY
                ) {
                    return intf
                }
            }
            // Fallback: any USB Mass Storage class interface with bulk IN/OUT
            for (i in 0 until device.interfaceCount) {
                val intf = device.getInterface(i)
                if (intf.interfaceClass == UsbConstants.USB_CLASS_MASS_STORAGE) {
                    return intf
                }
            }
            return null
        }
    }
}
