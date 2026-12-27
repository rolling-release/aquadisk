package com.example

import com.example.model.ClusterSizeOption
import com.example.model.FileSystemType
import com.example.model.FormatConfig
import com.example.model.PartitionScheme
import com.example.usb.FilesystemBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilesystemBuilderTest {

    @Test
    fun mbrFat32_buildsValidSignaturesAndBpb() {
        val totalSectors = 62_500_000L
        val sectorSize = 512
        val config = FormatConfig(
            fileSystem = FileSystemType.FAT32,
            partitionScheme = PartitionScheme.MBR,
            clusterSize = ClusterSizeOption.K16,
            volumeLabel = "TESTUSB"
        )

        val partBatches = FilesystemBuilder.buildPartitionTableBatches(totalSectors, sectorSize, config)
        val mbr = partBatches.first().bytes
        assertEquals(0x55.toByte(), mbr[510])
        assertEquals(0xAA.toByte(), mbr[511])
        assertEquals(0x0C.toByte(), mbr[0x1BE + 4])

        val fsBatches = FilesystemBuilder.buildFilesystemBatches(totalSectors, sectorSize, config)
        val vbr = fsBatches.first().bytes
        assertEquals(0x55.toByte(), vbr[510])
        assertEquals(0xAA.toByte(), vbr[511])
        assertEquals("FAT32   ", String(vbr, 82, 8, Charsets.US_ASCII))
    }

    @Test
    fun gptExfat_buildsEfiHeaderAndExfatMagic() {
        val totalSectors = 125_000_000L
        val sectorSize = 512
        val config = FormatConfig(
            fileSystem = FileSystemType.EXFAT,
            partitionScheme = PartitionScheme.GPT,
            clusterSize = ClusterSizeOption.AUTO,
            volumeLabel = "AQUADISK"
        )

        val partBatches = FilesystemBuilder.buildPartitionTableBatches(totalSectors, sectorSize, config)
        val gptHeader = partBatches[1].bytes
        assertEquals("EFI PART", String(gptHeader, 0, 8, Charsets.US_ASCII))

        val fsBatches = FilesystemBuilder.buildFilesystemBatches(totalSectors, sectorSize, config)
        val exfatBoot = fsBatches.first().bytes
        assertEquals("EXFAT   ", String(exfatBoot, 3, 8, Charsets.US_ASCII))
        assertTrue(FilesystemBuilder.computeLayoutPreview(totalSectors, sectorSize, config).totalClusters > 0L)
    }
}
