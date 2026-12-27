package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.formatByteSize
import com.example.ui.components.GlassSectionHeader
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.MonoTelemetryBadge
import com.example.ui.theme.LocalLiquidGlassTokens
import com.example.viewmodel.AquaDiskUiState

@Composable
fun InspectorScreen(
    state: AquaDiskUiState,
    onRefreshBus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalLiquidGlassTokens.current
    val preview = state.layoutPreview

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.inspector_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Live Android UsbManager & StorageManager telemetry",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onRefreshBus) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.action_rescan_usb),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // 1. Target Partition Geometry Preview
            item {
                GlassSectionHeader(
                    title = stringResource(R.string.inspector_partition_preview),
                    trailing = {
                        LiquidGlassPill(
                            text = "${state.formatConfig.partitionScheme.label} · ${state.formatConfig.fileSystem.label}",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                )
            }

            item {
                LiquidGlassCard(elevated = true) {
                    Text(
                        text = "LBA Sector Map",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // Visual Partition Band
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(16.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(0.10f)
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.tertiary)
                        )
                        Box(
                            modifier = Modifier
                                .weight(0.12f)
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.secondary)
                        )
                        Box(
                            modifier = Modifier
                                .weight(0.78f)
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MonoTelemetryBadge(
                            label = "Part Start",
                            value = "LBA ${preview.partitionStartLba}",
                            modifier = Modifier.weight(1f)
                        )
                        MonoTelemetryBadge(
                            label = "Cluster",
                            value = "${preview.clusterSizeBytes / 1024} KB",
                            modifier = Modifier.weight(0.8f)
                        )
                        MonoTelemetryBadge(
                            label = "Data Start",
                            value = "LBA ${preview.dataStartLba}",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MonoTelemetryBadge(
                            label = "FAT Tables",
                            value = "${preview.fatCount} × ${preview.sectorsPerFat} sec",
                            modifier = Modifier.weight(1f)
                        )
                        MonoTelemetryBadge(
                            label = "Clusters",
                            value = "%,d".format(preview.totalClusters),
                            modifier = Modifier.weight(1f)
                        )
                        MonoTelemetryBadge(
                            label = "Usable",
                            value = formatByteSize(preview.usableBytes),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. USB Host Bus Devices
            item {
                GlassSectionHeader(
                    title = stringResource(R.string.inspector_usb_devices),
                    trailing = {
                        Text(
                            text = "${state.realUsbDevices.size} physical",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }

            if (state.realUsbDevices.isEmpty()) {
                item {
                    LiquidGlassCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Usb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = stringResource(R.string.inspector_no_usb_bus),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(state.realUsbDevices, key = { it.id }) { dev ->
                    LiquidGlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = dev.displayName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${dev.devicePath} · ${dev.usbClassSummary}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LiquidGlassPill(
                                text = if (dev.hasPermission) "Authorized" else "Locked",
                                tint = if (dev.hasPermission) tokens.statusReady else tokens.statusCaution
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MonoTelemetryBadge("VID:PID", dev.vidPidHex, Modifier.weight(1f))
                            MonoTelemetryBadge("Interfaces", "${dev.interfaceCount}", Modifier.weight(0.8f))
                            MonoTelemetryBadge("Capacity", dev.formattedCapacity, Modifier.weight(1f))
                        }
                    }
                }
            }

            // 3. Mounted Android Storage Volumes
            item {
                GlassSectionHeader(
                    title = stringResource(R.string.inspector_storage_volumes),
                    trailing = {
                        Text(
                            text = "${state.mountedVolumes.size} volume(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
            }

            items(state.mountedVolumes, key = { it.id }) { vol ->
                LiquidGlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (vol.isRemovable) Icons.Outlined.SdStorage else Icons.Outlined.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = vol.description,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "UUID: ${vol.uuid} · State: ${vol.state}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        LiquidGlassPill(
                            text = if (vol.isRemovable) "Removable" else "Internal",
                            tint = if (vol.isRemovable) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (vol.totalBytes > 0L) {
                        val usedBytes = (vol.totalBytes - vol.availableBytes).coerceAtLeast(0L)
                        val usedFraction = (usedBytes.toFloat() / vol.totalBytes.toFloat()).coerceIn(0f, 1f)
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { usedFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Used: ${formatByteSize(usedBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Free: ${formatByteSize(vol.availableBytes)} / ${formatByteSize(vol.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
