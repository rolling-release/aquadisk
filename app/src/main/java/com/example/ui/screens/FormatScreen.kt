package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.ClusterSizeOption
import com.example.model.FileSystemType
import com.example.model.FormatProgressState
import com.example.model.PartitionScheme
import com.example.model.UsbDriveInfo
import com.example.ui.components.GlassSectionHeader
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.MonoTelemetryBadge
import com.example.ui.theme.LocalLiquidGlassTokens
import com.example.viewmodel.AquaDiskUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FormatScreen(
    state: AquaDiskUiState,
    onRefreshBus: () -> Unit,
    onToggleSandbox: (Boolean) -> Unit,
    onSelectDrive: (String) -> Unit,
    onRequestPermission: (UsbDriveInfo) -> Unit,
    onSelectFileSystem: (FileSystemType) -> Unit,
    onSelectPartitionScheme: (PartitionScheme) -> Unit,
    onSelectClusterSize: (ClusterSizeOption) -> Unit,
    onVolumeLabelChange: (String) -> Unit,
    onToggleZeroFill: (Boolean) -> Unit,
    onStartFormat: () -> Unit,
    onCancelFormat: () -> Unit,
    onDismissProgress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalLiquidGlassTokens.current
    var showConfirmDialog by remember { mutableStateOf(false) }
    var eraseAcknowledged by remember { mutableStateOf(false) }

    val activeDrive = state.activeDrive
    val isReadyToFormat = activeDrive != null && activeDrive.isMassStorage && activeDrive.hasPermission

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Top Liquid Glass Brand Bar & Status Pill
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val (pillText, pillColor, dotColor) = when {
                            state.sandboxModeEnabled -> Triple("Sandbox", MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.tertiary)
                            activeDrive != null && activeDrive.hasPermission -> Triple(stringResource(R.string.status_usb_ready), tokens.statusReady, tokens.statusReady)
                            activeDrive != null -> Triple(stringResource(R.string.status_usb_permission_needed), tokens.statusCaution, tokens.statusCaution)
                            !state.isUsbHostSupported -> Triple(stringResource(R.string.status_usb_host_unsupported), MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.error)
                            else -> Triple(stringResource(R.string.status_usb_waiting), MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        LiquidGlassPill(
                            text = pillText,
                            tint = pillColor,
                            leadingDotColor = dotColor
                        )

                        IconButton(
                            onClick = onRefreshBus,
                            modifier = Modifier.testTag("rescan_usb_button")
                        ) {
                            if (state.isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = stringResource(R.string.action_rescan_usb),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            // 2. Prominent Sandbox Banner if Dry-Run Mode is Active
            if (state.sandboxModeEnabled) {
                item {
                    LiquidGlassCard(
                        accentTint = MaterialTheme.colorScheme.tertiary,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Science,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = stringResource(R.string.status_sandbox_banner),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TextButton(
                                onClick = { onToggleSandbox(false) },
                                modifier = Modifier.testTag("exit_sandbox_button")
                            ) {
                                Text(stringResource(R.string.action_exit_sandbox))
                            }
                        }
                    }
                }
            }

            // 3. Target Drive Hero Card or Real Hardware Empty State
            item {
                if (activeDrive == null) {
                    EmptyUsbHeroCard(
                        isHostSupported = state.isUsbHostSupported,
                        onRescan = onRefreshBus,
                        onEnterSandbox = { onToggleSandbox(true) }
                    )
                } else {
                    ActiveDriveHeroCard(
                        drive = activeDrive,
                        allDrives = state.availableDrives,
                        onSelectDrive = onSelectDrive,
                        onRequestPermission = { onRequestPermission(activeDrive) }
                    )
                }
            }

            // 4. File System Selection Deck
            item {
                GlassSectionHeader(
                    title = stringResource(R.string.section_filesystem),
                    trailing = {
                        Text(
                            text = "Max file: ${state.formatConfig.fileSystem.maxFileSizeLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                )
            }

            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(FileSystemType.entries) { fs ->
                        val selected = state.formatConfig.fileSystem == fs
                        FileSystemGlassTile(
                            fs = fs,
                            selected = selected,
                            onClick = { onSelectFileSystem(fs) }
                        )
                    }
                }
            }

            // Honest hardware note for NTFS/ext4 on unrooted USB Host
            if (state.formatConfig.fileSystem == FileSystemType.NTFS || state.formatConfig.fileSystem == FileSystemType.EXT4) {
                item {
                    LiquidGlassCard(
                        accentTint = tokens.statusCaution,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = tokens.statusCaution,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "FAT32 & exFAT write full cross-platform volumes over Android USB Host. ${state.formatConfig.fileSystem.label} initializes partition & header metadata.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 5. Partition & Cluster Allocation Card
            item {
                GlassSectionHeader(title = stringResource(R.string.section_partition_cluster))
            }

            item {
                LiquidGlassCard(elevated = false) {
                    Text(
                        text = stringResource(R.string.label_partition_scheme),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        PartitionScheme.entries.forEachIndexed { index, scheme ->
                            SegmentedButton(
                                selected = state.formatConfig.partitionScheme == scheme,
                                onClick = { onSelectPartitionScheme(scheme) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = PartitionScheme.entries.size
                                ),
                                icon = {
                                    SegmentedButtonDefaults.Icon(active = state.formatConfig.partitionScheme == scheme)
                                }
                            ) {
                                Text("${scheme.label} · ${scheme.subtitle.substringBefore(" /")}")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = stringResource(R.string.label_cluster_size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ClusterSizeOption.entries.forEach { option ->
                            val isSelected = state.formatConfig.clusterSize == option
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectClusterSize(option) },
                                label = { Text(option.label) },
                                leadingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
            }

            // 6. Volume Label & Erase Mode Card
            item {
                GlassSectionHeader(title = stringResource(R.string.section_volume_options))
            }

            item {
                LiquidGlassCard(elevated = false) {
                    OutlinedTextField(
                        value = state.formatConfig.volumeLabel,
                        onValueChange = onVolumeLabelChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("volume_label_input"),
                        label = { Text(stringResource(R.string.label_volume_name)) },
                        placeholder = { Text(stringResource(R.string.placeholder_volume_name)) },
                        singleLine = true,
                        supportingText = {
                            Text(
                                "${state.formatConfig.volumeLabel.length}/${state.formatConfig.fileSystem.maxVolumeLabelChars} chars (${state.formatConfig.fileSystem.label})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.formatConfig.secureZeroFill) {
                                        Icons.Outlined.DeleteSweep
                                    } else {
                                        Icons.Outlined.FlashOn
                                    },
                                    contentDescription = null,
                                    tint = if (state.formatConfig.secureZeroFill) tokens.statusCaution else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (state.formatConfig.secureZeroFill) {
                                        stringResource(R.string.label_secure_wipe)
                                    } else {
                                        stringResource(R.string.label_quick_format)
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (state.formatConfig.secureZeroFill) {
                                    stringResource(R.string.desc_secure_wipe)
                                } else {
                                    stringResource(R.string.desc_quick_format)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = state.formatConfig.secureZeroFill,
                            onCheckedChange = onToggleZeroFill
                        )
                    }
                }
            }

            // 7. Primary Liquid Glass Action Button
            item {
                val buttonLabel = if (state.sandboxModeEnabled) {
                    stringResource(R.string.action_format_sandbox)
                } else {
                    stringResource(R.string.action_format_drive)
                }

                Button(
                    onClick = {
                        eraseAcknowledged = false
                        showConfirmDialog = true
                    },
                    enabled = isReadyToFormat,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("format_submit_button"),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = buttonLabel,
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        // Progress / Result Glass Overlay
        AnimatedVisibility(
            visible = state.progressState !is FormatProgressState.Idle,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            FormatProgressOverlay(
                progressState = state.progressState,
                onCancel = onCancelFormat,
                onDismiss = onDismissProgress
            )
        }
    }

    // Destructive Erase Confirmation Dialog
    if (showConfirmDialog && activeDrive != null) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = if (activeDrive.isSandboxVirtual) Icons.Outlined.Science else Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = if (activeDrive.isSandboxVirtual) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = if (activeDrive.isSandboxVirtual) {
                        "Run Dry-Run Format?"
                    } else {
                        stringResource(R.string.confirm_erase_title)
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (activeDrive.isSandboxVirtual) {
                            "This executes a full in-memory partition & filesystem build for ${activeDrive.displayName} without touching physical storage."
                        } else {
                            "${stringResource(R.string.confirm_erase_warning)} If the drive is currently mounted, eject it in Android Settings first to avoid a system restart warning."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Target: ${activeDrive.displayName} (${activeDrive.formattedCapacity})",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = "Format: ${state.formatConfig.fileSystem.label} · ${state.formatConfig.partitionScheme.label} · \"${state.formatConfig.volumeLabel.ifBlank { "AQUADISK" }}\"",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (!activeDrive.isSandboxVirtual) {
                        val context = androidx.compose.ui.platform.LocalContext.current
                        OutlinedButton(
                            onClick = {
                                val intent = android.content.Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
                                context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Open Storage Settings to Eject First")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = eraseAcknowledged,
                            onCheckedChange = { eraseAcknowledged = it },
                            modifier = Modifier.testTag("confirm_erase_checkbox")
                        )
                        Text(
                            text = if (activeDrive.isSandboxVirtual) {
                                "Confirm virtual dry-run execution"
                            } else {
                                stringResource(R.string.confirm_erase_checkbox)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        onStartFormat()
                    },
                    enabled = eraseAcknowledged,
                    modifier = Modifier.testTag("confirm_erase_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (activeDrive.isSandboxVirtual) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                ) {
                    Text(
                        if (activeDrive.isSandboxVirtual) "Start Dry-Run" else stringResource(R.string.action_confirm_erase)
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun EmptyUsbHeroCard(
    isHostSupported: Boolean,
    onRescan: () -> Unit,
    onEnterSandbox: () -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_usb_glass_hero_1798329497295)
    } else {
        null
    }

    LiquidGlassCard(
        elevated = true,
        contentPadding = PaddingValues(0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 7.5f)
        ) {
            AsyncImage(
                model = R.drawable.img_usb_glass_hero_1798329497295,
                contentDescription = "Liquid glass USB drive preview",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp)
            ) {
                LiquidGlassPill(
                    text = if (isHostSupported) {
                        stringResource(R.string.host_capability_supported)
                    } else {
                        stringResource(R.string.host_capability_unsupported)
                    },
                    icon = Icons.Outlined.Usb,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.empty_usb_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.empty_usb_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRescan,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan Bus", maxLines = 1)
                }

                Button(
                    onClick = onEnterSandbox,
                    modifier = Modifier
                        .weight(1.35f)
                        .testTag("enter_sandbox_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Science,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_enter_sandbox),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveDriveHeroCard(
    drive: UsbDriveInfo,
    allDrives: List<UsbDriveInfo>,
    onSelectDrive: (String) -> Unit,
    onRequestPermission: () -> Unit
) {
    val tokens = LocalLiquidGlassTokens.current

    LiquidGlassCard(
        elevated = true,
        accentTint = if (drive.isSandboxVirtual) MaterialTheme.colorScheme.tertiary else null
    ) {
        if (allDrives.size > 1) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                items(allDrives) { item ->
                    val selected = item.id == drive.id
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectDrive(item.id) },
                        label = { Text(item.displayName, maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (item.isSandboxVirtual) Icons.Outlined.Science else Icons.Outlined.Usb,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (drive.isSandboxVirtual) Icons.Outlined.Science else Icons.Outlined.Storage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = drive.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${drive.manufacturer} · ${drive.usbClassSummary}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MonoTelemetryBadge(
                label = "Capacity",
                value = drive.formattedCapacity,
                modifier = Modifier.weight(1f)
            )
            MonoTelemetryBadge(
                label = "VID:PID",
                value = drive.vidPidHex,
                modifier = Modifier.weight(1f)
            )
            MonoTelemetryBadge(
                label = "Sector",
                value = "${drive.sectorSizeBytes} B",
                modifier = Modifier.weight(0.85f)
            )
        }

        if (!drive.hasPermission && !drive.isSandboxVirtual) {
            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onRequestPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("grant_usb_permission_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.statusCaution,
                    contentColor = Color.Black
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.LockOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_grant_usb_permission))
            }
        }
    }
}

@Composable
private fun FileSystemGlassTile(
    fs: FileSystemType,
    selected: Boolean,
    onClick: () -> Unit
) {
    LiquidGlassCard(
        modifier = Modifier.width(172.dp),
        elevated = selected,
        accentTint = if (selected) MaterialTheme.colorScheme.primary else null,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = fs.label,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )

            Surface(
                shape = CircleShape,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                }
            ) {
                Text(
                    text = fs.badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = fs.summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = fs.recommendedLimitLabel,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FormatProgressOverlay(
    progressState: FormatProgressState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalLiquidGlassTokens.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        LiquidGlassCard(
            modifier = Modifier.widthIn(max = 460.dp),
            elevated = true,
            contentPadding = PaddingValues(22.dp)
        ) {
            when (progressState) {
                is FormatProgressState.Running -> {
                    val animatedProgress by animateFloatAsState(
                        targetValue = progressState.progress,
                        animationSpec = tween(250),
                        label = "format_progress"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeveloperBoard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.progress_formatting),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        if (progressState.isDryRun) {
                            LiquidGlassPill(text = "DRY-RUN", tint = MaterialTheme.colorScheme.tertiary)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = progressState.phase,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = progressState.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${(animatedProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${progressState.sectorsWritten} / ${progressState.totalMetadataSectors} sectors",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_cancel))
                    }
                }

                is FormatProgressState.Success -> {
                    val entry = progressState.entry
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = tokens.statusReady,
                            modifier = Modifier.size(30.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.progress_complete_title),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = if (entry.isDryRun) "Sandbox Dry-Run Verified" else "Hardware Format Verified",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.statusReady
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MonoTelemetryBadge("File System", entry.fileSystem, Modifier.weight(1f))
                        MonoTelemetryBadge("Scheme", entry.partitionScheme, Modifier.weight(0.8f))
                        MonoTelemetryBadge("Time", "${entry.durationMs} ms", Modifier.weight(0.9f))
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = entry.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_done))
                    }
                }

                is FormatProgressState.Error -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = stringResource(R.string.progress_failed_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = progressState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(stringResource(R.string.action_done))
                    }
                }

                FormatProgressState.Idle -> Unit
            }
        }
    }
}
