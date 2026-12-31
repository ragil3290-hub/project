package com.example.notaservis.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LaptopMac
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notaservis.R
import com.example.notaservis.data.model.PaymentStatus
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.ServiceStatus
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.ReceiptFormatters
import com.example.notaservis.domain.ServiceWarrantyChecker
import com.example.notaservis.domain.WarrantyCheckResult
import com.example.notaservis.domain.WarrantyLookupState
import com.example.notaservis.ui.components.PaymentStatusBadge
import com.example.notaservis.ui.components.ServiceProgressQuickSheet
import com.example.notaservis.ui.components.ServiceStatusBadge
import com.example.notaservis.ui.components.WhatsAppShareFormatDialog
import com.example.notaservis.ui.theme.AppColors
import com.example.notaservis.ui.theme.JetBrainsMonoFamily
import com.example.notaservis.util.ReceiptExporter
import kotlinx.coroutines.launch

private enum class HistoryStatusFilter(val label: String, val status: PaymentStatus?) {
    ALL("Semua", null),
    LUNAS("Lunas", PaymentStatus.LUNAS),
    DP("DP", PaymentStatus.DP),
    BELUM_LUNAS("Belum Lunas", PaymentStatus.BELUM_LUNAS)
}

@Composable
fun HistoryScreen(
    history: List<ReceiptRecord>,
    store: StoreProfile,
    ownerUid: String? = null,
    onLoadReceipt: (ReceiptRecord, Boolean) -> Unit,
    onUpdateServiceProgress: (String, ServiceStatus, String, String, Boolean) -> Unit = { _, _, _, _, _ -> },
    onDeleteReceipt: (String) -> Unit,
    onCreateNew: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(HistoryStatusFilter.ALL) }
    var confirmDeleteId by remember { mutableStateOf<String?>(null) }
    var sendingWaId by remember { mutableStateOf<String?>(null) }
    var waShareTarget by remember { mutableStateOf<Pair<ReceiptRecord, StoreProfile>?>(null) }
    var progressSheetTarget by remember { mutableStateOf<ReceiptRecord?>(null) }
    var warrantySnInput by remember { mutableStateOf("") }
    var warrantyLookupState by remember { mutableStateOf<WarrantyLookupState>(WarrantyLookupState.Idle) }

    val runWarrantyCheck: (String) -> Unit = { rawSn ->
        warrantySnInput = rawSn
        val result = ServiceWarrantyChecker.checkWarrantyBySn(rawSn, history)
        warrantyLookupState = result
        when (result) {
            is WarrantyLookupState.Active -> {
                val info = result.result
                onNotify(
                    "Masih Garansi Servis! Kembali ${info.daysElapsed} hari setelah nota ${info.matchedReceipt.invoiceNumber} (sisa ${info.remainingDays} hari)."
                )
            }
            is WarrantyLookupState.Expired -> {
                val info = result.result
                onNotify(
                    "Garansi servis berakhir (${info.daysElapsed} hari sejak nota ${info.matchedReceipt.invoiceNumber})."
                )
            }
            is WarrantyLookupState.NotFound -> {
                onNotify("Nomor seri tidak ditemukan di riwayat nota.")
            }
            WarrantyLookupState.InvalidSn -> {
                onNotify("Masukkan nomor seri (SN) yang valid minimal 3 karakter.")
            }
            WarrantyLookupState.Idle -> Unit
        }
    }

    progressSheetTarget?.let { targetRecord ->
        ServiceProgressQuickSheet(
            record = targetRecord,
            store = store,
            ownerUid = ownerUid,
            onDismiss = { progressSheetTarget = null },
            onSave = { newStatus, note, eta, enabled ->
                onUpdateServiceProgress(targetRecord.id, newStatus, note, eta, enabled)
            },
            onNotify = onNotify
        )
    }

    waShareTarget?.let { (targetRecord, targetStore) ->
        WhatsAppShareFormatDialog(
            invoiceNumber = targetRecord.invoiceNumber,
            onDismiss = { waShareTarget = null },
            onSelectJpeg = {
                scope.launch {
                    sendingWaId = targetRecord.id
                    runCatching {
                        ReceiptExporter.shareReceiptJpegViaWhatsApp(context, targetRecord, targetStore)
                    }.onSuccess { msg ->
                        onNotify(msg)
                    }.onFailure {
                        onNotify("Gagal membuat gambar JPEG untuk dikirim ke WhatsApp.")
                    }
                    sendingWaId = null
                }
            },
            onSelectPdf = {
                scope.launch {
                    sendingWaId = targetRecord.id
                    runCatching {
                        ReceiptExporter.shareReceiptPdfViaWhatsApp(context, targetRecord, targetStore)
                    }.onSuccess { msg ->
                        onNotify(msg)
                    }.onFailure {
                        onNotify("Gagal membuat file PDF untuk dikirim ke WhatsApp.")
                    }
                    sendingWaId = null
                }
            }
        )
    }

    val activeWarrantyMap = remember(history) {
        ServiceWarrantyChecker.findActiveWarrantyForReceipts(history)
    }

    val filteredHistory = remember(history, searchQuery, statusFilter) {
        val q = searchQuery.trim().lowercase()
        val qNorm = ServiceWarrantyChecker.normalizeSerialNumber(searchQuery)
        history.filter { item ->
            if (statusFilter.status != null && item.paymentStatus != statusFilter.status) {
                return@filter false
            }
            if (q.isEmpty()) return@filter true
            val snMatch = item.device.serialNumber.lowercase().contains(q) ||
                (qNorm.isNotEmpty() && ServiceWarrantyChecker.normalizeSerialNumber(item.device.serialNumber).contains(qNorm))
            item.customerName.lowercase().contains(q) ||
                item.invoiceNumber.lowercase().contains(q) ||
                item.device.deviceType.lowercase().contains(q) ||
                item.customerPhone.lowercase().contains(q) ||
                snMatch
        }
    }

    val metrics = remember(history) {
        var totalBilling = 0L
        var totalCollected = 0L
        var totalRemaining = 0L
        for (rec in history) {
            val t = ReceiptFormatters.calculateReceiptTotals(rec)
            totalBilling += t.subtotal
            totalCollected += minOf(t.amountPaid, t.subtotal)
            totalRemaining += t.remainingDue
        }
        Triple(totalBilling, totalCollected, totalRemaining)
    }

    val statusCounts = remember(history) {
        mapOf(
            HistoryStatusFilter.ALL to history.size,
            HistoryStatusFilter.LUNAS to history.count { it.paymentStatus == PaymentStatus.LUNAS },
            HistoryStatusFilter.DP to history.count { it.paymentStatus == PaymentStatus.DP },
            HistoryStatusFilter.BELUM_LUNAS to history.count { it.paymentStatus == PaymentStatus.BELUM_LUNAS }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Revenue Overview Dashboard Card
        item {
            val totalBilling = metrics.first
            val totalCollected = metrics.second
            val totalRemaining = metrics.third
            val collectionRatio = if (totalBilling > 0L) {
                (totalCollected.toFloat() / totalBilling.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 3.dp,
                color = AppColors.Slate900
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(AppColors.Slate900, AppColors.Blue900)
                            )
                        )
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "RINGKASAN TRANSAKSI",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                color = AppColors.Sky400
                            )
                            Text(
                                text = ReceiptFormatters.formatRupiah(totalBilling),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                        ) {
                            Text(
                                text = "${history.size} Nota",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { collectionRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = AppColors.Emerald600,
                        trackColor = Color.White.copy(alpha = 0.16f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.08f)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Dana Diterima",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                                Text(
                                    text = ReceiptFormatters.formatRupiah(totalCollected),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color(0xFF6EE7B7),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.08f)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Sisa Belum Lunas",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                                Text(
                                    text = ReceiptFormatters.formatRupiah(totalRemaining),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color(0xFFFCA5A5),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Search & Filter Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, AppColors.Slate200),
                shadowElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                "Cari nama, no. nota, HP, unit, atau SN...",
                                color = AppColors.Slate400,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Cari riwayat nota",
                                tint = AppColors.Blue700
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Bersihkan pencarian",
                                        tint = AppColors.Slate500
                                    )
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = editorFieldColors(containerColor = AppColors.Slate50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("history_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppColors.Slate100)
                            .padding(4.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        HistoryStatusFilter.entries.forEach { filter ->
                            val selected = statusFilter == filter
                            val count = statusCounts[filter] ?: 0
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { statusFilter = filter }
                                    .testTag("history_filter_${filter.name.lowercase()}"),
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) Color.White else Color.Transparent,
                                shadowElevation = if (selected) 1.dp else 0.dp
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "${filter.label} ($count)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) AppColors.Blue700 else AppColors.Slate600
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Service Warranty Check Card (90 Days by Serial Number)
        item {
            WarrantyCheckCard(
                snInput = warrantySnInput,
                lookupState = warrantyLookupState,
                onSnInputChange = {
                    warrantySnInput = it
                    if (it.isBlank()) warrantyLookupState = WarrantyLookupState.Idle
                },
                onCheck = { runWarrantyCheck(warrantySnInput) },
                onClear = {
                    warrantySnInput = ""
                    warrantyLookupState = WarrantyLookupState.Idle
                },
                onOpenReceipt = { rec -> onLoadReceipt(rec, true) }
            )
        }

        // Empty States or Receipt Items
        if (history.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, AppColors.Slate200)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_receipts_1797354757509),
                            contentDescription = "Ilustrasi belum ada riwayat nota",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(150.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Text(
                            text = "Belum Ada Riwayat Nota",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppColors.Slate900
                        )
                        Text(
                            text = "Nota yang Anda simpan akan muncul di sini sehingga mudah dicari, dicetak ulang, atau dikirim ke WhatsApp pelanggan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate500,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Button(
                            onClick = onCreateNew,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("create_first_receipt_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Blue700,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buat Nota Pertama", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        } else if (filteredHistory.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, AppColors.Slate200)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Tidak ada nota yang cocok dengan pencarian Anda",
                            style = MaterialTheme.typography.titleSmall,
                            color = AppColors.Slate900,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Coba ubah kata kunci pencarian atau pilih filter status \"Semua\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate500,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(filteredHistory, key = { it.id }) { record ->
                HistoryReceiptCard(
                    record = record,
                    warrantyInfo = activeWarrantyMap[record.id],
                    isDeleting = confirmDeleteId == record.id,
                    isSendingWa = sendingWaId == record.id,
                    onPreview = { onLoadReceipt(record, true) },
                    onEdit = { onLoadReceipt(record, false) },
                    onUpdateProgress = { progressSheetTarget = record },
                    onCheckSnWarranty = { sn -> runWarrantyCheck(sn) },
                    onOpenWarrantyReceipt = { prevRec -> onLoadReceipt(prevRec, true) },
                    onQuickWhatsApp = {
                        val activeStore = record.storeSnapshot?.let { snap ->
                            if (snap.hasBankAccount()) snap else snap.copy(
                                bankName = store.bankName,
                                bankAccountNumber = store.bankAccountNumber,
                                bankAccountHolder = store.bankAccountHolder
                            )
                        } ?: store
                        waShareTarget = record to activeStore
                    },
                    onRequestDelete = { confirmDeleteId = record.id },
                    onConfirmDelete = {
                        onDeleteReceipt(record.id)
                        confirmDeleteId = null
                    },
                    onCancelDelete = { confirmDeleteId = null }
                )
            }
        }
    }
}

@Composable
private fun WarrantyCheckCard(
    snInput: String,
    lookupState: WarrantyLookupState,
    onSnInputChange: (String) -> Unit,
    onCheck: () -> Unit,
    onClear: () -> Unit,
    onOpenReceipt: (ReceiptRecord) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Slate200),
        shadowElevation = 1.dp,
        modifier = Modifier.testTag("warranty_check_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AppColors.Emerald50,
                    border = BorderStroke(1.dp, AppColors.Emerald200)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = AppColors.Emerald700,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(16.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cek Garansi Servis (90 Hari)",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = AppColors.Slate900
                    )
                    Text(
                        text = "Masukkan nomor seri (SN) untuk cek apakah unit masih dalam masa garansi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Slate500
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = snInput,
                    onValueChange = onSnInputChange,
                    placeholder = {
                        Text(
                            "Contoh: SN-LNV-82H7...",
                            color = AppColors.Slate400,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = editorFieldColors(containerColor = AppColors.Slate50),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(onSearch = { onCheck() }),
                    trailingIcon = if (snInput.isNotEmpty()) {
                        {
                            IconButton(onClick = onClear) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Bersihkan nomor seri",
                                    tint = AppColors.Slate500
                                )
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("warranty_sn_input")
                )

                Button(
                    onClick = onCheck,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.Blue700,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("warranty_check_button")
                ) {
                    Text("Cek", style = MaterialTheme.typography.labelLarge)
                }
            }

            when (lookupState) {
                WarrantyLookupState.Idle -> Unit
                WarrantyLookupState.InvalidSn -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Slate50,
                        border = BorderStroke(1.dp, AppColors.Slate200)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = AppColors.Slate500,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Masukkan nomor seri (SN) yang valid minimal 3 karakter.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Slate600
                            )
                        }
                    }
                }
                is WarrantyLookupState.NotFound -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Slate50,
                        border = BorderStroke(1.dp, AppColors.Slate200),
                        modifier = Modifier.testTag("warranty_result_not_found")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = AppColors.Slate600,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Nomor seri \"${lookupState.normalizedSn}\" tidak ditemukan di riwayat nota.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Slate700
                            )
                        }
                    }
                }
                is WarrantyLookupState.Active -> {
                    val info = lookupState.result
                    val rec = info.matchedReceipt
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Emerald50,
                        border = BorderStroke(1.dp, AppColors.Emerald200),
                        modifier = Modifier.testTag("warranty_result_active")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = "Masih garansi servis",
                                    tint = AppColors.Emerald700,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "MASIH GARANSI SERVIS",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.5.sp
                                        ),
                                        color = AppColors.Emerald800
                                    )
                                    Text(
                                        text = "Kembali ${info.daysElapsed} hari setelah nota terbit · Sisa ${info.remainingDays} hari",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = AppColors.Emerald700
                                    )
                                }
                            }
                            HorizontalDivider(color = AppColors.Emerald200)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${rec.invoiceNumber} · ${rec.customerName.trim().ifEmpty { "Pelanggan Umum" }}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = AppColors.Slate900
                                )
                                val unitText = rec.device.deviceType.trim().ifEmpty { "Unit Servis" }
                                Text(
                                    text = "$unitText · Terbit: ${ReceiptFormatters.formatDateIndo(rec.date)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.Slate700
                                )
                                Text(
                                    text = "Batas garansi (${ServiceWarrantyChecker.WARRANTY_DAYS} hari): ${ReceiptFormatters.formatDateIndo(info.warrantyUntilDate)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.Emerald800
                                )
                            }
                            OutlinedButton(
                                onClick = { onOpenReceipt(rec) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("warranty_open_receipt_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AppColors.Emerald600),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.Emerald800)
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
                is WarrantyLookupState.Expired -> {
                    val info = lookupState.result
                    val rec = info.matchedReceipt
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Amber50,
                        border = BorderStroke(1.dp, AppColors.Amber200),
                        modifier = Modifier.testTag("warranty_result_expired")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = "Garansi berakhir",
                                    tint = AppColors.Amber700,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "GARANSI SERVIS BERAKHIR",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.5.sp
                                        ),
                                        color = AppColors.Amber900
                                    )
                                    Text(
                                        text = "Sudah ${info.daysElapsed} hari sejak nota terbit (lewat ${info.expiredDaysAgo} hari dari batas ${ServiceWarrantyChecker.WARRANTY_DAYS} hari)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AppColors.Amber700
                                    )
                                }
                            }
                            HorizontalDivider(color = AppColors.Amber200)
                            Text(
                                text = "${rec.invoiceNumber} · ${rec.customerName.trim().ifEmpty { "Pelanggan Umum" }} · ${ReceiptFormatters.formatDateIndo(rec.date)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Slate700
                            )
                            OutlinedButton(
                                onClick = { onOpenReceipt(rec) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("warranty_open_receipt_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AppColors.Amber600),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.Amber900)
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
            }
        }
    }
}

@Composable
private fun HistoryReceiptCard(
    record: ReceiptRecord,
    warrantyInfo: WarrantyCheckResult?,
    isDeleting: Boolean,
    isSendingWa: Boolean,
    onPreview: () -> Unit,
    onEdit: () -> Unit,
    onUpdateProgress: () -> Unit,
    onCheckSnWarranty: (String) -> Unit,
    onOpenWarrantyReceipt: (ReceiptRecord) -> Unit,
    onQuickWhatsApp: () -> Unit,
    onRequestDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit
) {
    val totals = remember(record) { ReceiptFormatters.calculateReceiptTotals(record) }
    val statusStripeColor = when (record.paymentStatus) {
        PaymentStatus.LUNAS -> AppColors.Emerald700
        PaymentStatus.DP -> AppColors.Amber600
        PaymentStatus.BELUM_LUNAS -> AppColors.Red600
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Slate200),
        shadowElevation = 1.dp,
        modifier = Modifier.testTag("history_card_${record.invoiceNumber}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Left Status Accent Stripe
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(statusStripeColor)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = record.customerName.trim().ifEmpty { "Pelanggan Umum" },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = AppColors.Slate900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = record.invoiceNumber,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = AppColors.Blue700
                        )
                        Text(
                            text = "${ReceiptFormatters.formatDateIndo(record.date)} · ${record.items.size} item",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate500
                        )
                        if (record.device.deviceType.trim().isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = AppColors.Slate100
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LaptopMac,
                                        contentDescription = null,
                                        tint = AppColors.Slate600,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = record.device.deviceType.trim(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AppColors.Slate700,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (record.device.serialNumber.trim().isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = AppColors.Blue50,
                                border = BorderStroke(1.dp, AppColors.Blue200),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onCheckSnWarranty(record.device.serialNumber.trim()) }
                            ) {
                                Text(
                                    text = "SN: ${record.device.serialNumber.trim()}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily
                                    ),
                                    color = AppColors.Blue700,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = ReceiptFormatters.formatRupiah(totals.subtotal),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            color = AppColors.Slate900
                        )
                        PaymentStatusBadge(status = record.paymentStatus)
                        ServiceStatusBadge(
                            status = record.serviceStatus,
                            progressPercent = record.progressPercent,
                            compact = true
                        )
                        if (totals.remainingDue > 0L) {
                            Text(
                                text = "Sisa: ${ReceiptFormatters.formatRupiah(totals.remainingDue)}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = AppColors.Red700
                            )
                        } else {
                            Text(
                                text = "Dibayar: ${ReceiptFormatters.formatRupiah(totals.amountPaid)}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = AppColors.Slate500
                            )
                        }
                    }
                }

                if (warrantyInfo != null && warrantyInfo.isActiveWarranty) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AppColors.Emerald50,
                        border = BorderStroke(1.dp, AppColors.Emerald200),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenWarrantyReceipt(warrantyInfo.matchedReceipt) }
                            .testTag("history_warranty_badge_${record.invoiceNumber}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = "Masih garansi servis",
                                tint = AppColors.Emerald700,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Masih Garansi Servis · Kembali ${warrantyInfo.daysElapsed} hari dari ${warrantyInfo.matchedReceipt.invoiceNumber} (sisa ${warrantyInfo.remainingDays} hari)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AppColors.Emerald800,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                HorizontalDivider(color = AppColors.Slate100)

                if (isDeleting) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onConfirmDelete,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Red600,
                                contentColor = Color.White
                            )
                        ) {
                            Text("Ya, Hapus", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = onCancelDelete,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AppColors.Slate200)
                        ) {
                            Text("Batal", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onPreview,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AppColors.Slate200),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = null,
                                tint = AppColors.Blue700,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pratinjau", style = MaterialTheme.typography.labelMedium)
                        }

                        OutlinedButton(
                            onClick = onEdit,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AppColors.Slate200),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                                tint = AppColors.Slate700,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit", style = MaterialTheme.typography.labelMedium)
                        }

                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onUpdateProgress)
                                .testTag("history_progress_${record.invoiceNumber}"),
                            shape = RoundedCornerShape(10.dp),
                            color = AppColors.Blue50,
                            border = BorderStroke(1.dp, AppColors.Blue200)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.TrackChanges,
                                    contentDescription = "Update progres servis",
                                    tint = AppColors.Blue700,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !isSendingWa, onClick = onQuickWhatsApp),
                            shape = RoundedCornerShape(10.dp),
                            color = AppColors.Emerald50,
                            border = BorderStroke(1.dp, AppColors.Emerald200)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Chat,
                                    contentDescription = "Kirim PDF ke WhatsApp",
                                    tint = AppColors.Emerald700,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onRequestDelete),
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, AppColors.Slate200)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Hapus nota",
                                    tint = AppColors.Red600,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
