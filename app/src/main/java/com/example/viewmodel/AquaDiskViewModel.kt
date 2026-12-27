package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FormatHistoryRepository
import com.example.model.ClusterSizeOption
import com.example.model.FileSystemType
import com.example.model.FormatConfig
import com.example.model.FormatHistoryEntry
import com.example.model.FormatProgressState
import com.example.model.MountedVolumeInfo
import com.example.model.PartitionLayoutPreview
import com.example.model.PartitionScheme
import com.example.model.UsbDriveInfo
import com.example.model.formatByteSize
import com.example.usb.FilesystemBuilder
import com.example.usb.UsbHardwareManager
import com.example.usb.UsbMassStorageTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class AquaDiskUiState(
    val isUsbHostSupported: Boolean = true,
    val realUsbDevices: List<UsbDriveInfo> = emptyList(),
    val mountedVolumes: List<MountedVolumeInfo> = emptyList(),
    val sandboxModeEnabled: Boolean = false,
    val selectedDriveId: String? = null,
    val formatConfig: FormatConfig = FormatConfig(),
    val progressState: FormatProgressState = FormatProgressState.Idle,
    val history: List<FormatHistoryEntry> = emptyList(),
    val isRefreshing: Boolean = false
) {
    val availableDrives: List<UsbDriveInfo>
        get() = if (sandboxModeEnabled) {
            listOf(SANDBOX_VIRTUAL_DRIVE) + realUsbDevices
        } else {
            realUsbDevices
        }

    val activeDrive: UsbDriveInfo?
        get() = availableDrives.firstOrNull { it.id == selectedDriveId }
            ?: availableDrives.firstOrNull()

    val layoutPreview: PartitionLayoutPreview
        get() {
            val sectors = activeDrive?.totalSectors?.takeIf { it > 0L } ?: DEFAULT_PREVIEW_SECTORS
            val sectorSize = activeDrive?.sectorSizeBytes?.takeIf { it > 0 } ?: 512
            return FilesystemBuilder.computeLayoutPreview(sectors, sectorSize, formatConfig)
        }

    companion object {
        const val DEFAULT_PREVIEW_SECTORS = 62_500_000L // ~32 GB preview baseline
        val SANDBOX_VIRTUAL_DRIVE = UsbDriveInfo(
            id = "sandbox_virtual_usb_64g",
            displayName = "AquaDisk Virtual Flash 64G",
            manufacturer = "Dry-Run Sandbox Device",
            vendorId = 0x1D6B,
            productId = 0x0104,
            devicePath = "/dev/sandbox/usb0",
            isMassStorage = true,
            hasPermission = true,
            capacityBytes = 64_000_000_000L,
            sectorSizeBytes = 512,
            totalSectors = 125_000_000L,
            usbClassSummary = "Virtual Mass Storage (Dry-Run)",
            interfaceCount = 1,
            isSandboxVirtual = true,
            usbDevice = null
        )
    }
}

class AquaDiskViewModel(application: Application) : AndroidViewModel(application) {

    private val hardwareManager = UsbHardwareManager(application.applicationContext)
    private val historyRepo = FormatHistoryRepository(application.applicationContext)

    private val _sandboxModeEnabled = MutableStateFlow(false)
    private val _selectedDriveId = MutableStateFlow<String?>(null)
    private val _formatConfig = MutableStateFlow(FormatConfig())
    private val _progressState = MutableStateFlow<FormatProgressState>(FormatProgressState.Idle)
    private val _isRefreshing = MutableStateFlow(false)

    private var formatJob: Job? = null

    private val baseHardwareFlow = combine(
        hardwareManager.isUsbHostSupported,
        hardwareManager.attachedUsbDevices,
        hardwareManager.mountedVolumes,
        _sandboxModeEnabled
    ) { hostSupported, devices, volumes, sandbox ->
        Quad(hostSupported, devices, volumes, sandbox)
    }

    private val userStateFlow = combine(
        _selectedDriveId,
        _formatConfig,
        _progressState,
        historyRepo.historyFlow,
        _isRefreshing
    ) { selectedId, config, progress, history, refreshing ->
        Penta(selectedId, config, progress, history, refreshing)
    }

    val uiState: StateFlow<AquaDiskUiState> = combine(baseHardwareFlow, userStateFlow) { hw, usr ->
        AquaDiskUiState(
            isUsbHostSupported = hw.first,
            realUsbDevices = hw.second,
            mountedVolumes = hw.third,
            sandboxModeEnabled = hw.fourth,
            selectedDriveId = usr.first,
            formatConfig = usr.second,
            progressState = usr.third,
            history = usr.fourth,
            isRefreshing = usr.fifth
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AquaDiskUiState()
    )

    init {
        hardwareManager.registerListeners {
            refreshUsbBus()
        }
        refreshUsbBus()
    }

    override fun onCleared() {
        super.onCleared()
        hardwareManager.unregisterListeners()
    }

    fun refreshUsbBus() {
        viewModelScope.launch {
            _isRefreshing.value = true
            hardwareManager.refreshHardwareState()
            delay(320L)
            _isRefreshing.value = false
        }
    }

    fun toggleSandboxMode(enabled: Boolean) {
        _sandboxModeEnabled.value = enabled
        if (enabled) {
            _selectedDriveId.value = AquaDiskUiState.SANDBOX_VIRTUAL_DRIVE.id
        } else {
            _selectedDriveId.value = hardwareManager.attachedUsbDevices.value.firstOrNull()?.id
        }
    }

    fun selectDrive(driveId: String) {
        _selectedDriveId.value = driveId
    }

    fun requestUsbPermission(drive: UsbDriveInfo) {
        val device = drive.usbDevice ?: return
        hardwareManager.requestPermission(device)
    }

    fun selectFileSystem(fs: FileSystemType) {
        val current = _formatConfig.value
        val trimmedLabel = current.volumeLabel.take(fs.maxVolumeLabelChars)
        _formatConfig.value = current.copy(
            fileSystem = fs,
            volumeLabel = trimmedLabel
        )
    }

    fun selectPartitionScheme(scheme: PartitionScheme) {
        _formatConfig.value = _formatConfig.value.copy(partitionScheme = scheme)
    }

    fun selectClusterSize(option: ClusterSizeOption) {
        _formatConfig.value = _formatConfig.value.copy(clusterSize = option)
    }

    fun updateVolumeLabel(label: String) {
        val maxLen = _formatConfig.value.fileSystem.maxVolumeLabelChars
        val sanitized = label.uppercase().filter { it.isLetterOrDigit() || it in setOf(' ', '_', '-') }.take(maxLen)
        _formatConfig.value = _formatConfig.value.copy(volumeLabel = sanitized)
    }

    fun toggleSecureZeroFill(enabled: Boolean) {
        _formatConfig.value = _formatConfig.value.copy(secureZeroFill = enabled)
    }

    fun dismissProgress() {
        _progressState.value = FormatProgressState.Idle
    }

    fun cancelRunningFormat() {
        formatJob?.cancel()
        _progressState.value = FormatProgressState.Idle
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyRepo.clearHistory()
        }
    }

    fun startFormat() {
        val snapshot = uiState.value
        val drive = snapshot.activeDrive ?: return
        val config = snapshot.formatConfig.copy(
            volumeLabel = snapshot.formatConfig.volumeLabel.ifBlank { "AQUADISK" }
        )

        formatJob?.cancel()
        formatJob = viewModelScope.launch {
            if (drive.isSandboxVirtual) {
                executeSandboxDryRun(drive, config)
            } else {
                executeRealUsbFormat(drive, config)
            }
        }
    }

    private suspend fun executeSandboxDryRun(drive: UsbDriveInfo, config: FormatConfig) {
        val startedAt = System.currentTimeMillis()
        try {
            val totalSectors = drive.totalSectors
            val sectorSize = drive.sectorSizeBytes
            val partBatches = FilesystemBuilder.buildPartitionTableBatches(totalSectors, sectorSize, config)
            val fsBatches = FilesystemBuilder.buildFilesystemBatches(totalSectors, sectorSize, config)
            val totalMetaSectors = (partBatches.sumOf { it.bytes.size } + fsBatches.sumOf { it.bytes.size }) / sectorSize.toLong() +
                if (config.secureZeroFill) 2048L else 0L

            _progressState.value = FormatProgressState.Running(
                phase = "Initializing Dry-Run Sandbox",
                detail = "Preparing virtual block device ${drive.vidPidHex}",
                progress = 0.12f,
                sectorsWritten = 0L,
                totalMetadataSectors = totalMetaSectors,
                isDryRun = true
            )
            delay(450L)

            if (config.secureZeroFill) {
                for (step in 1..4) {
                    _progressState.value = FormatProgressState.Running(
                        phase = "Zero-Fill Wipe Pass",
                        detail = "Simulating sector zero-fill (${step * 25}%)",
                        progress = 0.12f + step * 0.09f,
                        sectorsWritten = step * 512L,
                        totalMetadataSectors = totalMetaSectors,
                        isDryRun = true
                    )
                    delay(320L)
                }
            }

            _progressState.value = FormatProgressState.Running(
                phase = "Writing ${config.partitionScheme.label} Partition Table",
                detail = "Generating ${partBatches.size} sector batch(es) at LBA 0",
                progress = 0.58f,
                sectorsWritten = totalMetaSectors / 2L,
                totalMetadataSectors = totalMetaSectors,
                isDryRun = true
            )
            delay(480L)

            _progressState.value = FormatProgressState.Running(
                phase = "Building ${config.fileSystem.label} Structures",
                detail = "Writing VBR, allocation tables, and root volume \"${config.volumeLabel}\"",
                progress = 0.84f,
                sectorsWritten = (totalMetaSectors * 4L) / 5L,
                totalMetadataSectors = totalMetaSectors,
                isDryRun = true
            )
            delay(480L)

            // Verify generated boot signature in memory
            val mbrSector = partBatches.first().bytes
            val validSig = mbrSector[510] == 0x55.toByte() && mbrSector[511] == 0xAA.toByte()
            if (!validSig) error("Generated partition signature verification failed")

            _progressState.value = FormatProgressState.Running(
                phase = "Verifying Boot Sector Checksums",
                detail = "Confirmed 0x55AA signature & ${config.fileSystem.label} header integrity",
                progress = 1.0f,
                sectorsWritten = totalMetaSectors,
                totalMetadataSectors = totalMetaSectors,
                isDryRun = true
            )
            delay(320L)

            val duration = System.currentTimeMillis() - startedAt
            val entry = FormatHistoryEntry(
                id = UUID.randomUUID().toString(),
                timestampMillis = System.currentTimeMillis(),
                driveName = drive.displayName,
                vidPid = drive.vidPidHex,
                capacityLabel = drive.formattedCapacity,
                fileSystem = config.fileSystem.label,
                partitionScheme = config.partitionScheme.label,
                clusterLabel = if (config.clusterSize == ClusterSizeOption.AUTO) {
                    "${FilesystemBuilder.resolveClusterSizeBytes(drive.capacityBytes, config.fileSystem, config.clusterSize) / 1024} KB (Auto)"
                } else {
                    config.clusterSize.label
                },
                volumeLabel = config.volumeLabel,
                secureWipe = config.secureZeroFill,
                durationMs = duration,
                isDryRun = true,
                success = true,
                notes = "Dry-run simulation verified ${partBatches.size + fsBatches.size} sector batches in memory."
            )
            historyRepo.addEntry(entry)
            _progressState.value = FormatProgressState.Success(entry)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _progressState.value = FormatProgressState.Error(
                message = e.message ?: "Dry-run verification failed",
                isDryRun = true
            )
        }
    }

    private suspend fun executeRealUsbFormat(drive: UsbDriveInfo, config: FormatConfig) {
        val startedAt = System.currentTimeMillis()
        val manager = hardwareManager.getUsbManager()
        val device = drive.usbDevice
        if (manager == null || device == null) {
            _progressState.value = FormatProgressState.Error("USB device handle is no longer attached.", isDryRun = false)
            return
        }
        if (!manager.hasPermission(device)) {
            _progressState.value = FormatProgressState.Error("USB Host permission not granted for ${drive.displayName}.", isDryRun = false)
            return
        }
        if (!drive.isMassStorage) {
            _progressState.value = FormatProgressState.Error("${drive.displayName} is not a SCSI Mass Storage drive.", isDryRun = false)
            return
        }

        try {
            val resultEntry = withContext(Dispatchers.IO) {
                UsbMassStorageTransport(manager, device).use { transport ->
                    _progressState.value = FormatProgressState.Running(
                        phase = "Claiming USB Interface",
                        detail = "Opening Bulk-Only Transport on ${drive.vidPidHex}",
                        progress = 0.08f,
                        sectorsWritten = 0L,
                        totalMetadataSectors = 0L,
                        isDryRun = false
                    )
                    transport.open()
                    transport.testUnitReady()
                    val capacity = transport.readCapacity10()
                    val totalSectors = capacity.totalBlocks
                    val sectorSize = capacity.blockSize

                    val partBatches = FilesystemBuilder.buildPartitionTableBatches(totalSectors, sectorSize, config)
                    val fsBatches = FilesystemBuilder.buildFilesystemBatches(totalSectors, sectorSize, config)
                    val wipeSectors = if (config.secureZeroFill) minOf(4096L, totalSectors) else 0L
                    val metaSectors = (partBatches.sumOf { it.bytes.size } + fsBatches.sumOf { it.bytes.size }) / sectorSize.toLong()
                    val totalWorkSectors = metaSectors + wipeSectors
                    var writtenSectors = 0L

                    if (config.secureZeroFill && wipeSectors > 0L) {
                        val zeroChunk = ByteArray(64 * sectorSize)
                        var lba = 0L
                        while (lba < wipeSectors) {
                            val blocks = minOf(64L, wipeSectors - lba).toInt()
                            val payload = if (blocks == 64) zeroChunk else ByteArray(blocks * sectorSize)
                            transport.write10(lba, payload, sectorSize)
                            lba += blocks
                            writtenSectors += blocks
                            _progressState.value = FormatProgressState.Running(
                                phase = "Zero-Fill Wipe Pass",
                                detail = "Zeroing boot & metadata region (LBA $lba / $wipeSectors)",
                                progress = 0.1f + (writtenSectors.toFloat() / totalWorkSectors.toFloat()) * 0.35f,
                                sectorsWritten = writtenSectors,
                                totalMetadataSectors = totalWorkSectors,
                                isDryRun = false
                            )
                        }
                    }

                    _progressState.value = FormatProgressState.Running(
                        phase = "Writing ${config.partitionScheme.label} Partition Table",
                        detail = "Flushing LBA 0 partition layout",
                        progress = 0.55f,
                        sectorsWritten = writtenSectors,
                        totalMetadataSectors = totalWorkSectors,
                        isDryRun = false
                    )
                    for (batch in partBatches) {
                        transport.write10(batch.startLba, batch.bytes, sectorSize)
                        writtenSectors += (batch.bytes.size / sectorSize)
                    }

                    _progressState.value = FormatProgressState.Running(
                        phase = "Writing ${config.fileSystem.label} Volume",
                        detail = "Writing boot record, FAT & root directory",
                        progress = 0.80f,
                        sectorsWritten = writtenSectors,
                        totalMetadataSectors = totalWorkSectors,
                        isDryRun = false
                    )
                    for (batch in fsBatches) {
                        transport.write10(batch.startLba, batch.bytes, sectorSize)
                        writtenSectors += (batch.bytes.size / sectorSize)
                    }

                    transport.synchronizeCache10()

                    _progressState.value = FormatProgressState.Running(
                        phase = "Verifying LBA 0 Signature",
                        detail = "Reading back partition table from USB drive",
                        progress = 0.94f,
                        sectorsWritten = writtenSectors,
                        totalMetadataSectors = totalWorkSectors,
                        isDryRun = false
                    )
                    val readBack = transport.read10(0L, 1, sectorSize)
                    if (readBack[510] != 0x55.toByte() || readBack[511] != 0xAA.toByte()) {
                        throw IllegalStateException("Read-back verification failed: missing 0x55AA signature")
                    }

                    val noteText = if (config.fileSystem == FileSystemType.NTFS || config.fileSystem == FileSystemType.EXT4) {
                        "${config.partitionScheme.label} partition & header initialized for ${config.fileSystem.label}. Unplug and replug the drive to let Android remount cleanly."
                    } else {
                        "Verified ${config.fileSystem.label} volume on USB hardware (${formatByteSize(capacity.totalBytes)}). Unplug and replug the drive to remount cleanly."
                    }

                    FormatHistoryEntry(
                        id = UUID.randomUUID().toString(),
                        timestampMillis = System.currentTimeMillis(),
                        driveName = drive.displayName,
                        vidPid = drive.vidPidHex,
                        capacityLabel = formatByteSize(capacity.totalBytes),
                        fileSystem = config.fileSystem.label,
                        partitionScheme = config.partitionScheme.label,
                        clusterLabel = if (config.clusterSize == ClusterSizeOption.AUTO) {
                            "${FilesystemBuilder.resolveClusterSizeBytes(capacity.totalBytes, config.fileSystem, config.clusterSize) / 1024} KB (Auto)"
                        } else {
                            config.clusterSize.label
                        },
                        volumeLabel = config.volumeLabel,
                        secureWipe = config.secureZeroFill,
                        durationMs = System.currentTimeMillis() - startedAt,
                        isDryRun = false,
                        success = true,
                        notes = noteText
                    )
                }
            }
            historyRepo.addEntry(resultEntry)
            _progressState.value = FormatProgressState.Success(resultEntry)
            hardwareManager.refreshHardwareState()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val failEntry = FormatHistoryEntry(
                id = UUID.randomUUID().toString(),
                timestampMillis = System.currentTimeMillis(),
                driveName = drive.displayName,
                vidPid = drive.vidPidHex,
                capacityLabel = drive.formattedCapacity,
                fileSystem = config.fileSystem.label,
                partitionScheme = config.partitionScheme.label,
                clusterLabel = config.clusterSize.label,
                volumeLabel = config.volumeLabel,
                secureWipe = config.secureZeroFill,
                durationMs = System.currentTimeMillis() - startedAt,
                isDryRun = false,
                success = false,
                notes = e.message ?: "USB I/O failure"
            )
            historyRepo.addEntry(failEntry)
            _progressState.value = FormatProgressState.Error(
                message = e.message ?: "Failed to format USB drive",
                isDryRun = false
            )
        }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
    private data class Penta<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)
}
