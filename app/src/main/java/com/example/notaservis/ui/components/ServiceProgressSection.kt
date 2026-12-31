package com.example.notaservis.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.ServiceStatus
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.ServiceTrackingUtils
import com.example.notaservis.ui.theme.AppColors
import com.example.notaservis.ui.theme.JetBrainsMonoFamily

private data class ServiceStatusPalette(
    val bg: Color,
    val border: Color,
    val text: Color,
    val bar: Color,
    val icon: ImageVector,
    val shortLabel: String
)

private fun paletteFor(status: ServiceStatus): ServiceStatusPalette {
    return when (status) {
        ServiceStatus.ANTRI -> ServiceStatusPalette(
            bg = AppColors.Slate100,
            border = AppColors.Slate300,
            text = AppColors.Slate700,
            bar = AppColors.Slate500,
            icon = Icons.Default.HourglassTop,
            shortLabel = "Antri"
        )
        ServiceStatus.PENGECEKAN -> ServiceStatusPalette(
            bg = AppColors.Blue50,
            border = AppColors.Blue200,
            text = AppColors.Blue700,
            bar = AppColors.Blue600,
            icon = Icons.Default.Search,
            shortLabel = "Dicek"
        )
        ServiceStatus.MENUNGGU_PART -> ServiceStatusPalette(
            bg = AppColors.Amber50,
            border = AppColors.Amber200,
            text = AppColors.Amber700,
            bar = AppColors.Amber600,
            icon = Icons.Default.Inventory2,
            shortLabel = "Tunggu Part"
        )
        ServiceStatus.PROSES_SERVIS -> ServiceStatusPalette(
            bg = AppColors.Blue100,
            border = AppColors.Blue300,
            text = AppColors.Blue800,
            bar = AppColors.Blue700,
            icon = Icons.Default.Build,
            shortLabel = "Dikerjakan"
        )
        ServiceStatus.SIAP_DIAMBIL -> ServiceStatusPalette(
            bg = AppColors.Emerald50,
            border = AppColors.Emerald200,
            text = AppColors.Emerald700,
            bar = AppColors.Emerald600,
            icon = Icons.Default.CheckCircle,
            shortLabel = "Siap Diambil"
        )
        ServiceStatus.SELESAI -> ServiceStatusPalette(
            bg = AppColors.Emerald50,
            border = AppColors.Emerald200,
            text = AppColors.Emerald800,
            bar = AppColors.Emerald700,
            icon = Icons.Default.TaskAlt,
            shortLabel = "Selesai"
        )
        ServiceStatus.BATAL -> ServiceStatusPalette(
            bg = AppColors.Red50,
            border = AppColors.Red200,
            text = AppColors.Red700,
            bar = AppColors.Red600,
            icon = Icons.Default.Cancel,
            shortLabel = "Dibatalkan"
        )
    }
}

@Composable
fun ServiceStatusBadge(
    status: ServiceStatus,
    progressPercent: Int = status.defaultProgress,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = paletteFor(status)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = palette.bg,
        border = BorderStroke(1.dp, palette.border)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 9.dp,
                vertical = if (compact) 3.dp else 4.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = palette.icon,
                contentDescription = null,
                tint = palette.text,
                modifier = Modifier.size(if (compact) 11.dp else 13.dp)
            )
            Text(
                text = if (compact) palette.shortLabel else "${palette.shortLabel} · $progressPercent%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (compact) 10.sp else 11.sp
                ),
                color = palette.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ServiceProgressCard(
    record: ReceiptRecord,
    store: StoreProfile,
    ownerUid: String?,
    onServiceStatusChange: (ServiceStatus) -> Unit,
    onTechnicianNoteChange: (String) -> Unit,
    onEstimatedFinishChange: (String) -> Unit,
    onTrackingEnabledChange: (Boolean) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = paletteFor(record.serviceStatus)
    val hasValidPhone = ServiceTrackingUtils.normalizeWhatsAppNumber(record.customerPhone).isNotEmpty()
    val progressFloat = (record.progressPercent.coerceIn(0, 100)) / 100f

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Slate200),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionHeaderRow(
                stepNumber = 5,
                title = "Progres Servis",
                subtitle = "Pantau pelanggan via link WhatsApp (realtime)",
                badgeText = if (record.trackingEnabled) "LIVE" else "NONAKTIF",
                icon = Icons.Default.TrackChanges,
                accentColor = if (record.trackingEnabled) AppColors.Blue700 else AppColors.Slate500
            )

            // Toggle visibility on customer tracking page
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (record.trackingEnabled) AppColors.Blue50 else AppColors.Slate50,
                border = BorderStroke(
                    1.dp,
                    if (record.trackingEnabled) AppColors.Blue200 else AppColors.Slate200
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Tampilkan di Link Pantau Customer",
                            style = MaterialTheme.typography.labelLarge,
                            color = AppColors.Slate900
                        )
                        Text(
                            text = "Hanya status, unit, keluhan & catatan teknisi publik yang tampil. Harga & nomor WA disembunyikan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate600
                        )
                    }
                    Switch(
                        checked = record.trackingEnabled,
                        onCheckedChange = onTrackingEnabledChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AppColors.Blue700,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = AppColors.Slate300
                        ),
                        modifier = Modifier.testTag("tracking_enabled_switch")
                    )
                }
            }

            // Progress bar & current status summary
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = record.serviceStatus.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.text
                    )
                    Text(
                        text = "${record.progressPercent}%",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.text
                    )
                }
                LinearProgressIndicator(
                    progress = { progressFloat },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = palette.bar,
                    trackColor = AppColors.Slate200
                )
            }

            // Horizontal status chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ServiceStatus.entries.forEach { status ->
                    val isSelected = record.serviceStatus == status
                    val chipPalette = paletteFor(status)
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onServiceStatusChange(status) }
                            .testTag("service_status_chip_${status.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) chipPalette.bar else Color.White,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) chipPalette.bar else AppColors.Slate300
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = chipPalette.icon,
                                contentDescription = null,
                                tint = if (isSelected) Color.White else chipPalette.text,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = chipPalette.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) Color.White else AppColors.Slate700,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Estimated finish
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "Estimasi Selesai (Opsional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = AppColors.Slate700
                )
                OutlinedTextField(
                    value = record.estimatedFinish,
                    onValueChange = { if (it.length <= 40) onEstimatedFinishChange(it) },
                    placeholder = { Text("Contoh: Besok sore / 2–3 hari kerja", color = AppColors.Slate400) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = AppColors.Blue700,
                        unfocusedBorderColor = AppColors.Slate300
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("estimated_finish_input")
                )
            }

            // Public technician note
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "Catatan Teknisi untuk Pelanggan (Publik)",
                    style = MaterialTheme.typography.labelMedium,
                    color = AppColors.Slate700
                )
                OutlinedTextField(
                    value = record.technicianNote,
                    onValueChange = { if (it.length <= 1000) onTechnicianNoteChange(it) },
                    placeholder = {
                        Text(
                            "Contoh: Menunggu konfirmasi harga LCD / SSD sudah terpasang, sedang tes nyala",
                            color = AppColors.Slate400
                        )
                    },
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = AppColors.Blue700,
                        unfocusedBorderColor = AppColors.Slate300
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("technician_note_input")
                )
            }

            // Info warning if phone empty or not signed in
            if (!hasValidPhone) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AppColors.Amber50,
                    border = BorderStroke(1.dp, AppColors.Amber200)
                ) {
                    Text(
                        text = "Isi nomor WhatsApp pelanggan di Bagian 1 agar unit dapat dipantau secara realtime melalui filter nomor WA.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Amber900,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else if (ownerUid.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AppColors.Slate50,
                    border = BorderStroke(1.dp, AppColors.Slate200)
                ) {
                    Text(
                        text = "Masuk ke akun Google di tab Toko agar pembaruan status otomatis tersinkron ke link pantau customer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Slate600,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            HorizontalDivider(color = AppColors.Slate100)

            // Share / Copy link actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        ServiceTrackingUtils.copyTrackingLink(
                            context = context,
                            store = store,
                            ownerUid = ownerUid,
                            customerPhone = record.customerPhone
                        )
                        onNotify(
                            if (hasValidPhone) "Link pantau servis disalin ke clipboard."
                            else "Link halaman pantau servis disalin ke clipboard."
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("copy_tracking_link_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AppColors.Slate300),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        tint = AppColors.Blue700,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Salin Link",
                        style = MaterialTheme.typography.labelLarge,
                        color = AppColors.Slate900,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = {
                        ServiceTrackingUtils.shareTrackingLinkViaWhatsApp(
                            context = context,
                            record = record,
                            store = store,
                            ownerUid = ownerUid
                        ).onFailure { err ->
                            onNotify(err.message ?: "Gagal membuka WhatsApp.")
                        }
                    },
                    enabled = hasValidPhone,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("share_tracking_wa_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.Emerald700,
                        contentColor = Color.White,
                        disabledContainerColor = AppColors.Slate200,
                        disabledContentColor = AppColors.Slate500
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Chat,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Kirim Link WA",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ServiceProgressQuickSheet(
    record: ReceiptRecord,
    store: StoreProfile,
    ownerUid: String?,
    onDismiss: () -> Unit,
    onSave: (
        newStatus: ServiceStatus,
        technicianNote: String,
        estimatedFinish: String,
        trackingEnabled: Boolean
    ) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedStatus by remember(record.id) { mutableStateOf(record.serviceStatus) }
    var technicianNote by remember(record.id) { mutableStateOf(record.technicianNote) }
    var estimatedFinish by remember(record.id) { mutableStateOf(record.estimatedFinish) }
    var trackingEnabled by remember(record.id) { mutableStateOf(record.trackingEnabled) }

    val palette = paletteFor(selectedStatus)
    val hasValidPhone = ServiceTrackingUtils.normalizeWhatsAppNumber(record.customerPhone).isNotEmpty()
    val previewRecord = record.copy(
        serviceStatus = selectedStatus,
        progressPercent = selectedStatus.defaultProgress,
        technicianNote = technicianNote,
        estimatedFinish = estimatedFinish,
        trackingEnabled = trackingEnabled
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Update Progres Servis",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = AppColors.Slate900
                    )
                    Text(
                        text = "${record.invoiceNumber} · ${record.device.deviceType.trim().ifEmpty { "Unit Servis" }}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = AppColors.Blue700,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ServiceStatusBadge(status = selectedStatus, progressPercent = selectedStatus.defaultProgress)
            }

            LinearProgressIndicator(
                progress = { selectedStatus.defaultProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = palette.bar,
                trackColor = AppColors.Slate200
            )

            Text(
                text = "Pilih Status",
                style = MaterialTheme.typography.labelMedium,
                color = AppColors.Slate700
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ServiceStatus.entries.forEach { status ->
                    val isSelected = selectedStatus == status
                    val chipPalette = paletteFor(status)
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selectedStatus = status }
                            .testTag("sheet_status_${status.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) chipPalette.bar else AppColors.Slate50,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) chipPalette.bar else AppColors.Slate200
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = chipPalette.icon,
                                contentDescription = null,
                                tint = if (isSelected) Color.White else chipPalette.text,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = chipPalette.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) Color.White else AppColors.Slate800
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = estimatedFinish,
                onValueChange = { if (it.length <= 40) estimatedFinish = it },
                label = { Text("Estimasi Selesai (Opsional)") },
                placeholder = { Text("Contoh: Besok jam 15.00") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AppColors.Blue700,
                    unfocusedBorderColor = AppColors.Slate300
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sheet_estimated_finish_input")
            )

            OutlinedTextField(
                value = technicianNote,
                onValueChange = { if (it.length <= 1000) technicianNote = it },
                label = { Text("Catatan Teknisi (Tampil di Customer)") },
                placeholder = { Text("Info pengerjaan terbaru untuk pelanggan...") },
                minLines = 2,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AppColors.Blue700,
                    unfocusedBorderColor = AppColors.Slate300
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sheet_technician_note_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Slate50)
                    .border(1.dp, AppColors.Slate200, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Aktifkan Link Pantau Realtime",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.Slate800,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = trackingEnabled,
                    onCheckedChange = { trackingEnabled = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = AppColors.Blue700
                    ),
                    modifier = Modifier.testTag("sheet_tracking_switch")
                )
            }

            Button(
                onClick = {
                    onSave(selectedStatus, technicianNote.trim(), estimatedFinish.trim(), trackingEnabled)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("sheet_save_progress_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.Blue700,
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Simpan & Sinkronkan Progres", style = MaterialTheme.typography.labelLarge)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        ServiceTrackingUtils.copyTrackingLink(
                            context = context,
                            store = store,
                            ownerUid = ownerUid,
                            customerPhone = record.customerPhone
                        )
                        onNotify("Link pantau servis disalin.")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("sheet_copy_link_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AppColors.Slate300)
                ) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = null,
                        tint = AppColors.Blue700,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Salin Link", style = MaterialTheme.typography.labelMedium, color = AppColors.Slate900)
                }

                OutlinedButton(
                    onClick = {
                        ServiceTrackingUtils.shareTrackingLinkViaWhatsApp(
                            context = context,
                            record = previewRecord,
                            store = store,
                            ownerUid = ownerUid
                        ).onFailure { err ->
                            onNotify(err.message ?: "Gagal membuka WhatsApp.")
                        }
                    },
                    enabled = hasValidPhone,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("sheet_share_wa_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (hasValidPhone) AppColors.Emerald200 else AppColors.Slate200)
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.Chat,
                        contentDescription = null,
                        tint = if (hasValidPhone) AppColors.Emerald700 else AppColors.Slate400,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "Kirim Link WA",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasValidPhone) AppColors.Emerald700 else AppColors.Slate400
                    )
                }
            }
        }
    }
}
