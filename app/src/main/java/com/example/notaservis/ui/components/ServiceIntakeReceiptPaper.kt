package com.example.notaservis.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.ReceiptFormatters
import com.example.notaservis.domain.ServiceTrackingUtils
import com.example.notaservis.ui.theme.AppColors
import com.example.notaservis.ui.theme.JetBrainsMonoFamily
import com.example.notaservis.util.QrCodeGenerator
import com.example.notaservis.util.ReceiptExporter

@Composable
fun ServiceIntakeReceiptPaper(
    receipt: ReceiptRecord,
    store: StoreProfile,
    ownerUid: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val storeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }
    val trackingUrl = remember(store.githubRepo, ownerUid, receipt.customerPhone) {
        ServiceTrackingUtils.buildTrackingUrl(store, ownerUid, receipt.customerPhone)
    }
    val qrBitmap: Bitmap? = remember(trackingUrl) {
        QrCodeGenerator.generateQrBitmap(trackingUrl, sizePx = 240)
    }
    val hasPhone = ServiceTrackingUtils.normalizeWhatsAppNumber(receipt.customerPhone).isNotEmpty()
    val extraNote = receipt.technicianNote.trim().ifEmpty { receipt.notes.trim() }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("intake_receipt_paper"),
        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
        color = Color.White,
        shadowElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Double header accent bar (Slate + Blue to visually distinguish Intake Slip)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(AppColors.Slate900)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(AppColors.Blue700)
            )

            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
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
                            text = "TANDA TERIMA LAYANAN",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.6.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = AppColors.Blue700,
                            textAlign = TextAlign.End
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
                            text = "Masuk: ${ReceiptFormatters.formatDateIndo(receipt.date)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate600
                        )
                        ServiceStatusBadge(
                            status = receipt.serviceStatus,
                            progressPercent = receipt.progressPercent,
                            compact = true
                        )
                    }
                }

                DashedReceiptDivider()

                // Customer Box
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
                                text = "NAMA PELANGGAN",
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

                // Unit & Complaint Details Table-style Box
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, AppColors.Slate200)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AppColors.Slate900)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "DETAIL UNIT DITERIMA",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                            Text(
                                text = "KONDISI AWAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = AppColors.Sky400
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IntakeDetailRow(
                                label = "Tipe / Merk Unit",
                                value = receipt.device.deviceType.trim().ifEmpty { "-" },
                                bold = true
                            )
                            HorizontalDivider(color = AppColors.Slate100)
                            IntakeDetailRow(
                                label = "Nomor Seri (SN)",
                                value = receipt.device.serialNumber.trim().ifEmpty { "-" },
                                monospace = true
                            )
                            HorizontalDivider(color = AppColors.Slate100)
                            IntakeDetailRow(
                                label = "Keluhan / Kerusakan",
                                value = receipt.device.complaint.trim().ifEmpty { "-" }
                            )
                            HorizontalDivider(color = AppColors.Slate100)
                            IntakeDetailRow(
                                label = "Kelengkapan",
                                value = receipt.device.accessories.trim().ifEmpty { "Unit saja" }
                            )
                            HorizontalDivider(color = AppColors.Slate100)
                            IntakeDetailRow(
                                label = "Estimasi Selesai",
                                value = receipt.estimatedFinish.trim().ifEmpty { "Setelah pengecekan teknisi" }
                            )
                        }
                    }
                }

                // Cost / DP note (no forced pricing table!)
                if (receipt.amountPaid > 0L) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AppColors.Emerald50,
                        border = BorderStroke(1.dp, AppColors.Emerald200)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "UANG MUKA / DP DITERIMA",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = AppColors.Emerald700
                                )
                                Text(
                                    text = "Metode: ${receipt.paymentMethod.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.Emerald800
                                )
                            }
                            Text(
                                text = ReceiptFormatters.formatRupiah(receipt.amountPaid),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = AppColors.Emerald800
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AppColors.Blue50,
                        border = BorderStroke(1.dp, AppColors.Blue200)
                    ) {
                        Text(
                            text = "Biaya perbaikan / penggantian sparepart akan dikonfirmasi terlebih dahulu kepada pelanggan setelah proses pengecekan selesai.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Blue900,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Optional note
                if (extraNote.isNotEmpty()) {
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
                                text = "CATATAN PENERIMAAN",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = AppColors.Amber900
                            )
                            Text(
                                text = extraNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Amber900
                            )
                        }
                    }
                }

                // QR Tracking Card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { ReceiptExporter.openWhatsAppUrl(context, trackingUrl) },
                    shape = RoundedCornerShape(10.dp),
                    color = AppColors.Slate50,
                    border = BorderStroke(1.dp, AppColors.Slate200)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .border(1.dp, AppColors.Slate200, RoundedCornerShape(8.dp))
                                .padding(5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "QR Pantau Progres Servis",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.QrCode2,
                                    contentDescription = "QR Pantau Progres",
                                    tint = AppColors.Slate400,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "PANTAU PROGRES SERVIS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    letterSpacing = 0.6.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = AppColors.Blue700
                            )
                            Text(
                                text = if (hasPhone) {
                                    "Scan QR untuk cek status unit secara realtime"
                                } else {
                                    "Scan QR lalu masukkan No. WA untuk cek status"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = AppColors.Slate900
                            )
                            Text(
                                text = trackingUrl,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = AppColors.Slate500,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Dual Handover Signature Block
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    SignatureColumn(
                        title = "Yang Menyerahkan,",
                        name = receipt.customerName.trim().ifEmpty { "Pelanggan" },
                        modifier = Modifier.weight(1f)
                    )
                    SignatureColumn(
                        title = "Penerima / Teknisi,",
                        name = storeName,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Intake / Warranty Terms Footer
                if (store.warrantyNote.trim().isNotEmpty()) {
                    DashedReceiptDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "SYARAT & KETENTUAN PENERIMAAN",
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

            SawtoothReceiptEdge(
                paperColor = Color.White,
                backdropColor = AppColors.DeskBackdrop
            )
        }
    }
}

@Composable
private fun IntakeDetailRow(
    label: String,
    value: String,
    bold: Boolean = false,
    monospace: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = AppColors.Slate500
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = if (monospace) JetBrainsMonoFamily else MaterialTheme.typography.bodyMedium.fontFamily,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
            ),
            color = AppColors.Slate900
        )
    }
}

@Composable
private fun SignatureColumn(
    title: String,
    name: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(AppColors.Slate50)
            .border(1.dp, AppColors.Slate200, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = AppColors.Slate600,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(34.dp))
        HorizontalDivider(color = AppColors.Slate400)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = AppColors.Slate900,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
