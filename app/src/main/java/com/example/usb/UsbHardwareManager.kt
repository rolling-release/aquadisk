package com.example.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.core.content.ContextCompat
import com.example.model.MountedVolumeInfo
import com.example.model.UsbDriveInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

class UsbHardwareManager(private val context: Context) {

    private val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
    private val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager

    private val _isUsbHostSupported = MutableStateFlow(
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
    )
    val isUsbHostSupported: StateFlow<Boolean> = _isUsbHostSupported.asStateFlow()

    private val _attachedUsbDevices = MutableStateFlow<List<UsbDriveInfo>>(emptyList())
    val attachedUsbDevices: StateFlow<List<UsbDriveInfo>> = _attachedUsbDevices.asStateFlow()

    private val _mountedVolumes = MutableStateFlow<List<MountedVolumeInfo>>(emptyList())
    val mountedVolumes: StateFlow<List<MountedVolumeInfo>> = _mountedVolumes.asStateFlow()

    private var receiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_USB_PERMISSION,
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    refreshNowSync()
                }
            }
        }
    }

    fun registerListeners() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(
            context,
            usbReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
        refreshNowSync()
    }

    fun unregisterListeners() {
        if (!receiverRegistered) return
        try {
            context.unregisterReceiver(usbReceiver)
        } catch (_: IllegalArgumentException) {
        }
        receiverRegistered = false
    }

    fun requestPermission(device: UsbDevice) {
        val manager = usbManager ?: return
        val intent = Intent(ACTION_USB_PERMISSION).apply {
            setPackage(context.packageName)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getBroadcast(context, device.deviceId, intent, flags)
        manager.requestPermission(device, pendingIntent)
    }

    suspend fun refreshHardwareState() = withContext(Dispatchers.IO) {
        _isUsbHostSupported.value =
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        _attachedUsbDevices.value = scanUsbDevices()
        _mountedVolumes.value = scanMountedVolumes()
    }

    private fun refreshNowSync() {
        _attachedUsbDevices.value = scanUsbDevices()
        _mountedVolumes.value = scanMountedVolumes()
    }

    private fun scanUsbDevices(): List<UsbDriveInfo> {
        val manager = usbManager ?: return emptyList()
        return manager.deviceList.values.map { device ->
            val massStorageIntf = UsbMassStorageTransport.findMassStorageInterface(device)
            val isMassStorage = massStorageIntf != null ||
                device.deviceClass == UsbConstants.USB_CLASS_MASS_STORAGE
            val hasPerm = manager.hasPermission(device)

            var capacityBytes = 0L
            var sectorSize = 512
            var totalSectors = 0L
            var scsiProductName: String? = null

            if (isMassStorage && hasPerm) {
                try {
                    UsbMassStorageTransport(manager, device).use { transport ->
                        transport.open()
                        val cap = transport.readCapacity10()
                        capacityBytes = cap.totalBytes
                        sectorSize = cap.blockSize
                        totalSectors = cap.totalBlocks
                        val inq = transport.inquiry()
                        if (inq.product.isNotBlank()) {
                            scsiProductName = "${inq.vendor} ${inq.product}".trim()
                        }
                    }
                } catch (_: Exception) {
                }
            }

            val fallbackName = device.productName?.takeIf { it.isNotBlank() }
                ?: scsiProductName
                ?: "USB Device ${String.format("%04X:%04X", device.vendorId, device.productId)}"

            UsbDriveInfo(
                id = "usb_${device.deviceId}_${device.vendorId}_${device.productId}",
                displayName = fallbackName,
                manufacturer = device.manufacturerName?.takeIf { it.isNotBlank() } ?: "USB Peripheral",
                vendorId = device.vendorId,
                productId = device.productId,
                devicePath = device.deviceName,
                isMassStorage = isMassStorage,
                hasPermission = hasPerm,
                capacityBytes = capacityBytes,
                sectorSizeBytes = sectorSize,
                totalSectors = totalSectors,
                usbClassSummary = if (isMassStorage) "Mass Storage (SCSI BOT)" else "USB Class ${device.deviceClass}",
                interfaceCount = device.interfaceCount,
                isSandboxVirtual = false,
                usbDevice = device
            )
        }.sortedByDescending { it.isMassStorage }
    }

    private fun scanMountedVolumes(): List<MountedVolumeInfo> {
        val sm = storageManager ?: return emptyList()
        return sm.storageVolumes.mapIndexed { index, vol ->
            val dir: File? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                vol.directory
            } else if (vol.isPrimary) {
                context.filesDir
            } else {
                null
            }

            var totalBytes = 0L
            var availBytes = 0L
            if (dir != null && dir.exists()) {
                try {
                    val stat = StatFs(dir.absolutePath)
                    totalBytes = stat.totalBytes
                    availBytes = stat.availableBytes
                } catch (_: Exception) {
                }
            }

            val desc = try {
                vol.getDescription(context)
            } catch (_: Exception) {
                "Storage Volume"
            }

            MountedVolumeInfo(
                id = vol.uuid ?: "vol_$index",
                description = desc,
                uuid = vol.uuid ?: if (vol.isPrimary) "PRIMARY" else "UNMOUNTED",
                state = vol.state,
                isRemovable = vol.isRemovable,
                isPrimary = vol.isPrimary,
                totalBytes = totalBytes,
                availableBytes = availBytes
            )
        }
    }

    fun getUsbManager(): UsbManager? = usbManager

    companion object {
        private const val ACTION_USB_PERMISSION = "com.aistudio.aquadisk.xkmvqr.USB_PERMISSION"
    }
}
