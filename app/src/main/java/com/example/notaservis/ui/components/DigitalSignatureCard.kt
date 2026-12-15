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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.outlined.LaptopMac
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.ReceiptFormatters
import com.example.notaservis.ui.theme.AppColors
import com.example.notaservis.ui.theme.JetBrainsMonoFamily
import com.example.notaservis.util.LogoStorage
import com.example.notaservis.util.QrCodeGenerator
import com.example.notaservis.util.ReceiptExporter

@Composable
fun StoreLogoBox(
    logoPath: String?,
    storeName: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val logoBitmap = remember(logoPath) { LogoStorage.loadLogoBitmap(logoPath) }

    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Slate200)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            if (logoBitmap != null) {
                Image(
                    bitmap = logoBitmap.asImageBitmap(),
                    contentDescription = storeName,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(7.dp))
                        .background(AppColors.Blue700),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LaptopMac,
                        contentDescription = storeName,
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.56f)
                    )
                }
            }
        }
    }
}

@Composable
fun DigitalSignatureCard(
    store: StoreProfile,
    invoiceNumber: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val waUrl = remember(store.whatsapp, invoiceNumber) {
        ReceiptFormatters.buildStoreConfirmWhatsAppUrl(store, invoiceNumber)
    }
    val qrBitmap: Bitmap? = remember(waUrl) {
        QrCodeGenerator.generateQrBitmap(waUrl, sizePx = 240)
    }
    val storeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("digital_signature_qr_card")
            .clip(RoundedCornerShape(10.dp))
            .clickable {
                ReceiptExporter.openWhatsAppUrl(context, waUrl)
            },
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
                    .size(84.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .border(1.dp, AppColors.Slate200, RoundedCornerShape(8.dp))
                    .padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                if (qrBitmap != null) {
                    Image(
                        bitmap = qrBitmap.asImageBitmap(),
                        contentDescription = "QR Tanda Tangan Digital $invoiceNumber",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.QrCode2,
                        contentDescription = "QR Tanda Tangan Digital",
                        tint = AppColors.Slate400,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "TANDA TANGAN DIGITAL",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp
                    ),
                    color = AppColors.Blue700,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = storeName,
                    style = MaterialTheme.typography.titleSmall,
                    color = AppColors.Slate900,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Scan QR / ketuk untuk konfirmasi invoice via WhatsApp",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Slate600
                )
                if (store.whatsapp.trim().isNotEmpty()) {
                    Spacer(modifier = Modifier.size(2.dp))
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
    }
}
