package com.example.notaservis.ui.screens

import android.app.Activity
import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notaservis.R
import com.example.notaservis.data.model.ItemCategory
import com.example.notaservis.data.model.LineItem
import com.example.notaservis.data.model.PaymentMethod
import com.example.notaservis.data.model.PaymentStatus
import com.example.notaservis.data.model.ServiceStatus
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.ReceiptFormatters
import com.example.notaservis.ui.MainUiState
import com.example.notaservis.ui.components.PaymentStatusBadge
import com.example.notaservis.ui.components.SectionHeaderRow
import com.example.notaservis.ui.components.ServiceProgressCard
import com.example.notaservis.ui.components.StoreLogoBox
import com.example.notaservis.ui.theme.AppColors
import com.example.notaservis.domain.ServiceWarrantyChecker
import com.example.notaservis.domain.WarrantyLookupState
import com.example.notaservis.ui.theme.JetBrainsMonoFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptEditorScreen(
    uiState: MainUiState,
    showMobilePreviewButton: Boolean,
    onInvoiceNumberChange: (String) -> Unit,
    onRegenerateInvoice: () -> Unit,
    onDateChange: (String) -> Unit,
    onCustomerNameChange: (String) -> Unit,
    onCustomerPhoneChange: (String) -> Unit,
    onToggleDeviceSection: () -> Unit,
    onDeviceTypeChange: (String) -> Unit,
    onSerialNumberChange: (String) -> Unit,
    onComplaintChange: (String) -> Unit,
    onAccessoriesChange: (String) -> Unit,
    onAddItem: (ItemCategory) -> Unit,
    onUpdateItem: (String, (LineItem) -> LineItem) -> Unit,
    onRemoveItem: (String) -> Unit,
    onAmountPaidChange: (Long) -> Unit,
    onSetFullPayment: () -> Unit,
    onPaymentMethodChange: (PaymentMethod) -> Unit,
    onPaymentStatusChange: (PaymentStatus) -> Unit,
    onNotesChange: (String) -> Unit,
    ownerUid: String? = null,
    onServiceStatusChange: (ServiceStatus) -> Unit = {},
    onTechnicianNoteChange: (String) -> Unit = {},
    onEstimatedFinishChange: (String) -> Unit = {},
    onTrackingEnabledChange: (Boolean) -> Unit = {},
    onSaveToHistory: () -> Unit,
    onOpenWarrantyReceipt: (com.example.notaservis.data.model.ReceiptRecord) -> Unit = {},
    onOpenPreview: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val draft = uiState.draft
    val store = uiState.store
    val totals = uiState.totals
    val storeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }

    val activeWarrantyConflict = remember(
        draft.id,
        draft.device.serialNumber,
        draft.date,
        uiState.history,
        uiState.isSavedInHistory
    ) {
        if (uiState.isSavedInHistory || uiState.history.any { it.id == draft.id }) {
            null
        } else {
            val refDate = draft.date.ifBlank { ServiceWarrantyChecker.todayIso() }
            val result = ServiceWarrantyChecker.checkWarrantyBySn(
                sn = draft.device.serialNumber,
                history = uiState.history,
                referenceDate = refDate,
                excludeReceiptId = draft.id
            )
            (result as? WarrantyLookupState.Active)?.result
        }
    }

    var showDatePicker by remember { mutableStateOf(false) }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val contactUri = result.data?.data
            if (contactUri == null) {
                onNotify("Tidak ada kontak yang dipilih.")
            } else {
                val projection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                runCatching {
                    context.contentResolver.query(contactUri, projection, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                            val pickedName = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                            val rawNumber = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                            val cleanNumber = rawNumber.replace(Regex("[\\s()-]+"), "")

                            if (pickedName.isNotEmpty()) {
                                onCustomerNameChange(pickedName)
                            }
                            if (cleanNumber.isNotEmpty()) {
                                onCustomerPhoneChange(cleanNumber)
                            }
                            if (pickedName.isNotEmpty() || cleanNumber.isNotEmpty()) {
                                onNotify("Kontak ${pickedName.ifEmpty { cleanNumber }} dimasukkan.")
                            } else {
                                onNotify("Nomor telepon tidak ditemukan pada kontak tersebut.")
                            }
                        } else {
                            onNotify("Data kontak kosong.")
                        }
                    } ?: onNotify("Gagal membaca data kontak.")
                }.onFailure {
                    onNotify("Gagal mengambil kontak dari perangkat.")
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(draft.date) {
            runCatching {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(draft.date)?.time
            }.getOrNull() ?: System.currentTimeMillis()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            onDateChange(sdf.format(Date(millis)))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Batal")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Workshop Hero Ledger Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 3.dp,
            color = AppColors.Slate900
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                AppColors.Slate900,
                                AppColors.Blue900,
                                AppColors.Blue700
                            )
                        )
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_workshop_banner_1797354725367),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.16f)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StoreLogoBox(
                            logoPath = store.logoPath,
                            storeName = storeName,
                            size = 46.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = storeName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (store.tagline.trim().isNotEmpty()) {
                                Text(
                                    text = store.tagline.trim(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AppColors.Sky400,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (store.whatsapp.trim().isNotEmpty()) {
                                Text(
                                    text = "WA ${store.whatsapp.trim()}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }

                    // Live Invoice & Total Summary Strip inside Hero
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Black.copy(alpha = 0.28f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = draft.invoiceNumber.ifBlank { "INV-DRAFT" },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = AppColors.Sky400
                                )
                                Text(
                                    text = ReceiptFormatters.formatRupiah(totals.subtotal),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White
                                )
                            }
                            PaymentStatusBadge(status = draft.paymentStatus)
                        }
                    }
                }
            }
        }

        // Section 1: Info Transaksi & Pelanggan
        SectionCard {
            SectionHeaderRow(
                stepNumber = 1,
                title = "Info Transaksi & Pelanggan",
                badgeText = "Wajib diisi",
                icon = Icons.Default.Person
            )
            HorizontalDivider(color = AppColors.Slate100)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                EditorTextField(
                    label = "Nomor Nota (Otomatis)",
                    value = draft.invoiceNumber,
                    onValueChange = onInvoiceNumberChange,
                    monospace = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("invoice_number_input")
                )
                Surface(
                    modifier = Modifier
                        .padding(bottom = 2.dp)
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onRegenerateInvoice)
                        .testTag("regenerate_invoice_button"),
                    shape = RoundedCornerShape(12.dp),
                    color = AppColors.Blue50,
                    border = BorderStroke(1.dp, AppColors.Blue100)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Buat nomor nota otomatis terbaru",
                            tint = AppColors.Blue700
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Tanggal Transaksi",
                    style = MaterialTheme.typography.labelMedium,
                    color = AppColors.Slate700
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showDatePicker = true }
                        .testTag("invoice_date_button"),
                    shape = RoundedCornerShape(12.dp),
                    color = AppColors.Slate50,
                    border = BorderStroke(1.dp, AppColors.Slate300)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${ReceiptFormatters.formatDateIndo(draft.date)} (${draft.date})",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = AppColors.Slate900
                        )
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = "Pilih tanggal transaksi",
                            tint = AppColors.Blue700,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = AppColors.Slate100)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kontak Pelanggan",
                    style = MaterialTheme.typography.labelLarge,
                    color = AppColors.Slate800
                )
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_PICK).apply {
                            type = ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE
                        }
                        runCatching {
                            contactPickerLauncher.launch(intent)
                        }.onFailure {
                            onNotify("Aplikasi Kontak tidak tersedia di perangkat ini.")
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pick_contact_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AppColors.Blue200),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = AppColors.Blue50,
                        contentColor = AppColors.Blue700
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Contacts,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Input dari Kontak",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            EditorTextField(
                label = "Nama Pelanggan",
                value = draft.customerName,
                onValueChange = onCustomerNameChange,
                placeholder = "Contoh: Budi Santoso",
                modifier = Modifier.testTag("customer_name_input")
            )

            EditorTextField(
                label = "No. HP / WhatsApp Pelanggan",
                value = draft.customerPhone,
                onValueChange = onCustomerPhoneChange,
                placeholder = "Contoh: 081234567890",
                monospace = true,
                keyboardType = KeyboardType.Phone,
                modifier = Modifier.testTag("customer_phone_input")
            )
        }

        // Section 2: Detail Perangkat (Khusus Servis)
        SectionCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleDeviceSection)
                    .padding(vertical = 2.dp)
                    .testTag("toggle_device_section_button"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SectionHeaderRow(
                        stepNumber = 2,
                        title = "Detail Perangkat Servis",
                        subtitle = "Opsional — kosongkan jika hanya beli part",
                        icon = Icons.Default.LaptopMac
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AppColors.Slate100
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (uiState.showDeviceSection) "Tutup" else "Isi",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppColors.Slate700
                        )
                        Icon(
                            imageVector = if (uiState.showDeviceSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = AppColors.Slate700,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = uiState.showDeviceSection,
                enter = androidx.compose.animation.expandVertically(tween(220)) + androidx.compose.animation.fadeIn(tween(220)),
                exit = androidx.compose.animation.shrinkVertically(tween(200)) + androidx.compose.animation.fadeOut(tween(200))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HorizontalDivider(color = AppColors.Slate100)
                    EditorTextField(
                        label = "Tipe Laptop / PC",
                        value = draft.device.deviceType,
                        onValueChange = onDeviceTypeChange,
                        placeholder = "Contoh: Asus Vivobook A412 / PC Rakitan",
                        modifier = Modifier.testTag("device_type_input")
                    )
                    EditorTextField(
                        label = "Nomor Seri (SN)",
                        value = draft.device.serialNumber,
                        onValueChange = onSerialNumberChange,
                        placeholder = "Contoh: L8N0CX123456",
                        monospace = true,
                        modifier = Modifier.testTag("device_sn_input")
                    )
                    if (activeWarrantyConflict != null) {
                        val prev = activeWarrantyConflict.matchedReceipt
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AppColors.Red50,
                            border = BorderStroke(1.dp, AppColors.Red200),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_warranty_conflict_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = "Unit masih masa garansi",
                                        tint = AppColors.Red700,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Unit Masih dalam Masa Garansi",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = AppColors.Red700
                                    )
                                }
                                Text(
                                    text = "Nota baru tidak dapat dibuat. SN ini tercatat pada nota ${prev.invoiceNumber} (${ReceiptFormatters.formatDateIndo(prev.date)}) — kembali ${activeWarrantyConflict.daysElapsed} hari, sisa garansi ${activeWarrantyConflict.remainingDays} hari.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.Slate800
                                )
                                OutlinedButton(
                                    onClick = { onOpenWarrantyReceipt(prev) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, AppColors.Red600),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.Red700)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Visibility,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Lihat Nota Sebelumnya", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    EditorTextField(
                        label = "Keluhan Awal",
                        value = draft.device.complaint,
                        onValueChange = onComplaintChange,
                        placeholder = "Contoh: Tidak tampil gambar / Panas & lemot",
                        modifier = Modifier.testTag("device_complaint_input")
                    )
                    EditorTextField(
                        label = "Kelengkapan",
                        value = draft.device.accessories,
                        onValueChange = onAccessoriesChange,
                        placeholder = "Contoh: Unit + Charger + Tas",
                        modifier = Modifier.testTag("device_accessories_input")
                    )
                }
            }
        }

        // Section 3: Rincian Jasa Servis & Penjualan Part
        SectionCard {
            SectionHeaderRow(
                stepNumber = 3,
                title = "Rincian Jasa & Sparepart",
                subtitle = "Tambahkan satu atau beberapa baris item",
                badgeText = "${draft.items.size} baris",
                icon = Icons.Default.Build
            )
            HorizontalDivider(color = AppColors.Slate100)

            draft.items.forEachIndexed { idx, item ->
                LineItemCard(
                    index = idx,
                    item = item,
                    onUpdate = { transform -> onUpdateItem(item.id, transform) },
                    onRemove = { onRemoveItem(item.id) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onAddItem(ItemCategory.SERVIS) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("add_service_item_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AppColors.Blue300),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = AppColors.Blue50,
                        contentColor = AppColors.Blue800
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Jasa Servis",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = { onAddItem(ItemCategory.PENJUALAN_PART) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("add_part_item_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AppColors.Slate300),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = AppColors.Slate50,
                        contentColor = AppColors.Slate800
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Penjualan Part",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Section 4: Ringkasan Pembayaran
        SectionCard {
            SectionHeaderRow(
                stepNumber = 4,
                title = "Ringkasan Pembayaran",
                icon = Icons.Default.Payments,
                accentColor = AppColors.Emerald700
            )
            HorizontalDivider(color = AppColors.Slate100)

            // Gradient Total Banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AppColors.Slate900
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(AppColors.Slate900, AppColors.Blue900)
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "TOTAL TAGIHAN",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.7.sp),
                            color = AppColors.Sky400
                        )
                        Text(
                            text = "${draft.items.size} item tercatat",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                    Text(
                        text = ReceiptFormatters.formatRupiah(totals.subtotal),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color.White
                    )
                }
            }

            // Payment Method Selector (Tunai / Transfer)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Metode Pembayaran",
                    style = MaterialTheme.typography.labelMedium,
                    color = AppColors.Slate700
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentMethod.entries.forEach { method ->
                        val isSelected = draft.paymentMethod == method
                        val methodBg by animateColorAsState(
                            targetValue = if (isSelected) AppColors.Blue700 else Color.White,
                            animationSpec = tween(180),
                            label = "methodBg"
                        )
                        val methodIcon = if (method == PaymentMethod.TUNAI) {
                            Icons.Default.Payments
                        } else {
                            Icons.Default.AccountBalance
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPaymentMethodChange(method) }
                                .testTag("payment_method_${method.name.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = methodBg,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) AppColors.Blue700 else AppColors.Slate300
                            )
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Icon(
                                    imageVector = methodIcon,
                                    contentDescription = null,
                                    tint = if (isSelected) Color.White else AppColors.Slate500,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = method.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) Color.White else AppColors.Slate700
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = draft.paymentMethod == PaymentMethod.TRANSFER,
                    enter = androidx.compose.animation.expandVertically(tween(200)) + androidx.compose.animation.fadeIn(tween(200)),
                    exit = androidx.compose.animation.shrinkVertically(tween(180)) + androidx.compose.animation.fadeOut(tween(180))
                ) {
                    val hasBank = store.hasBankAccount()
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasBank) AppColors.Blue50 else AppColors.Amber50,
                        border = BorderStroke(1.dp, if (hasBank) AppColors.Blue200 else AppColors.Amber200)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (hasBank) {
                                    "REKENING TOKO (OTOMATIS TAMPIL DI NOTA)"
                                } else {
                                    "REKENING TOKO BELUM DIATUR"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (hasBank) AppColors.Blue700 else AppColors.Amber900
                            )
                            Text(
                                text = if (hasBank) {
                                    ReceiptFormatters.formatStoreBankAccount(store)
                                } else {
                                    "Lengkapi nomor rekening bank di tab Toko agar otomatis tercetak di nota."
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = if (hasBank) JetBrainsMonoFamily else MaterialTheme.typography.bodySmall.fontFamily,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = if (hasBank) AppColors.Slate900 else AppColors.Amber900
                            )
                        }
                    }
                }
            }

            // Amount Paid Input with Bayar Pas chip
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Uang Muka (DP) / Jumlah Dibayar (Rp)",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppColors.Slate700
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = AppColors.Blue50,
                        border = BorderStroke(1.dp, AppColors.Blue100),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onSetFullPayment)
                            .testTag("pay_exact_button")
                    ) {
                        Text(
                            text = "Bayar Pas",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppColors.Blue700,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = ReceiptFormatters.formatNumberInput(draft.amountPaid),
                    onValueChange = { raw ->
                        onAmountPaidChange(ReceiptFormatters.parseNumericInput(raw))
                    },
                    placeholder = { Text("0", color = AppColors.Slate400) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontFeatureSettings = "tnum",
                        textAlign = TextAlign.End
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    colors = editorFieldColors(containerColor = AppColors.Slate50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("amount_paid_input")
                )
            }

            // Remaining / Change Callout Box
            val hasDue = totals.remainingDue > 0L
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (hasDue) AppColors.Red50 else AppColors.Emerald50,
                border = BorderStroke(1.dp, if (hasDue) AppColors.Red200 else AppColors.Emerald200)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (hasDue) "Sisa yang Harus Dibayar" else "Kembalian Pelanggan",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hasDue) AppColors.Red700 else AppColors.Emerald800
                    )
                    Text(
                        text = if (hasDue) {
                            ReceiptFormatters.formatRupiah(totals.remainingDue)
                        } else {
                            ReceiptFormatters.formatRupiah(totals.changeDue)
                        },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (hasDue) AppColors.Red700 else AppColors.Emerald700
                    )
                }
            }

            // Payment Status Selector with icons
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Status Pembayaran",
                    style = MaterialTheme.typography.labelMedium,
                    color = AppColors.Slate700
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentStatus.entries.forEach { status ->
                        val isActive = draft.paymentStatus == status
                        val targetBg = when {
                            !isActive -> Color.White
                            status == PaymentStatus.LUNAS -> AppColors.Emerald700
                            status == PaymentStatus.DP -> AppColors.Amber600
                            else -> AppColors.Red700
                        }
                        val targetBorder = when {
                            !isActive -> AppColors.Slate300
                            status == PaymentStatus.LUNAS -> AppColors.Emerald700
                            status == PaymentStatus.DP -> AppColors.Amber600
                            else -> AppColors.Red700
                        }
                        val bgColor by animateColorAsState(targetBg, tween(180), label = "statusBg")
                        val statusIcon = when (status) {
                            PaymentStatus.LUNAS -> Icons.Default.CheckCircle
                            PaymentStatus.DP -> Icons.Default.Schedule
                            PaymentStatus.BELUM_LUNAS -> Icons.Default.ErrorOutline
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPaymentStatusChange(status) }
                                .testTag("payment_status_${status.name.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = bgColor,
                            border = BorderStroke(1.dp, targetBorder)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            ) {
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = null,
                                    tint = if (isActive) Color.White else AppColors.Slate500,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = status.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isActive) Color.White else AppColors.Slate700,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            EditorTextField(
                label = "Catatan Tambahan Nota (Opsional)",
                value = draft.notes,
                onValueChange = onNotesChange,
                placeholder = "Contoh: Estimasi selesai 2 hari kerja / Garansi part 1 tahun",
                modifier = Modifier.testTag("receipt_notes_input")
            )
        }

        // Section 5: Progres Servis (Realtime Customer Tracking)
        ServiceProgressCard(
            record = draft,
            store = store,
            ownerUid = ownerUid,
            onServiceStatusChange = onServiceStatusChange,
            onTechnicianNoteChange = onTechnicianNoteChange,
            onEstimatedFinishChange = onEstimatedFinishChange,
            onTrackingEnabledChange = onTrackingEnabledChange,
            onNotify = onNotify
        )

        if (activeWarrantyConflict != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AppColors.Red50,
                border = BorderStroke(1.dp, AppColors.Red200),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = AppColors.Red700,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Tidak dapat membuat nota baru: SN masih garansi (${activeWarrantyConflict.matchedReceipt.invoiceNumber}, sisa ${activeWarrantyConflict.remainingDays} hari).",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = AppColors.Red700
                    )
                }
            }
        }

        // Bottom Action Dock
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val isWarrantyBlocked = activeWarrantyConflict != null
            OutlinedButton(
                onClick = onSaveToHistory,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .testTag("save_receipt_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, if (isWarrantyBlocked) AppColors.Red200 else AppColors.Slate300),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (isWarrantyBlocked) AppColors.Red50 else Color.White,
                    contentColor = if (isWarrantyBlocked) AppColors.Red700 else AppColors.Slate900
                )
            ) {
                Icon(
                    imageVector = if (isWarrantyBlocked) Icons.Default.ErrorOutline else Icons.Default.Save,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (uiState.isSavedInHistory) "Perbarui" else "Simpan Nota",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (showMobilePreviewButton) {
                Button(
                    onClick = onOpenPreview,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("preview_receipt_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.Blue700,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pratinjau Nota", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun LineItemCard(
    index: Int,
    item: LineItem,
    onUpdate: ((LineItem) -> LineItem) -> Unit,
    onRemove: () -> Unit
) {
    val rowSubtotal = item.qty.coerceAtLeast(0).toLong() * item.unitPrice.coerceAtLeast(0L)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = AppColors.Slate50,
        border = BorderStroke(1.dp, AppColors.Slate200)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = AppColors.Slate900
                    ) {
                        Text(
                            text = "#${(index + 1).toString().padStart(2, '0')}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(AppColors.Slate200)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        ItemCategory.entries.forEach { cat ->
                            val selected = item.category == cat
                            val catIcon = if (cat == ItemCategory.SERVIS) Icons.Default.Build else Icons.Default.Memory
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (selected) Color.White else Color.Transparent)
                                    .clickable { onUpdate { it.copy(category = cat) } }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = catIcon,
                                    contentDescription = null,
                                    tint = if (selected) AppColors.Blue700 else AppColors.Slate500,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = cat.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) AppColors.Slate900 else AppColors.Slate600
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onRemove,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("remove_item_${index}_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Hapus item ${index + 1}",
                        tint = AppColors.Red600
                    )
                }
            }

            EditorTextField(
                label = "Nama Item / Jasa",
                value = item.name,
                onValueChange = { text -> onUpdate { it.copy(name = text) } },
                placeholder = if (item.category == ItemCategory.SERVIS) {
                    "Contoh: Install Ulang Windows 11 + Repasta"
                } else {
                    "Contoh: SSD NVMe 512GB / RAM DDR4 8GB"
                },
                fillWhite = true,
                modifier = Modifier.testTag("item_name_${index}_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                // Qty Stepper
                Column(
                    modifier = Modifier.weight(0.45f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Qty",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppColors.Slate700
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .border(1.dp, AppColors.Slate300, RoundedCornerShape(12.dp)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp, 50.dp)
                                .clickable {
                                    onUpdate { it.copy(qty = (it.qty - 1).coerceAtLeast(1)) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = "Kurangi jumlah",
                                tint = AppColors.Slate700,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = item.qty.toString(),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = AppColors.Slate900,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(44.dp, 50.dp)
                                .clickable {
                                    onUpdate { it.copy(qty = it.qty + 1) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Tambah jumlah",
                                tint = AppColors.Blue700,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Unit Price
                Column(
                    modifier = Modifier.weight(0.55f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Harga Satuan (Rp)",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppColors.Slate700
                    )
                    OutlinedTextField(
                        value = ReceiptFormatters.formatNumberInput(item.unitPrice),
                        onValueChange = { raw ->
                            onUpdate { it.copy(unitPrice = ReceiptFormatters.parseNumericInput(raw)) }
                        },
                        placeholder = { Text("0", color = AppColors.Slate400) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End
                        ),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        colors = editorFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("item_price_${index}_input")
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.White,
                border = BorderStroke(1.dp, AppColors.Slate200)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Subtotal Baris",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Slate500
                    )
                    Text(
                        text = ReceiptFormatters.formatRupiah(rowSubtotal),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Bold
                        ),
                        color = AppColors.Blue800
                    )
                }
            }
        }
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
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
            content()
        }
    }
}

@Composable
fun EditorTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    monospace: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    minLines: Int = 1,
    singleLine: Boolean = minLines == 1,
    fillWhite: Boolean = true
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = AppColors.Slate700
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = if (placeholder.isNotEmpty()) {
                { Text(placeholder, color = AppColors.Slate400) }
            } else null,
            singleLine = singleLine,
            minLines = minLines,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = if (monospace) JetBrainsMonoFamily else MaterialTheme.typography.bodyMedium.fontFamily
            ),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            shape = RoundedCornerShape(12.dp),
            colors = editorFieldColors(containerColor = if (fillWhite) Color.White else AppColors.Slate50),
            modifier = modifier.fillMaxWidth()
        )
    }
}

@Composable
fun editorFieldColors(containerColor: Color = Color.White) = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = containerColor,
    unfocusedContainerColor = containerColor,
    focusedBorderColor = AppColors.Blue700,
    unfocusedBorderColor = AppColors.Slate300,
    focusedTextColor = AppColors.Slate900,
    unfocusedTextColor = AppColors.Slate900,
    cursorColor = AppColors.Blue700
)
