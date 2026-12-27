package com.example.model

import android.hardware.usb.UsbDevice
import java.util.Locale

enum class FileSystemType(
    val label: String,
    val badge: String,
    val maxFileSizeLabel: String,
    val recommendedLimitLabel: String,
    val maxVolumeLabelChars: Int,
    val mbrPartitionType: Byte,
    val summary: String,
    val supportsAndroid: Boolean,
    val supportsWindows: Boolean,
    val supportsMac: Boolean,
    val supportsLinux: Boolean
) {
    EXFAT(
        label = "exFAT",
        badge = "Recommended",
        maxFileSizeLabel = "16 EB",
        recommendedLimitLabel = "No practical limit",
        maxVolumeLabelChars = 15,
        mbrPartitionType = 0x07.toByte(),
        summary = "Best for 64 GB+ flash drives, 4K video files > 4 GB, and cross-platform Android/macOS/Windows transfers.",
        supportsAndroid = true,
        supportsWindows = true,
        supportsMac = true,
        supportsLinux = true
    ),
    FAT32(
        label = "FAT32",
        badge = "Universal",
        maxFileSizeLabel = "4 GB",
        recommendedLimitLabel = "Up to 2 TB (32 GB optimal)",
        maxVolumeLabelChars = 11,
        mbrPartitionType = 0x0C.toByte(),
        summary = "Maximum compatibility with car stereos, cameras, game consoles, BIOS updaters, and legacy devices.",
        supportsAndroid = true,
        supportsWindows = true,
        supportsMac = true,
        supportsLinux = true
    ),
    NTFS(
        label = "NTFS",
        badge = "Workstation",
        maxFileSizeLabel = "16 TB",
        recommendedLimitLabel = "Large volumes",
        maxVolumeLabelChars = 32,
        mbrPartitionType = 0x07.toByte(),
        summary = "Journaled Windows desktop filesystem with file permissions and compression support.",
        supportsAndroid = false,
        supportsWindows = true,
        supportsMac = false,
        supportsLinux = true
    ),
    EXT4(
        label = "ext4",
        badge = "Linux / Root",
        maxFileSizeLabel = "16 TB",
        recommendedLimitLabel = "Up to 1 EB",
        maxVolumeLabelChars = 16,
        mbrPartitionType = 0x83.toByte(),
        summary = "Linux native journaling filesystem ideal for SBCs, SteamOS/Linux workstations, and embedded storage.",
        supportsAndroid = false,
        supportsWindows = false,
        supportsMac = false,
        supportsLinux = true
    )
}

enum class PartitionScheme(
    val label: String,
    val subtitle: String
) {
    MBR("MBR", "Legacy DOS / Universal"),
    GPT("GPT", "Modern UEFI / > 2 TB")
}

enum class ClusterSizeOption(
    val label: String,
    val bytes: Int
) {
    AUTO("Auto", 0),
    K4("4 KB", 4096),
    K16("16 KB", 16384),
    K32("32 KB", 32768),
    K64("64 KB", 65536)
}

data class UsbDriveInfo(
    val id: String,
    val displayName: String,
    val manufacturer: String,
    val vendorId: Int,
    val productId: Int,
    val devicePath: String,
    val isMassStorage: Boolean,
    val hasPermission: Boolean,
    val capacityBytes: Long,
    val sectorSizeBytes: Int,
    val totalSectors: Long,
    val usbClassSummary: String,
    val interfaceCount: Int,
    val isSandboxVirtual: Boolean = false,
    val usbDevice: UsbDevice? = null
) {
    val vidPidHex: String
        get() = String.format(Locale.US, "%04X:%04X", vendorId, productId)

    val formattedCapacity: String
        get() = if (capacityBytes > 0L) formatByteSize(capacityBytes) else "Read on format"
}

data class MountedVolumeInfo(
    val id: String,
    val description: String,
    val uuid: String,
    val state: String,
    val isRemovable: Boolean,
    val isPrimary: Boolean,
    val totalBytes: Long,
    val availableBytes: Long
)

data class PartitionLayoutPreview(
    val partitionStartLba: Long,
    val reservedSectors: Long,
    val fatCount: Int,
    val sectorsPerFat: Long,
    val dataStartLba: Long,
    val clusterSizeBytes: Int,
    val totalClusters: Long,
    val usableBytes: Long
)

data class FormatConfig(
    val fileSystem: FileSystemType = FileSystemType.EXFAT,
    val partitionScheme: PartitionScheme = PartitionScheme.MBR,
    val clusterSize: ClusterSizeOption = ClusterSizeOption.AUTO,
    val volumeLabel: String = "AQUADISK",
    val secureZeroFill: Boolean = false
)

sealed interface FormatProgressState {
    data object Idle : FormatProgressState

    data class Running(
        val phase: String,
        val detail: String,
        val progress: Float,
        val sectorsWritten: Long,
        val totalMetadataSectors: Long,
        val isDryRun: Boolean
    ) : FormatProgressState

    data class Success(
        val entry: FormatHistoryEntry
    ) : FormatProgressState

    data class Error(
        val message: String,
        val isDryRun: Boolean
    ) : FormatProgressState
}

data class FormatHistoryEntry(
    val id: String,
    val timestampMillis: Long,
    val driveName: String,
    val vidPid: String,
    val capacityLabel: String,
    val fileSystem: String,
    val partitionScheme: String,
    val clusterLabel: String,
    val volumeLabel: String,
    val secureWipe: Boolean,
    val durationMs: Long,
    val isDryRun: Boolean,
    val success: Boolean,
    val notes: String
)

fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown"
    val kb = 1000.0
    val mb = kb * 1000.0
    val gb = mb * 1000.0
    val tb = gb * 1000.0
    return when {
        bytes >= tb -> String.format(Locale.US, "%.2f TB", bytes / tb)
        bytes >= gb -> String.format(Locale.US, "%.1f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}
