package com.example.notaservis.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notaservis.data.model.PaymentMethod
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.ReceiptDocumentType
import com.example.notaservis.domain.ReceiptFormatters
import com.example.notaservis.ui.theme.AppColors
import com.example.notaservis.ui.theme.JetBrainsMonoFamily
import com.example.notaservis.util.ReceiptExporter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReceiptPreviewPane(
    receipt: ReceiptRecord,
    store: StoreProfile,
    isSavedInHistory: Boolean,
    onSaveToHistory: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    ownerUid: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var docType by remember { mutableStateOf(ReceiptDocumentType.NOTA) }
    var exportingFormat by remember { mutableStateOf<String?>(null) }
    var sendingWa by remember { mutableStateOf(false) }
    var showWaFormatDialog by remember { mutableStateOf(false) }
    var copiedWa by remember { mutableStateOf(false) }

    LaunchedEffect(copiedWa) {
        if (copiedWa) {
            delay(2000)
            copiedWa = false
        }
    }

    if (showWaFormatDialog) {
        WhatsAppShareFormatDialog(
            invoiceNumber = "${docType.label} ${receipt.invoiceNumber}",
            onDismiss = { showWaFormatDialog = false },
            onSelectJpeg = {
                if (!sendingWa) {
                    scope.launch {
                        sendingWa = true
                        runCatching {
                            ReceiptExporter.shareReceiptJpegViaWhatsApp(
                                context, receipt, store, docType, ownerUid
                            )
                        }.onSuccess { msg ->
                            onNotify(msg)
                        }.onFailure {
                            onNotify("Gagal membuat gambar JPEG untuk dikirim ke WhatsApp.")
                        }
                        sendingWa = false
                    }
                }
            },
            onSelectPdf = {
                if (!sendingWa) {
                    scope.launch {
                        sendingWa = true
                        runCatching {
                            ReceiptExporter.shareReceiptPdfViaWhatsApp(
                                context, receipt, store, docType, ownerUid
                            )
                        }.onSuccess { msg ->
                            onNotify(msg)
                        }.onFailure {
                            onNotify("Gagal membuat file PDF untuk dikirim ke WhatsApp.")
                        }
                        sendingWa = false
                    }
                }
            }
        )
    }

    val totals = remember(receipt) { ReceiptFormatters.calculateReceiptTotals(receipt) }
    val showDevice = remember(receipt.device) { ReceiptFormatters.hasDeviceDetails(receipt.device) }
    val validItems = remember(receipt.items) {
        receipt.items.filter { it.name.isNotBlank() || it.unitPrice > 0L }
    }
    val storeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }

    val containerModifier = if (scrollable) {
        modifier
            .background(AppColors.DeskBackdrop)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    } else {
        modifier
    }

    Column(
        modifier = containerModifier,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Document Mode Switcher (Nota Servis vs Tanda Terima Layanan)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.White,
            border = BorderStroke(1.dp, AppColors.Slate200),
            shadowElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DocumentModeTab(
                    label = "Nota Servis",
                    icon = Icons.Outlined.ReceiptLong,
                    selected = docType == ReceiptDocumentType.NOTA,
                    onClick = { docType = ReceiptDocumentType.NOTA },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("preview_mode_nota_tab")
                )
                DocumentModeTab(
                    label = "Tanda Terima",
                    icon = Icons.Outlined.AssignmentTurnedIn,
                    selected = docType == ReceiptDocumentType.TANDA_TERIMA,
                    onClick = { docType = ReceiptDocumentType.TANDA_TERIMA },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("preview_mode_intake_tab")
                )
            }
        }

        // Action Toolbar Dock
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(1.dp, AppColors.Slate200),
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onSaveToHistory,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("preview_save_history_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Blue700,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSavedInHistory) "Perbarui" else "Simpan Nota",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = { showWaFormatDialog = true },
                        enabled = !sendingWa,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("send_whatsapp_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Emerald700,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Chat,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (sendingWa) "Menyiapkan..." else "Kirim WhatsApp",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SecondaryExportButton(
                        label = if (exportingFormat == "png") "Proses..." else "PNG",
                        icon = Icons.Outlined.Download,
                        enabled = exportingFormat == null,
                        onClick = {
                            scope.launch {
                                exportingFormat = "png"
                                runCatching {
                                    ReceiptExporter.exportReceiptImage(
                                        context, receipt, store, isJpeg = false, docType = docType, ownerUid = ownerUid
                                    )
                                }.onSuccess { msg ->
                                    onNotify(msg)
                                }.onFailure {
                                    onNotify("Gagal mengekspor gambar PNG.")
                                }
                                exportingFormat = null
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_png_button")
                    )

                    SecondaryExportButton(
                        label = if (exportingFormat == "jpg") "Proses..." else "JPG",
                        icon = Icons.Outlined.Image,
                        enabled = exportingFormat == null,
                        onClick = {
                            scope.launch {
                                exportingFormat = "jpg"
                                runCatching {
                                    ReceiptExporter.exportReceiptImage(
                                        context, receipt, store, isJpeg = true, docType = docType, ownerUid = ownerUid
                                    )
                                }.onSuccess { msg ->
                                    onNotify(msg)
                                }.onFailure {
                                    onNotify("Gagal mengekspor gambar JPG.")
                                }
                                exportingFormat = null
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_jpg_button")
                    )

                    SecondaryExportButton(
                        label = if (docType == ReceiptDocumentType.TANDA_TERIMA) "Cetak TT" else "Cetak / PDF",
                        icon = Icons.Outlined.Print,
                        enabled = true,
                        onClick = {
                            ReceiptExporter.printReceiptPdf(context, receipt, store, docType, ownerUid)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("print_pdf_button")
                    )

                    SecondaryExportButton(
                        label = if (copiedWa) "Tersalin" else "Salin Teks",
                        icon = if (copiedWa) Icons.Default.Check else Icons.Outlined.ContentCopy,
                        iconTint = if (copiedWa) AppColors.Emerald700 else AppColors.Slate600,
                        enabled = true,
                        onClick = {
                            ReceiptExporter.copyWhatsAppText(context, receipt, store, docType, ownerUid)
                            copiedWa = true
                            onNotify(
                                if (docType == ReceiptDocumentType.TANDA_TERIMA) {
                                    "Teks tanda terima layanan disalin ke clipboard."
                                } else {
                                    "Teks rincian tagihan disalin ke clipboard."
                                }
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copy_text_button")
                    )
                }
            }
        }

        if (docType == ReceiptDocumentType.TANDA_TERIMA) {
            ServiceIntakeReceiptPaper(
                receipt = receipt,
                store = store,
                ownerUid = ownerUid
            )
        } else {
        // Authentic Official Invoice Paper
        Surface(
            shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
            color = Color.White,
            shadowElevation = 4.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Double accent header bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(AppColors.Blue700)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(AppColors.Sky400)
                )

                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Store & Invoice Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            if (!store.logoPath.isNullOrBlank()) {
                                StoreLogoBox(
                                    logoPath = store.logoPath,
                                    storeName = storeName,
                                    size = 48.dp
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = storeName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AppColors.Slate900
                                )
                                if (store.tagline.trim().isNotEmpty()) {
                                    Text(
                                        text = store.tagline.trim(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AppColors.Blue700
                                    )
                                }
                                if (store.address.trim().isNotEmpty()) {
                                    Text(
                                        text = store.address.trim(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AppColors.Slate600
                                    )
                                }
                                if (store.whatsapp.trim().isNotEmpty()) {
                                    Text(
                                        text = "WA: ${store.whatsapp.trim()}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        color = AppColors.Slate700
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "NOTA SERVIS & PENJUALAN",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    letterSpacing = 0.6.sp
                                ),
                                color = AppColors.Blue700
                            )
                            Text(
                                text = receipt.invoiceNumber.ifBlank { "INV-DRAFT" },
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.Bold
                                ),
                                color = AppColors.Slate900
                            )
                            Text(
                                text = ReceiptFormatters.formatDateIndo(receipt.date),
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Slate600
                            )
                            PaymentStatusBadge(status = receipt.paymentStatus)
                        }
                    }

                    DashedReceiptDivider()

                    // Customer Info Box
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AppColors.Slate50,
                        border = BorderStroke(1.dp, AppColors.Slate200)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "PELANGGAN",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = AppColors.Slate500
                                )
                                Text(
                                    text = receipt.customerName.trim().ifEmpty { "Pelanggan Umum" },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = AppColors.Slate900
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "NO. HP / WHATSAPP",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = AppColors.Slate500
                                )
                                Text(
                                    text = receipt.customerPhone.trim().ifEmpty { "-" },
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = AppColors.Slate900
                                )
                            }
                        }
                    }

                    // Device Details Box
                    if (showDevice) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AppColors.Slate50,
                            border = BorderStroke(1.dp, AppColors.Slate200)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "DETAIL PERANGKAT SERVIS",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = AppColors.Slate500
                                )
                                if (receipt.device.deviceType.trim().isNotEmpty()) {
                                    DeviceDetailRow("Tipe Laptop / PC", receipt.device.deviceType.trim())
                                }
                                if (receipt.device.serialNumber.trim().isNotEmpty()) {
                                    DeviceDetailRow("Nomor Seri (SN)", receipt.device.serialNumber.trim(), monospace = true)
                                }
                                if (receipt.device.complaint.trim().isNotEmpty()) {
                                    DeviceDetailRow("Keluhan Awal", receipt.device.complaint.trim())
                                }
                                if (receipt.device.accessories.trim().isNotEmpty()) {
                                    DeviceDetailRow("Kelengkapan", receipt.device.accessories.trim())
                                }
                            }
                        }
                    }

                    // Itemized List
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, AppColors.Slate200, RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AppColors.Slate900)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "ITEM / JASA",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                            Text(
                                text = "SUBTOTAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }

                        if (validItems.isEmpty()) {
                            Text(
                                text = "Belum ada item jasa atau sparepart yang diisi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Slate500,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp)
                            )
                        } else {
                            validItems.forEachIndexed { idx, item ->
                                if (idx > 0) {
                                    HorizontalDivider(color = AppColors.Slate200)
                                }
                                val sub = item.qty.coerceAtLeast(0).toLong() * item.unitPrice.coerceAtLeast(0L)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (idx % 2 == 1) AppColors.Slate50 else Color.White)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${(idx + 1).toString().padStart(2, '0')}. ${item.name.trim().ifEmpty { "Item Tanpa Nama" }}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = AppColors.Slate900
                                        )
                                        Text(
                                            text = "${item.category.label} · ${item.qty} × ${ReceiptFormatters.formatRupiah(item.unitPrice)}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = AppColors.Slate500
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = ReceiptFormatters.formatRupiah(sub),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontFeatureSettings = "tnum",
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = AppColors.Slate900
                                    )
                                }
                            }
                        }
                    }

                    // Payment Summary Box
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AppColors.Slate50,
                        border = BorderStroke(1.dp, AppColors.Slate200)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Total Tagihan",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppColors.Slate600
                                )
                                Text(
                                    text = ReceiptFormatters.formatRupiah(totals.subtotal),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = AppColors.Slate900
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Dibayar / DP",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppColors.Slate600
                                )
                                Text(
                                    text = ReceiptFormatters.formatRupiah(totals.amountPaid),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = AppColors.Slate800
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Metode Pembayaran",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AppColors.Slate600
                                )
                                Text(
                                    text = receipt.paymentMethod.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = AppColors.Slate800
                                )
                            }
                            HorizontalDivider(color = AppColors.Slate200)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val isDue = totals.remainingDue > 0L
                                Text(
                                    text = if (isDue) "Sisa Bayar" else "Kembalian",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isDue) AppColors.Red700 else AppColors.Emerald700
                                )
                                Text(
                                    text = if (isDue) {
                                        ReceiptFormatters.formatRupiah(totals.remainingDue)
                                    } else {
                                        ReceiptFormatters.formatRupiah(totals.changeDue)
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontFeatureSettings = "tnum",
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (isDue) AppColors.Red700 else AppColors.Emerald700
                                )
                            }
                        }
                    }

                    // Store Bank Account Box (Auto-shown when Transfer is selected)
                    if (receipt.paymentMethod == PaymentMethod.TRANSFER) {
                        val hasBank = store.hasBankAccount()
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (hasBank) AppColors.Blue50 else AppColors.Amber50,
                            border = BorderStroke(1.dp, if (hasBank) AppColors.Blue200 else AppColors.Amber200),
                            modifier = Modifier.testTag("preview_bank_transfer_box")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalance,
                                    contentDescription = null,
                                    tint = if (hasBank) AppColors.Blue700 else AppColors.Amber700,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(18.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "REKENING TRANSFER TOKO",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = if (hasBank) AppColors.Blue700 else AppColors.Amber900
                                    )
                                    if (hasBank) {
                                        val bankLine = listOfNotNull(
                                            store.bankName.trim().takeIf { it.isNotEmpty() },
                                            store.bankAccountNumber.trim().takeIf { it.isNotEmpty() }
                                        ).joinToString(" · ")
                                        if (bankLine.isNotEmpty()) {
                                            Text(
                                                text = bankLine,
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontFeatureSettings = "tnum",
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = AppColors.Slate900
                                            )
                                        }
                                        if (store.bankAccountHolder.trim().isNotEmpty()) {
                                            Text(
                                                text = "a.n. ${store.bankAccountHolder.trim()}",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = AppColors.Slate700
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "Rekening toko belum diisi di Pengaturan Toko.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AppColors.Amber900
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Digital Signature QR Card
                    DigitalSignatureCard(
                        store = store,
                        invoiceNumber = receipt.invoiceNumber
                    )

                    // Optional Notes
                    if (receipt.notes.trim().isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AppColors.Amber50,
                            border = BorderStroke(1.dp, AppColors.Amber200)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "CATATAN TRANSAKSI",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = AppColors.Amber900
                                )
                                Text(
                                    text = receipt.notes.trim(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.Amber900
                                )
                            }
                        }
                    }

                    // Warranty Footer
                    if (store.warrantyNote.trim().isNotEmpty()) {
                        DashedReceiptDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "SYARAT & KETENTUAN GARANSI",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = AppColors.Slate700
                            )
                            Text(
                                text = store.warrantyNote.trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Slate500
                            )
                        }
                    }
                }

                // Authentic paper sawtooth bottom edge
                SawtoothReceiptEdge(
                    paperColor = Color.White,
                    backdropColor = AppColors.DeskBackdrop
                )
            }
        }
        }
    }
}

@Composable
private fun DocumentModeTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) AppColors.Blue700 else Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else AppColors.Slate600,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else AppColors.Slate700,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SecondaryExportButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = AppColors.Slate600
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, AppColors.Slate200),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = AppColors.Slate50,
            contentColor = AppColors.Slate800
        ),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DeviceDetailRow(
    label: String,
    value: String,
    monospace: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.Slate500
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = if (monospace) JetBrainsMonoFamily else MaterialTheme.typography.bodyMedium.fontFamily,
                fontWeight = FontWeight.Medium
            ),
            color = AppColors.Slate900
        )
    }
}
