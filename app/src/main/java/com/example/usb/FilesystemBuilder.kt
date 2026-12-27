package com.example.usb

import com.example.model.ClusterSizeOption
import com.example.model.FileSystemType
import com.example.model.FormatConfig
import com.example.model.PartitionLayoutPreview
import com.example.model.PartitionScheme
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import kotlin.math.ceil
import kotlin.math.max
import kotlin.random.Random

/**
 * Computes partition geometry and builds sector-accurate MBR/GPT + FAT32/exFAT metadata blocks.
 */
object FilesystemBuilder {

    const val DEFAULT_PARTITION_START_LBA = 2048L // 1 MiB alignment

    data class SectorWriteBatch(
        val startLba: Long,
        val bytes: ByteArray
    )

    fun resolveClusterSizeBytes(
        totalBytes: Long,
        fileSystem: FileSystemType,
        option: ClusterSizeOption
    ): Int {
        if (option != ClusterSizeOption.AUTO && option.bytes > 0) {
            return option.bytes
        }
        return when (fileSystem) {
            FileSystemType.FAT32 -> when {
                totalBytes <= 256L * 1024 * 1024 -> 4096
                totalBytes <= 8L * 1024 * 1024 * 1024 -> 4096
                totalBytes <= 16L * 1024 * 1024 * 1024 -> 8192
                totalBytes <= 32L * 1024 * 1024 * 1024 -> 16384
                else -> 32768
            }
            FileSystemType.EXFAT -> when {
                totalBytes <= 32L * 1024 * 1024 * 1024 -> 32768
                else -> 131072
            }
            FileSystemType.NTFS, FileSystemType.EXT4 -> 4096
        }
    }

    fun computeLayoutPreview(
        totalSectors: Long,
        sectorSize: Int,
        config: FormatConfig
    ): PartitionLayoutPreview {
        val safeTotalSectors = max(totalSectors, 65536L)
        val totalBytes = safeTotalSectors * sectorSize.toLong()
        val clusterBytes = resolveClusterSizeBytes(totalBytes, config.fileSystem, config.clusterSize)
        val sectorsPerCluster = max(1, clusterBytes / sectorSize)
        val partStart = DEFAULT_PARTITION_START_LBA
        val partSectors = max(1024L, safeTotalSectors - partStart - if (config.partitionScheme == PartitionScheme.GPT) 34L else 0L)

        return when (config.fileSystem) {
            FileSystemType.FAT32 -> {
                val reserved = 32L
                val fatCount = 2
                val tmp = partSectors - reserved
                val sectorsPerFat = max(1L, ((tmp / sectorsPerCluster) * 4L + sectorSize - 1L) / sectorSize)
                val dataStart = partStart + reserved + fatCount * sectorsPerFat
                val dataSectors = max(1L, partSectors - reserved - fatCount * sectorsPerFat)
                val clusters = dataSectors / sectorsPerCluster
                PartitionLayoutPreview(
                    partitionStartLba = partStart,
                    reservedSectors = reserved,
                    fatCount = fatCount,
                    sectorsPerFat = sectorsPerFat,
                    dataStartLba = dataStart,
                    clusterSizeBytes = clusterBytes,
                    totalClusters = clusters,
                    usableBytes = clusters * clusterBytes.toLong()
                )
            }
            FileSystemType.EXFAT -> {
                val reserved = 24L
                val fatOffsetSectors = 24L
                val approxClusters = max(16L, (partSectors - 256L) / sectorsPerCluster)
                val sectorsPerFat = max(1L, ((approxClusters + 2L) * 4L + sectorSize - 1L) / sectorSize)
                val clusterHeapOffset = fatOffsetSectors + sectorsPerFat
                val dataSectors = max(1L, partSectors - clusterHeapOffset)
                val clusters = dataSectors / sectorsPerCluster
                PartitionLayoutPreview(
                    partitionStartLba = partStart,
                    reservedSectors = reserved,
                    fatCount = 1,
                    sectorsPerFat = sectorsPerFat,
                    dataStartLba = partStart + clusterHeapOffset,
                    clusterSizeBytes = clusterBytes,
                    totalClusters = clusters,
                    usableBytes = clusters * clusterBytes.toLong()
                )
            }
            FileSystemType.NTFS, FileSystemType.EXT4 -> {
                val reserved = 16L
                val dataSectors = max(1L, partSectors - reserved)
                val clusters = dataSectors / sectorsPerCluster
                PartitionLayoutPreview(
                    partitionStartLba = partStart,
                    reservedSectors = reserved,
                    fatCount = 0,
                    sectorsPerFat = 0L,
                    dataStartLba = partStart + reserved,
                    clusterSizeBytes = clusterBytes,
                    totalClusters = clusters,
                    usableBytes = clusters * clusterBytes.toLong()
                )
            }
        }
    }

    fun buildPartitionTableBatches(
        totalSectors: Long,
        sectorSize: Int,
        config: FormatConfig
    ): List<SectorWriteBatch> {
        val partStart = DEFAULT_PARTITION_START_LBA
        val partSectors = max(1024L, totalSectors - partStart - if (config.partitionScheme == PartitionScheme.GPT) 34L else 0L)
        return when (config.partitionScheme) {
            PartitionScheme.MBR -> {
                val mbr = ByteArray(sectorSize)
                val pOffset = 0x1BE
                mbr[pOffset] = 0x00 // not active
                mbr[pOffset + 1] = 0x20
                mbr[pOffset + 2] = 0x21
                mbr[pOffset + 3] = 0x00
                mbr[pOffset + 4] = config.fileSystem.mbrPartitionType
                mbr[pOffset + 5] = 0xFE.toByte()
                mbr[pOffset + 6] = 0xFF.toByte()
                mbr[pOffset + 7] = 0xFF.toByte()
                val bb = ByteBuffer.wrap(mbr).order(ByteOrder.LITTLE_ENDIAN)
                bb.putInt(pOffset + 8, partStart.toInt())
                bb.putInt(pOffset + 12, partSectors.coerceAtMost(0xFFFFFFFFL).toInt())
                mbr[510] = 0x55
                mbr[511] = 0xAA.toByte()
                listOf(SectorWriteBatch(0L, mbr))
            }
            PartitionScheme.GPT -> {
                buildGptBatches(totalSectors, sectorSize, partStart, partSectors, config.volumeLabel)
            }
        }
    }

    private fun buildGptBatches(
        totalSectors: Long,
        sectorSize: Int,
        partStart: Long,
        partSectors: Long,
        label: String
    ): List<SectorWriteBatch> {
        val entriesBytes = ByteArray(128 * 128)
        val entriesSectors = (entriesBytes.size / sectorSize).toLong()
        val firstUsableLba = 2L + entriesSectors // 34 on 512B sectors
        val backupEntriesLba = totalSectors - 1L - entriesSectors
        val lastUsableLba = backupEntriesLba - 1L
        val safePartStart = max(partStart, firstUsableLba)
        val safePartEnd = minOf(safePartStart + partSectors - 1L, lastUsableLba)

        // Protective MBR (with standard CHS values for Linux/macOS/Windows parsers)
        val pmbr = ByteArray(sectorSize)
        val pOff = 0x1BE
        pmbr[pOff + 0] = 0x00 // status
        pmbr[pOff + 1] = 0x00 // first CHS head
        pmbr[pOff + 2] = 0x02 // first CHS sector
        pmbr[pOff + 3] = 0x00 // first CHS cylinder
        pmbr[pOff + 4] = 0xEE.toByte() // protective GPT type
        pmbr[pOff + 5] = 0xFF.toByte()
        pmbr[pOff + 6] = 0xFF.toByte()
        pmbr[pOff + 7] = 0xFF.toByte()
        ByteBuffer.wrap(pmbr).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(pOff + 8, 1)
            putInt(pOff + 12, (totalSectors - 1L).coerceAtMost(0xFFFFFFFFL).toInt())
        }
        pmbr[510] = 0x55
        pmbr[511] = 0xAA.toByte()

        // Partition entries (128 entries * 128 bytes = 16384 bytes)
        val entryBb = ByteBuffer.wrap(entriesBytes).order(ByteOrder.LITTLE_ENDIAN)
        // Microsoft Basic Data Partition GUID: EBD0A0A2-B9E5-4433-87C0-68B6B72699C7
        val basicDataGuid = byteArrayOf(
            0xA2.toByte(), 0xA0.toByte(), 0xD0.toByte(), 0xEB.toByte(),
            0xE5.toByte(), 0xB9.toByte(), 0x33.toByte(), 0x44.toByte(),
            0x87.toByte(), 0xC0.toByte(), 0x68.toByte(), 0xB6.toByte(),
            0xB7.toByte(), 0x26.toByte(), 0x99.toByte(), 0xC7.toByte()
        )
        entryBb.put(basicDataGuid)
        val uniqueGuid = Random.nextBytes(16)
        uniqueGuid[6] = ((uniqueGuid[6].toInt() and 0x0F) or 0x40).toByte()
        uniqueGuid[8] = ((uniqueGuid[8].toInt() and 0x3F) or 0x80).toByte()
        entryBb.put(uniqueGuid)
        entryBb.putLong(safePartStart)
        entryBb.putLong(safePartEnd)
        entryBb.putLong(0L) // attributes
        val safeName = label.ifBlank { "AQUADISK" }.take(35)
        for (c in safeName) {
            entryBb.putShort(c.code.toShort())
        }

        val entriesCrc = CRC32().apply { update(entriesBytes) }.value.toInt()
        val diskGuid = Random.nextBytes(16).apply {
            this[6] = ((this[6].toInt() and 0x0F) or 0x40).toByte()
            this[8] = ((this[8].toInt() and 0x3F) or 0x80).toByte()
        }

        fun createGptHeader(myLba: Long, alternateLba: Long, partitionEntryLba: Long): ByteArray {
            val header = ByteArray(sectorSize)
            val hBb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            hBb.put("EFI PART".toByteArray(Charsets.US_ASCII))
            hBb.putInt(0x00010000) // revision 1.0
            hBb.putInt(92) // header size
            hBb.putInt(0) // crc placeholder
            hBb.putInt(0) // reserved
            hBb.putLong(myLba)
            hBb.putLong(alternateLba)
            hBb.putLong(firstUsableLba)
            hBb.putLong(lastUsableLba)
            hBb.put(diskGuid)
            hBb.putLong(partitionEntryLba)
            hBb.putInt(128)
            hBb.putInt(128)
            hBb.putInt(entriesCrc)
            val headerCrc = CRC32().apply { update(header, 0, 92) }.value.toInt()
            hBb.putInt(16, headerCrc)
            return header
        }

        val primaryHeader = createGptHeader(
            myLba = 1L,
            alternateLba = totalSectors - 1L,
            partitionEntryLba = 2L
        )
        val backupHeader = createGptHeader(
            myLba = totalSectors - 1L,
            alternateLba = 1L,
            partitionEntryLba = backupEntriesLba
        )

        return listOf(
            SectorWriteBatch(0L, pmbr),
            SectorWriteBatch(1L, primaryHeader),
            SectorWriteBatch(2L, entriesBytes),
            SectorWriteBatch(backupEntriesLba, entriesBytes),
            SectorWriteBatch(totalSectors - 1L, backupHeader)
        )
    }

    fun buildFilesystemBatches(
        totalSectors: Long,
        sectorSize: Int,
        config: FormatConfig
    ): List<SectorWriteBatch> {
        val layout = computeLayoutPreview(totalSectors, sectorSize, config)
        return when (config.fileSystem) {
            FileSystemType.FAT32 -> buildFat32Batches(totalSectors, sectorSize, layout, config.volumeLabel)
            FileSystemType.EXFAT -> buildExFatBatches(
                totalSectors = totalSectors,
                sectorSize = sectorSize,
                layout = layout,
                rawLabel = config.volumeLabel,
                isGpt = config.partitionScheme == PartitionScheme.GPT
            )
            FileSystemType.NTFS, FileSystemType.EXT4 -> buildPartitionHeaderStub(sectorSize, layout, config)
        }
    }

    private fun buildFat32Batches(
        totalSectors: Long,
        sectorSize: Int,
        layout: PartitionLayoutPreview,
        rawLabel: String
    ): List<SectorWriteBatch> {
        val partStart = layout.partitionStartLba
        val partSectors = max(1024L, totalSectors - partStart)
        val sectorsPerCluster = max(1, layout.clusterSizeBytes / sectorSize)
        val cleanLabel = sanitizeFatLabel(rawLabel)
        val volumeSerial = Random.nextInt()

        // Sector 0: Boot Sector (BPB)
        val vbr = ByteArray(sectorSize)
        val bb = ByteBuffer.wrap(vbr).order(ByteOrder.LITTLE_ENDIAN)
        vbr[0] = 0xEB.toByte()
        vbr[1] = 0x58
        vbr[2] = 0x90.toByte()
        System.arraycopy("MSDOS5.0".toByteArray(Charsets.US_ASCII), 0, vbr, 3, 8)
        bb.putShort(11, sectorSize.toShort())
        vbr[13] = sectorsPerCluster.toByte()
        bb.putShort(14, layout.reservedSectors.toShort())
        vbr[16] = layout.fatCount.toByte()
        bb.putShort(17, 0) // root entry count 0 for FAT32
        bb.putShort(19, 0) // total sectors 16
        vbr[21] = 0xF8.toByte() // media descriptor
        bb.putShort(22, 0) // FATsz16
        bb.putShort(24, 63) // sectors per track
        bb.putShort(26, 255) // heads
        bb.putInt(28, partStart.toInt()) // hidden sectors
        bb.putInt(32, partSectors.coerceAtMost(0xFFFFFFFFL).toInt())
        bb.putInt(36, layout.sectorsPerFat.toInt())
        bb.putShort(40, 0) // extFlags
        bb.putShort(42, 0) // fsVer
        bb.putInt(44, 2) // root cluster = 2
        bb.putShort(48, 1) // FSInfo sector
        bb.putShort(50, 6) // backup boot sector
        vbr[64] = 0x80.toByte()
        vbr[66] = 0x29
        bb.putInt(67, volumeSerial)
        System.arraycopy(cleanLabel.toByteArray(Charsets.US_ASCII), 0, vbr, 71, 11)
        System.arraycopy("FAT32   ".toByteArray(Charsets.US_ASCII), 0, vbr, 82, 8)
        vbr[510] = 0x55
        vbr[511] = 0xAA.toByte()

        // Sector 1: FSInfo
        val fsInfo = ByteArray(sectorSize)
        val fBb = ByteBuffer.wrap(fsInfo).order(ByteOrder.LITTLE_ENDIAN)
        fBb.putInt(0, 0x41615252) // RRaA
        fBb.putInt(484, 0x61417272) // rrAa
        fBb.putInt(488, max(0L, layout.totalClusters - 1L).toInt())
        fBb.putInt(492, 3) // next free cluster
        fsInfo[510] = 0x55
        fsInfo[511] = 0xAA.toByte()

        // First sector of FAT1 & FAT2 (first 3 entries: media, EOC, root dir EOC)
        val fatHead = ByteArray(sectorSize)
        ByteBuffer.wrap(fatHead).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0, 0x0FFFFFF8)
            putInt(4, 0x0FFFFFFF)
            putInt(8, 0x0FFFFFFF)
        }

        // Root directory cluster (Volume Label entry)
        val rootDir = ByteArray(layout.clusterSizeBytes)
        System.arraycopy(cleanLabel.toByteArray(Charsets.US_ASCII), 0, rootDir, 0, 11)
        rootDir[11] = 0x08 // ATTR_VOLUME_ID

        val fat1Start = partStart + layout.reservedSectors
        val fat2Start = fat1Start + layout.sectorsPerFat

        return listOf(
            SectorWriteBatch(partStart, vbr),
            SectorWriteBatch(partStart + 1L, fsInfo),
            SectorWriteBatch(partStart + 6L, vbr),
            SectorWriteBatch(partStart + 7L, fsInfo),
            SectorWriteBatch(fat1Start, fatHead),
            SectorWriteBatch(fat2Start, fatHead),
            SectorWriteBatch(layout.dataStartLba, rootDir)
        )
    }

    private fun buildExFatBatches(
        totalSectors: Long,
        sectorSize: Int,
        layout: PartitionLayoutPreview,
        rawLabel: String,
        isGpt: Boolean
    ): List<SectorWriteBatch> {
        val partStart = layout.partitionStartLba
        val reservedTail = if (isGpt) 34L else 0L
        val partSectors = max(2048L, totalSectors - partStart - reservedTail)
        val sectorsPerCluster = max(1, layout.clusterSizeBytes / sectorSize)
        val sectorShift = Integer.numberOfTrailingZeros(sectorSize)
        val clusterShift = Integer.numberOfTrailingZeros(sectorsPerCluster)

        val fatOffset = 24
        val fatLength = layout.sectorsPerFat.toInt()
        val clusterHeapOffset = fatOffset + fatLength
        val clusterCount = layout.totalClusters.coerceAtLeast(16L).toInt()

        val bitmapBytes = ceil(clusterCount / 8.0).toInt()
        val bitmapClusters = max(1, (bitmapBytes + layout.clusterSizeBytes - 1) / layout.clusterSizeBytes)

        val upcaseTable = buildCompressedUpcaseTable()
        val upcaseChecksum = computeExFatChecksum(upcaseTable)
        val upcaseClusters = max(1, (upcaseTable.size + layout.clusterSizeBytes - 1) / layout.clusterSizeBytes)
        val upcaseStartCluster = 2 + bitmapClusters
        val rootCluster = upcaseStartCluster + upcaseClusters

        // Main Boot Region (12 sectors: 0..10 checksummed + sector 11 checksum)
        val bootRegion = ByteArray(12 * sectorSize)
        val bb = ByteBuffer.wrap(bootRegion).order(ByteOrder.LITTLE_ENDIAN)
        bootRegion[0] = 0xEB.toByte()
        bootRegion[1] = 0x76
        bootRegion[2] = 0x90.toByte()
        System.arraycopy("EXFAT   ".toByteArray(Charsets.US_ASCII), 0, bootRegion, 3, 8)
        bb.putLong(64, partStart)
        bb.putLong(72, partSectors)
        bb.putInt(80, fatOffset)
        bb.putInt(84, fatLength)
        bb.putInt(88, clusterHeapOffset)
        bb.putInt(92, clusterCount)
        bb.putInt(96, rootCluster)
        bb.putInt(100, Random.nextInt()) // serial
        bb.putShort(104, 0x0100) // rev 1.00
        bb.putShort(106, 0x0000) // flags
        bootRegion[108] = sectorShift.toByte()
        bootRegion[109] = clusterShift.toByte()
        bootRegion[110] = 1 // NumberOfFats
        bootRegion[111] = 0x80.toByte() // DriveSelect
        bootRegion[112] = 0xFF.toByte() // PercentInUse
        bootRegion[510] = 0x55
        bootRegion[511] = 0xAA.toByte()

        // Extended boot signatures at sectors 1..8
        for (sec in 1..8) {
            val base = sec * sectorSize
            bootRegion[base + sectorSize - 2] = 0x55
            bootRegion[base + sectorSize - 1] = 0xAA.toByte()
        }

        // Compute exFAT VBR Checksum across sectors 0..10 (bytes 0..11*sectorSize-1, skipping 106, 107, 112)
        var checksum = 0
        for (i in 0 until 11 * sectorSize) {
            if (i == 106 || i == 107 || i == 112) continue
            val rightRotate = ((checksum ushr 1) or (checksum shl 31))
            checksum = rightRotate + (bootRegion[i].toInt() and 0xFF)
        }
        val checksumBase = 11 * sectorSize
        val csBb = ByteBuffer.wrap(bootRegion).order(ByteOrder.LITTLE_ENDIAN)
        for (offset in 0 until sectorSize step 4) {
            csBb.putInt(checksumBase + offset, checksum)
        }

        // Dynamic FAT head sizing so Bitmap, Up-case, and Root chains always fit
        val fatHeadBytes = (((rootCluster + 1) * 4 + sectorSize - 1) / sectorSize) * sectorSize
        val fatHead = ByteArray(fatHeadBytes)
        ByteBuffer.wrap(fatHead).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0, 0xFFFFFFF8.toInt())
            putInt(4, 0xFFFFFFFF.toInt())
            // Bitmap cluster chain
            for (c in 0 until bitmapClusters) {
                val next = if (c == bitmapClusters - 1) 0xFFFFFFFF.toInt() else (2 + c + 1)
                putInt((2 + c) * 4, next)
            }
            // Up-case table cluster chain
            for (c in 0 until upcaseClusters) {
                val next = if (c == upcaseClusters - 1) 0xFFFFFFFF.toInt() else (upcaseStartCluster + c + 1)
                putInt((upcaseStartCluster + c) * 4, next)
            }
            // Root directory cluster
            putInt(rootCluster * 4, 0xFFFFFFFF.toInt())
        }

        // Allocation Bitmap clusters (mark Bitmap, Up-case, and Root clusters allocated)
        val bitmapClusterData = ByteArray(bitmapClusters * layout.clusterSizeBytes)
        val allocatedCount = bitmapClusters + upcaseClusters + 1
        for (i in 0 until allocatedCount) {
            bitmapClusterData[i / 8] = (bitmapClusterData[i / 8].toInt() or (1 shl (i % 8))).toByte()
        }

        // Up-case Table cluster payload (padded to cluster boundary)
        val upcaseClusterData = ByteArray(upcaseClusters * layout.clusterSizeBytes)
        System.arraycopy(upcaseTable, 0, upcaseClusterData, 0, upcaseTable.size)

        // Root directory entries: Volume Label (0x83), Allocation Bitmap (0x81), Up-case (0x82)
        val rootDir = ByteArray(layout.clusterSizeBytes)
        val rBb = ByteBuffer.wrap(rootDir).order(ByteOrder.LITTLE_ENDIAN)
        val cleanLabel = rawLabel.trim().ifBlank { "AQUADISK" }.take(11)
        // Entry 0: Volume Label (0x83)
        rootDir[0] = 0x83.toByte()
        rootDir[1] = cleanLabel.length.toByte()
        for (i in cleanLabel.indices) {
            rBb.putShort(2 + i * 2, cleanLabel[i].code.toShort())
        }
        // Entry 1: Allocation Bitmap (0x81)
        rootDir[32] = 0x81.toByte()
        rootDir[33] = 0x00 // BitmapFlags: first bitmap
        rBb.putInt(32 + 20, 2)
        rBb.putLong(32 + 24, bitmapBytes.toLong())
        // Entry 2: Up-case Table (0x82) — mandatory per Microsoft exFAT spec
        rootDir[64] = 0x82.toByte()
        rBb.putInt(64 + 4, upcaseChecksum)
        rBb.putInt(64 + 20, upcaseStartCluster)
        rBb.putLong(64 + 24, upcaseTable.size.toLong())

        val clusterHeapStart = partStart + clusterHeapOffset
        val upcaseLba = clusterHeapStart + (upcaseStartCluster - 2).toLong() * sectorsPerCluster.toLong()
        val rootLba = clusterHeapStart + (rootCluster - 2).toLong() * sectorsPerCluster.toLong()

        return listOf(
            SectorWriteBatch(partStart, bootRegion),
            SectorWriteBatch(partStart + 12L, bootRegion), // backup boot region
            SectorWriteBatch(partStart + fatOffset, fatHead),
            SectorWriteBatch(clusterHeapStart, bitmapClusterData),
            SectorWriteBatch(upcaseLba, upcaseClusterData),
            SectorWriteBatch(rootLba, rootDir)
        )
    }

    /**
     * Builds a spec-compliant run-length compressed exFAT Up-case Table covering U+0000..U+FFFF.
     */
    private fun buildCompressedUpcaseTable(): ByteArray {
        val codeUnits = ArrayList<Short>()
        var code = 0
        while (code <= 0xFFFF) {
            val ch = code.toChar()
            val upper = ch.uppercaseChar()
            if (upper == ch) {
                var run = 1
                while (code + run <= 0xFFFF) {
                    val nextCh = (code + run).toChar()
                    if (nextCh.uppercaseChar() == nextCh) run++ else break
                }
                if (run >= 3) {
                    codeUnits.add(0xFFFF.toShort())
                    codeUnits.add(run.toShort())
                    code += run
                    continue
                }
            }
            codeUnits.add(upper.code.toShort())
            code++
        }
        val bytes = ByteArray(codeUnits.size * 2)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (u in codeUnits) {
            bb.putShort(u)
        }
        return bytes
    }

    private fun computeExFatChecksum(data: ByteArray): Int {
        var checksum = 0
        for (b in data) {
            val rightRotate = (checksum ushr 1) or (checksum shl 31)
            checksum = rightRotate + (b.toInt() and 0xFF)
        }
        return checksum
    }

    private fun buildPartitionHeaderStub(
        sectorSize: Int,
        layout: PartitionLayoutPreview,
        config: FormatConfig
    ): List<SectorWriteBatch> {
        val header = ByteArray(sectorSize)
        val marker = "${config.fileSystem.label}:${config.volumeLabel.take(16)}".toByteArray(Charsets.US_ASCII)
        System.arraycopy(marker, 0, header, 0, minOf(marker.size, sectorSize - 2))
        header[sectorSize - 2] = 0x55
        header[sectorSize - 1] = 0xAA.toByte()
        return listOf(SectorWriteBatch(layout.partitionStartLba, header))
    }

    private fun sanitizeFatLabel(input: String): String {
        val cleaned = input.uppercase()
            .replace(Regex("[^A-Z0-9 _-]"), "")
            .trim()
            .ifEmpty { "AQUADISK" }
            .take(11)
        return cleaned.padEnd(11, ' ')
    }
}
