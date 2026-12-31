package com.example.notaservis.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.notaservis.R
import com.example.notaservis.data.model.PaymentMethod
import com.example.notaservis.data.model.PaymentStatus
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.ServiceStatus
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.ReceiptDocumentType
import com.example.notaservis.domain.ReceiptFormatters
import com.example.notaservis.domain.ServiceTrackingUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ReceiptExporter {

    private fun wrapText(paint: Paint, text: String, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val lines = mutableListOf<String>()
        val paragraphs = text.split("\n")

        for (para in paragraphs) {
            val trimmed = para.trim()
            if (trimmed.isEmpty()) {
                lines.add("")
                continue
            }
            val words = trimmed.split(Regex("\\s+"))
            var currentLine = ""
            for (word in words) {
                val testLine = if (currentLine.isEmpty()) word else "$currentLine $word"
                if (paint.measureText(testLine) <= maxWidth) {
                    currentLine = testLine
                } else {
                    if (currentLine.isNotEmpty()) lines.add(currentLine)
                    if (paint.measureText(word) > maxWidth) {
                        var chunk = ""
                        for (ch in word) {
                            if (paint.measureText(chunk + ch) <= maxWidth) {
                                chunk += ch
                            } else {
                                if (chunk.isNotEmpty()) lines.add(chunk)
                                chunk = ch.toString()
                            }
                        }
                        currentLine = chunk
                    } else {
                        currentLine = word
                    }
                }
            }
            if (currentLine.isNotEmpty()) lines.add(currentLine)
        }
        return lines
    }

    private data class MeasuredDeviceEntry(
        val label: String,
        val lines: List<String>
    )

    private data class MeasuredItem(
        val nameLines: List<String>,
        val category: String,
        val qty: Int,
        val unitPrice: Long,
        val subtotal: Long,
        val rowHeight: Float
    )

    fun renderReceiptBitmap(
        context: Context,
        receipt: ReceiptRecord,
        store: StoreProfile
    ): Bitmap {
        val sansRegular = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF
        val sansBold = Typeface.create(sansRegular, Typeface.BOLD)
        val monoRegular = ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
        val monoBold = Typeface.create(monoRegular, Typeface.BOLD)

        val waConfirmUrl = ReceiptFormatters.buildStoreConfirmWhatsAppUrl(store, receipt.invoiceNumber)
        val qrBitmap = QrCodeGenerator.generateQrBitmap(waConfirmUrl, sizePx = 260)
        val logoBitmap = LogoStorage.loadLogoBitmap(store.logoPath)

        val logoBoxSize = 60f
        val logoGap = 16f
        val hasLogo = logoBitmap != null

        val width = 840f
        val padX = 48f
        val contentWidth = width - padX * 2f
        val totals = ReceiptFormatters.calculateReceiptTotals(receipt)
        val validItems = receipt.items.filter { it.name.isNotBlank() || it.unitPrice > 0L }
        val showDevice = ReceiptFormatters.hasDeviceDetails(receipt.device)

        val measurePaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        val headerTextX = if (hasLogo) padX + logoBoxSize + logoGap else padX
        val headerTextMaxW = if (hasLogo) 430f - (logoBoxSize + logoGap) else 430f

        var y = 44f
        val storeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }

        measurePaint.typeface = sansBold
        measurePaint.textSize = 26f
        val storeNameLines = wrapText(measurePaint, storeName, headerTextMaxW)
        y += storeNameLines.size * 32f

        measurePaint.typeface = sansBold
        measurePaint.textSize = 13f
        val taglineLines = if (store.tagline.trim().isNotEmpty()) {
            wrapText(measurePaint, store.tagline.trim(), headerTextMaxW)
        } else {
            emptyList()
        }
        y += taglineLines.size * 18f

        measurePaint.typeface = sansRegular
        measurePaint.textSize = 14f
        val addrLines = if (store.address.trim().isNotEmpty()) {
            wrapText(measurePaint, store.address.trim(), headerTextMaxW)
        } else {
            emptyList()
        }
        y += addrLines.size * 20f
        if (store.whatsapp.trim().isNotEmpty()) y += 22f
        if (hasLogo) y = max(y, 44f + logoBoxSize)
        y = max(y, 132f)
        y += 24f

        // Customer metadata
        y += 88f + 20f

        val deviceEntries = mutableListOf<MeasuredDeviceEntry>()
        if (showDevice) {
            measurePaint.typeface = sansRegular
            measurePaint.textSize = 13f
            val rawEntries = listOf(
                "Tipe Perangkat" to receipt.device.deviceType.trim(),
                "Nomor Seri (SN)" to receipt.device.serialNumber.trim(),
                "Keluhan Awal" to receipt.device.complaint.trim(),
                "Kelengkapan" to receipt.device.accessories.trim()
            ).filter { it.second.isNotEmpty() }

            var devBoxH = 38f
            for ((label, value) in rawEntries) {
                val wrapped = wrapText(measurePaint, value, contentWidth - 180f)
                deviceEntries.add(MeasuredDeviceEntry(label, wrapped))
                devBoxH += max(22f, wrapped.size * 19f + 4f)
            }
            devBoxH += 12f
            y += devBoxH + 20f
        }

        // Table header
        y += 40f

        val measuredItems = mutableListOf<MeasuredItem>()
        if (validItems.isEmpty()) {
            y += 56f
        } else {
            for (item in validItems) {
                measurePaint.typeface = sansBold
                measurePaint.textSize = 14f
                val nameLines = wrapText(measurePaint, item.name.trim().ifEmpty { "Item / Jasa" }, 310f)
                val rowHeight = max(52f, nameLines.size * 20f + 26f)
                val sub = item.qty.coerceAtLeast(0).toLong() * item.unitPrice.coerceAtLeast(0L)
                measuredItems.add(
                    MeasuredItem(
                        nameLines = nameLines,
                        category = item.category.label,
                        qty = item.qty,
                        unitPrice = item.unitPrice,
                        subtotal = sub,
                        rowHeight = rowHeight
                    )
                )
                y += rowHeight
            }
        }

        y += 20f + 162f

        val bankLines = mutableListOf<String>()
        if (receipt.paymentMethod == PaymentMethod.TRANSFER && store.hasBankAccount()) {
            val mainLine = listOfNotNull(
                store.bankName.trim().takeIf { it.isNotEmpty() },
                store.bankAccountNumber.trim().takeIf { it.isNotEmpty() }
            ).joinToString(" · ")
            if (mainLine.isNotEmpty()) {
                measurePaint.typeface = monoBold
                measurePaint.textSize = 14f
                bankLines.addAll(wrapText(measurePaint, mainLine, contentWidth - 36f))
            }
            if (store.bankAccountHolder.trim().isNotEmpty()) {
                measurePaint.typeface = sansRegular
                measurePaint.textSize = 13f
                bankLines.addAll(wrapText(measurePaint, "a.n. ${store.bankAccountHolder.trim()}", contentWidth - 36f))
            }
            if (bankLines.isNotEmpty()) {
                y += bankLines.size * 20f + 46f + 18f
            }
        }

        measurePaint.typeface = sansRegular
        measurePaint.textSize = 13f
        val noteLines = if (receipt.notes.trim().isNotEmpty()) {
            wrapText(measurePaint, receipt.notes.trim(), contentWidth - 32f)
        } else emptyList()
        if (noteLines.isNotEmpty()) {
            y += noteLines.size * 19f + 44f
        }

        measurePaint.textSize = 12f
        val warrantyLines = if (store.warrantyNote.trim().isNotEmpty()) {
            wrapText(measurePaint, store.warrantyNote.trim(), contentWidth)
        } else emptyList()
        if (warrantyLines.isNotEmpty()) {
            y += warrantyLines.size * 18f + 36f
        }
        y += 48f

        val totalHeight = max(620f, y)
        val scale = 2f
        val bitmap = Bitmap.createBitmap(
            (width * scale).roundToInt(),
            (totalHeight * scale).roundToInt(),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

        // Background
        fillPaint.color = Color.WHITE
        canvas.drawRect(0f, 0f, width, totalHeight, fillPaint)

        // Top cobalt rule
        fillPaint.color = Color.rgb(29, 78, 216) // #1D4ED8
        canvas.drawRect(0f, 0f, width, 6f, fillPaint)

        // Store Logo
        if (logoBitmap != null) {
            val logoX = padX
            val logoY = 26f
            val logoRect = RectF(logoX, logoY, logoX + logoBoxSize, logoY + logoBoxSize)
            fillPaint.color = Color.WHITE
            canvas.drawRoundRect(logoRect, 10f, 10f, fillPaint)
            strokePaint.color = Color.rgb(226, 232, 240)
            canvas.drawRoundRect(logoRect, 10f, 10f, strokePaint)

            val innerPad = 4f
            val avail = logoBoxSize - innerPad * 2f
            val ratio = min(avail / logoBitmap.width, avail / logoBitmap.height)
            val drawW = logoBitmap.width * ratio
            val drawH = logoBitmap.height * ratio
            val dx = logoX + (logoBoxSize - drawW) / 2f
            val dy = logoY + (logoBoxSize - drawH) / 2f
            canvas.drawBitmap(
                logoBitmap,
                Rect(0, 0, logoBitmap.width, logoBitmap.height),
                RectF(dx, dy, dx + drawW, dy + drawH),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            logoBitmap.recycle()
        }

        // Store Text
        var headerY = 44f
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.rgb(15, 23, 42)
        textPaint.typeface = sansBold
        textPaint.textSize = 26f
        for (line in storeNameLines) {
            canvas.drawText(line, headerTextX, headerY, textPaint)
            headerY += 32f
        }

        if (taglineLines.isNotEmpty()) {
            textPaint.color = Color.rgb(29, 78, 216)
            textPaint.typeface = sansBold
            textPaint.textSize = 13f
            for (line in taglineLines) {
                canvas.drawText(line, headerTextX, headerY - 4f, textPaint)
                headerY += 18f
            }
        }

        textPaint.color = Color.rgb(71, 85, 105)
        textPaint.typeface = sansRegular
        textPaint.textSize = 14f
        for (line in addrLines) {
            canvas.drawText(line, headerTextX, headerY, textPaint)
            headerY += 20f
        }

        if (store.whatsapp.trim().isNotEmpty()) {
            textPaint.color = Color.rgb(51, 65, 85)
            textPaint.typeface = sansRegular
            textPaint.textSize = 14f
            canvas.drawText("WhatsApp: ${store.whatsapp.trim()}", headerTextX, headerY + 2f, textPaint)
            headerY += 22f
        }

        // Right Header: Invoice
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.color = Color.rgb(29, 78, 216)
        textPaint.typeface = sansBold
        textPaint.textSize = 12f
        canvas.drawText("NOTA RESMI SERVIS & PENJUALAN", width - padX, 42f, textPaint)

        textPaint.color = Color.rgb(15, 23, 42)
        textPaint.typeface = monoBold
        textPaint.textSize = 20f
        canvas.drawText(receipt.invoiceNumber.ifBlank { "INV-DRAFT" }, width - padX, 68f, textPaint)

        textPaint.color = Color.rgb(71, 85, 105)
        textPaint.typeface = sansRegular
        textPaint.textSize = 13f
        canvas.drawText(ReceiptFormatters.formatDateIndo(receipt.date), width - padX, 90f, textPaint)

        // Status Pill
        val (stBg, stBorder, stText) = when (receipt.paymentStatus) {
            PaymentStatus.LUNAS -> Triple(Color.rgb(236, 253, 245), Color.rgb(167, 243, 208), Color.rgb(21, 128, 61))
            PaymentStatus.DP -> Triple(Color.rgb(255, 251, 235), Color.rgb(253, 230, 138), Color.rgb(180, 83, 9))
            PaymentStatus.BELUM_LUNAS -> Triple(Color.rgb(254, 242, 242), Color.rgb(254, 202, 202), Color.rgb(185, 28, 28))
        }
        val statusLabel = receipt.paymentStatus.label.uppercase()
        textPaint.typeface = sansBold
        textPaint.textSize = 12f
        val stWidth = textPaint.measureText(statusLabel) + 24f
        val badgeRect = RectF(width - padX - stWidth, 102f, width - padX, 128f)
        fillPaint.color = stBg
        canvas.drawRoundRect(badgeRect, 6f, 6f, fillPaint)
        strokePaint.color = stBorder
        canvas.drawRoundRect(badgeRect, 6f, 6f, strokePaint)

        textPaint.color = stText
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(statusLabel, width - padX - stWidth / 2f, 119f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        // Divider
        var curY = max(headerY, 132f) + 16f
        strokePaint.color = Color.rgb(226, 232, 240)
        canvas.drawLine(padX, curY, width - padX, curY, strokePaint)
        curY += 24f

        // Customer Box
        val custRect = RectF(padX, curY, padX + contentWidth, curY + 72f)
        fillPaint.color = Color.rgb(248, 250, 252)
        canvas.drawRoundRect(custRect, 10f, 10f, fillPaint)
        strokePaint.color = Color.rgb(226, 232, 240)
        canvas.drawRoundRect(custRect, 10f, 10f, strokePaint)

        textPaint.color = Color.rgb(100, 116, 139)
        textPaint.typeface = sansBold
        textPaint.textSize = 11f
        canvas.drawText("PELANGGAN", padX + 18f, curY + 24f, textPaint)
        canvas.drawText("NOMOR HP / WHATSAPP", padX + contentWidth / 2f + 12f, curY + 24f, textPaint)

        textPaint.color = Color.rgb(15, 23, 42)
        textPaint.typeface = sansBold
        textPaint.textSize = 16f
        canvas.drawText(receipt.customerName.trim().ifEmpty { "Pelanggan Umum" }, padX + 18f, curY + 50f, textPaint)

        textPaint.typeface = monoRegular
        textPaint.textSize = 15f
        canvas.drawText(receipt.customerPhone.trim().ifEmpty { "-" }, padX + contentWidth / 2f + 12f, curY + 50f, textPaint)

        curY += 92f

        // Device Details Box
        if (showDevice && deviceEntries.isNotEmpty()) {
            var devHeight = 38f
            for (entry in deviceEntries) {
                devHeight += max(22f, entry.lines.size * 19f + 4f)
            }
            devHeight += 12f

            val devRect = RectF(padX, curY, padX + contentWidth, curY + devHeight)
            fillPaint.color = Color.rgb(248, 250, 252)
            canvas.drawRoundRect(devRect, 10f, 10f, fillPaint)
            strokePaint.color = Color.rgb(226, 232, 240)
            canvas.drawRoundRect(devRect, 10f, 10f, strokePaint)

            textPaint.color = Color.rgb(100, 116, 139)
            textPaint.typeface = sansBold
            textPaint.textSize = 11f
            canvas.drawText("DETAIL PERANGKAT SERVIS", padX + 18f, curY + 24f, textPaint)

            var dy = curY + 46f
            for (entry in deviceEntries) {
                textPaint.color = Color.rgb(100, 116, 139)
                textPaint.typeface = sansRegular
                textPaint.textSize = 13f
                canvas.drawText(entry.label, padX + 18f, dy, textPaint)

                textPaint.color = Color.rgb(15, 23, 42)
                var lineY = dy
                for (line in entry.lines) {
                    canvas.drawText(line, padX + 172f, lineY, textPaint)
                    lineY += 19f
                }
                dy += max(22f, entry.lines.size * 19f + 4f)
            }
            curY += devHeight + 20f
        }

        // Table Header
        val tblHeaderRect = RectF(padX, curY, padX + contentWidth, curY + 38f)
        fillPaint.color = Color.rgb(15, 23, 42)
        canvas.drawRoundRect(tblHeaderRect, 8f, 8f, fillPaint)

        val colNoX = padX + 16f
        val colNameX = padX + 50f
        val colQtyX = padX + 440f
        val colPriceX = padX + 580f
        val colSubX = width - padX - 16f

        textPaint.color = Color.WHITE
        textPaint.typeface = sansBold
        textPaint.textSize = 12f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("NO", colNoX, curY + 23f, textPaint)
        canvas.drawText("DESKRIPSI ITEM / JASA", colNameX, curY + 23f, textPaint)

        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("QTY", colQtyX, curY + 23f, textPaint)
        canvas.drawText("HARGA SATUAN", colPriceX, curY + 23f, textPaint)
        canvas.drawText("SUBTOTAL", colSubX, curY + 23f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        curY += 42f

        // Table Rows
        if (measuredItems.isEmpty()) {
            textPaint.color = Color.rgb(100, 116, 139)
            textPaint.typeface = sansRegular
            textPaint.textSize = 14f
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("Belum ada item atau jasa yang ditambahkan.", width / 2f, curY + 32f, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
            curY += 56f
        } else {
            measuredItems.forEachIndexed { idx, item ->
                if (idx % 2 == 1) {
                    fillPaint.color = Color.rgb(248, 250, 252)
                    canvas.drawRect(padX, curY, padX + contentWidth, curY + item.rowHeight, fillPaint)
                }

                textPaint.color = Color.rgb(100, 116, 139)
                textPaint.typeface = monoRegular
                textPaint.textSize = 13f
                canvas.drawText((idx + 1).toString().padStart(2, '0'), colNoX, curY + 22f, textPaint)

                textPaint.color = Color.rgb(15, 23, 42)
                textPaint.typeface = sansBold
                textPaint.textSize = 14f
                var ny = curY + 22f
                for (line in item.nameLines) {
                    canvas.drawText(line, colNameX, ny, textPaint)
                    ny += 20f
                }

                textPaint.color = Color.rgb(100, 116, 139)
                textPaint.typeface = sansRegular
                textPaint.textSize = 12f
                canvas.drawText(item.category, colNameX, ny - 2f, textPaint)

                textPaint.textAlign = Paint.Align.RIGHT
                textPaint.color = Color.rgb(15, 23, 42)
                textPaint.typeface = monoRegular
                textPaint.textSize = 13f
                canvas.drawText(item.qty.toString(), colQtyX, curY + 22f, textPaint)
                canvas.drawText(ReceiptFormatters.formatRupiah(item.unitPrice), colPriceX, curY + 22f, textPaint)

                textPaint.typeface = monoBold
                canvas.drawText(ReceiptFormatters.formatRupiah(item.subtotal), colSubX, curY + 22f, textPaint)
                textPaint.textAlign = Paint.Align.LEFT

                strokePaint.color = Color.rgb(226, 232, 240)
                canvas.drawLine(padX, curY + item.rowHeight, width - padX, curY + item.rowHeight, strokePaint)
                curY += item.rowHeight
            }
        }

        curY += 20f

        // Totals Box on right
        val summaryWidth = 360f
        val summaryX = width - padX - summaryWidth
        val summaryHeight = 146f
        val summaryRect = RectF(summaryX, curY, summaryX + summaryWidth, curY + summaryHeight)
        fillPaint.color = Color.rgb(248, 250, 252)
        canvas.drawRoundRect(summaryRect, 10f, 10f, fillPaint)
        strokePaint.color = Color.rgb(226, 232, 240)
        canvas.drawRoundRect(summaryRect, 10f, 10f, strokePaint)

        var sy = curY + 26f
        textPaint.color = Color.rgb(71, 85, 105)
        textPaint.typeface = sansRegular
        textPaint.textSize = 14f
        canvas.drawText("Total Tagihan", summaryX + 18f, sy, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.color = Color.rgb(15, 23, 42)
        textPaint.typeface = monoBold
        textPaint.textSize = 15f
        canvas.drawText(ReceiptFormatters.formatRupiah(totals.subtotal), summaryX + summaryWidth - 18f, sy, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        sy += 24f
        textPaint.color = Color.rgb(71, 85, 105)
        textPaint.typeface = sansRegular
        textPaint.textSize = 14f
        canvas.drawText("Dibayar / DP", summaryX + 18f, sy, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.color = Color.rgb(15, 23, 42)
        textPaint.typeface = monoBold
        textPaint.textSize = 14f
        canvas.drawText(ReceiptFormatters.formatRupiah(totals.amountPaid), summaryX + summaryWidth - 18f, sy, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        sy += 24f
        textPaint.color = Color.rgb(71, 85, 105)
        textPaint.typeface = sansRegular
        textPaint.textSize = 14f
        canvas.drawText("Metode Bayar", summaryX + 18f, sy, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.color = Color.rgb(15, 23, 42)
        textPaint.typeface = sansBold
        textPaint.textSize = 14f
        canvas.drawText(receipt.paymentMethod.label, summaryX + summaryWidth - 18f, sy, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        sy += 14f
        strokePaint.color = Color.rgb(203, 213, 225)
        canvas.drawLine(summaryX + 18f, sy, summaryX + summaryWidth - 18f, sy, strokePaint)

        sy += 26f
        if (totals.remainingDue > 0L) {
            textPaint.color = Color.rgb(185, 28, 28)
            textPaint.typeface = sansBold
            textPaint.textSize = 14f
            canvas.drawText("Sisa Bayar", summaryX + 18f, sy, textPaint)
            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.typeface = monoBold
            textPaint.textSize = 16f
            canvas.drawText(ReceiptFormatters.formatRupiah(totals.remainingDue), summaryX + summaryWidth - 18f, sy, textPaint)
        } else {
            textPaint.color = Color.rgb(21, 128, 61)
            textPaint.typeface = sansBold
            textPaint.textSize = 14f
            canvas.drawText("Kembalian", summaryX + 18f, sy, textPaint)
            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.typeface = monoBold
            textPaint.textSize = 16f
            canvas.drawText(ReceiptFormatters.formatRupiah(totals.changeDue), summaryX + summaryWidth - 18f, sy, textPaint)
        }
        textPaint.textAlign = Paint.Align.LEFT

        // Digital Signature QR Card on left
        val sigBoxWidth = summaryX - padX - 18f
        val sigBoxHeight = summaryHeight
        val sigRect = RectF(padX, curY, padX + sigBoxWidth, curY + sigBoxHeight)
        fillPaint.color = Color.rgb(248, 250, 252)
        canvas.drawRoundRect(sigRect, 10f, 10f, fillPaint)
        strokePaint.color = Color.rgb(226, 232, 240)
        canvas.drawRoundRect(sigRect, 10f, 10f, strokePaint)

        val qrSize = 114f
        val qrX = padX + 14f
        val qrY = curY + (sigBoxHeight - qrSize) / 2f
        val qrFrame = RectF(qrX, qrY, qrX + qrSize, qrY + qrSize)
        fillPaint.color = Color.WHITE
        canvas.drawRoundRect(qrFrame, 8f, 8f, fillPaint)
        strokePaint.color = Color.rgb(203, 213, 225)
        canvas.drawRoundRect(qrFrame, 8f, 8f, strokePaint)

        if (qrBitmap != null) {
            canvas.drawBitmap(
                qrBitmap,
                Rect(0, 0, qrBitmap.width, qrBitmap.height),
                RectF(qrX + 5f, qrY + 5f, qrX + qrSize - 5f, qrY + qrSize - 5f),
                Paint(Paint.ANTI_ALIAS_FLAG)
            )
            qrBitmap.recycle()
        }

        val sigTextX = qrX + qrSize + 14f
        val sigTextMaxW = sigBoxWidth - (qrSize + 36f)
        textPaint.color = Color.rgb(29, 78, 216)
        textPaint.typeface = sansBold
        textPaint.textSize = 10f
        canvas.drawText("TANDA TANGAN DIGITAL", sigTextX, curY + 28f, textPaint)

        textPaint.color = stText
        textPaint.textSize = 15f
        canvas.drawText(statusLabel, sigTextX, curY + 48f, textPaint)

        textPaint.color = Color.rgb(71, 85, 105)
        textPaint.typeface = sansRegular
        textPaint.textSize = 11f
        canvas.drawText("Scan QR / klik untuk", sigTextX, curY + 70f, textPaint)

        textPaint.color = Color.rgb(15, 23, 42)
        textPaint.typeface = sansBold
        textPaint.textSize = 12f
        canvas.drawText("Konfirmasi WA Toko", sigTextX, curY + 86f, textPaint)

        val sigStoreLines = wrapText(textPaint, storeName, sigTextMaxW)
        textPaint.color = Color.rgb(51, 65, 85)
        textPaint.textSize = 12f
        if (sigStoreLines.isNotEmpty()) {
            canvas.drawText(sigStoreLines.first(), sigTextX, curY + 108f, textPaint)
        }
        if (store.whatsapp.trim().isNotEmpty()) {
            textPaint.color = Color.rgb(100, 116, 139)
            textPaint.typeface = monoRegular
            textPaint.textSize = 11f
            canvas.drawText(store.whatsapp.trim(), sigTextX, curY + 124f, textPaint)
        }

        curY += summaryHeight + 20f

        // Store Bank Account Transfer Box (auto-shown when Transfer is chosen)
        if (bankLines.isNotEmpty()) {
            val bankBoxH = bankLines.size * 20f + 46f
            val bankRect = RectF(padX, curY, padX + contentWidth, curY + bankBoxH)
            fillPaint.color = Color.rgb(239, 246, 255)
            canvas.drawRoundRect(bankRect, 8f, 8f, fillPaint)
            strokePaint.color = Color.rgb(191, 219, 254)
            canvas.drawRoundRect(bankRect, 8f, 8f, strokePaint)

            textPaint.color = Color.rgb(29, 78, 216)
            textPaint.typeface = sansBold
            textPaint.textSize = 11f
            canvas.drawText("REKENING PEMBAYARAN TRANSFER", padX + 16f, curY + 22f, textPaint)

            var by = curY + 42f
            bankLines.forEachIndexed { idx, line ->
                textPaint.color = if (idx == 0) Color.rgb(15, 23, 42) else Color.rgb(51, 65, 85)
                textPaint.typeface = if (idx == 0) monoBold else sansRegular
                textPaint.textSize = if (idx == 0) 14f else 13f
                canvas.drawText(line, padX + 16f, by, textPaint)
                by += 20f
            }
            curY += bankBoxH + 18f
        }

        // Optional Notes
        if (noteLines.isNotEmpty()) {
            val noteBoxH = noteLines.size * 19f + 34f
            val noteRect = RectF(padX, curY, padX + contentWidth, curY + noteBoxH)
            fillPaint.color = Color.rgb(255, 251, 235)
            canvas.drawRoundRect(noteRect, 8f, 8f, fillPaint)
            strokePaint.color = Color.rgb(253, 230, 138)
            canvas.drawRoundRect(noteRect, 8f, 8f, strokePaint)

            textPaint.color = Color.rgb(146, 64, 14)
            textPaint.typeface = sansBold
            textPaint.textSize = 12f
            canvas.drawText("CATATAN TAMBAHAN", padX + 16f, curY + 20f, textPaint)

            textPaint.typeface = sansRegular
            textPaint.textSize = 13f
            var ny = curY + 38f
            for (line in noteLines) {
                canvas.drawText(line, padX + 16f, ny, textPaint)
                ny += 19f
            }
            curY += noteBoxH + 18f
        }

        // Warranty Footer
        if (warrantyLines.isNotEmpty()) {
            strokePaint.color = Color.rgb(226, 232, 240)
            canvas.drawLine(padX, curY, width - padX, curY, strokePaint)
            curY += 20f

            textPaint.color = Color.rgb(100, 116, 139)
            textPaint.typeface = sansBold
            textPaint.textSize = 11f
            canvas.drawText("SYARAT & KETENTUAN GARANSI", padX, curY, textPaint)
            curY += 18f

            textPaint.color = Color.rgb(71, 85, 105)
            textPaint.typeface = sansRegular
            textPaint.textSize = 12f
            for (line in warrantyLines) {
                canvas.drawText(line, padX, curY, textPaint)
                curY += 18f
            }
        }

        return bitmap
    }

    fun renderIntakeReceiptBitmap(
        context: Context,
        receipt: ReceiptRecord,
        store: StoreProfile,
        ownerUid: String? = null
    ): Bitmap {
        val sansRegular = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF
        val sansBold = Typeface.create(sansRegular, Typeface.BOLD)
        val monoRegular = ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE
        val monoBold = Typeface.create(monoRegular, Typeface.BOLD)

        val trackingUrl = ServiceTrackingUtils.buildTrackingUrl(store, ownerUid, receipt.customerPhone)
        val qrBitmap = QrCodeGenerator.generateQrBitmap(trackingUrl, sizePx = 260)
        val logoBitmap = LogoStorage.loadLogoBitmap(store.logoPath)

        val logoBoxSize = 60f
        val logoGap = 16f
        val hasLogo = logoBitmap != null

        val width = 840f
        val padX = 48f
        val contentWidth = width - padX * 2f
        val hasPhone = ServiceTrackingUtils.normalizeWhatsAppNumber(receipt.customerPhone).isNotEmpty()
        val storeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }
        val extraNote = receipt.technicianNote.trim().ifEmpty { receipt.notes.trim() }

        val measurePaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        val headerTextX = if (hasLogo) padX + logoBoxSize + logoGap else padX
        val headerTextMaxW = if (hasLogo) 430f - (logoBoxSize + logoGap) else 430f

        var y = 44f
        measurePaint.typeface = sansBold
        measurePaint.textSize = 26f
        val storeNameLines = wrapText(measurePaint, storeName, headerTextMaxW)
        y += storeNameLines.size * 32f

        measurePaint.typeface = sansBold
        measurePaint.textSize = 13f
        val taglineLines = if (store.tagline.trim().isNotEmpty()) {
            wrapText(measurePaint, store.tagline.trim(), headerTextMaxW)
        } else emptyList()
        y += taglineLines.size * 18f

        measurePaint.typeface = sansRegular
        measurePaint.textSize = 14f
        val addrLines = if (store.address.trim().isNotEmpty()) {
            wrapText(measurePaint, store.address.trim(), headerTextMaxW)
        } else emptyList()
        y += addrLines.size * 20f
        if (store.whatsapp.trim().isNotEmpty()) y += 22f
        if (hasLogo) y = max(y, 44f + logoBoxSize)
        y = max(y, 134f) + 24f

        // Customer box
        y += 88f + 18f

        // Unit detail table
        val detailRows = listOf(
            "Tipe / Merk Unit" to receipt.device.deviceType.trim().ifEmpty { "-" },
            "Nomor Seri (SN)" to receipt.device.serialNumber.trim().ifEmpty { "-" },
            "Keluhan / Kerusakan" to receipt.device.complaint.trim().ifEmpty { "-" },
            "Kelengkapan" to receipt.device.accessories.trim().ifEmpty { "Unit saja" },
            "Estimasi Selesai" to receipt.estimatedFinish.trim().ifEmpty { "Setelah pengecekan teknisi" }
        )
        measurePaint.typeface = sansRegular
        measurePaint.textSize = 14f
        val measuredDetails = detailRows.map { (label, value) ->
            val lines = wrapText(measurePaint, value, contentWidth - 210f).ifEmpty { listOf("-") }
            MeasuredDeviceEntry(label, lines)
        }
        var unitBoxH = 42f
        for (entry in measuredDetails) {
            unitBoxH += max(34f, entry.lines.size * 20f + 14f)
        }
        y += unitBoxH + 18f

        // DP or cost info banner
        val infoBannerH = if (receipt.amountPaid > 0L) 68f else 56f
        y += infoBannerH + 18f

        // Optional note
        measurePaint.typeface = sansRegular
        measurePaint.textSize = 13f
        val noteLines = if (extraNote.isNotEmpty()) {
            wrapText(measurePaint, extraNote, contentWidth - 36f)
        } else emptyList()
        if (noteLines.isNotEmpty()) {
            y += noteLines.size * 19f + 46f + 16f
        }

        // QR tracking card
        val qrCardH = 138f
        y += qrCardH + 20f

        // Signature row
        val sigRowH = 112f
        y += sigRowH + 22f

        // Footer terms
        measurePaint.textSize = 12f
        val warrantyLines = if (store.warrantyNote.trim().isNotEmpty()) {
            wrapText(measurePaint, store.warrantyNote.trim(), contentWidth)
        } else emptyList()
        if (warrantyLines.isNotEmpty()) {
            y += warrantyLines.size * 18f + 38f
        }
        y += 44f

        val totalHeight = max(720f, y)
        val scale = 2f
        val bitmap = Bitmap.createBitmap(
            (width * scale).roundToInt(),
            (totalHeight * scale).roundToInt(),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

        // Background + double header accent bar
        fillPaint.color = Color.WHITE
        canvas.drawRect(0f, 0f, width, totalHeight, fillPaint)
        fillPaint.color = Color.rgb(15, 23, 42)
        canvas.drawRect(0f, 0f, width, 7f, fillPaint)
        fillPaint.color = Color.rgb(29, 78, 216)
        canvas.drawRect(0f, 7f, width, 10f, fillPaint)

        // Store Logo
        if (logoBitmap != null) {
            val logoX = padX
            val logoY = 28f
            val logoRect = RectF(logoX, logoY, logoX + logoBoxSize, logoY + logoBoxSize)
            fillPaint.color = Color.WHITE
            canvas.drawRoundRect(logoRect, 10f, 10f, fillPaint)
            strokePaint.color = Color.rgb(226, 232, 240)
            canvas.drawRoundRect(logoRect, 10f, 10f, strokePaint)
            val innerPad = 4f
            val avail = logoBoxSize - innerPad * 2f
            val ratio = min(avail / logoBitmap.width, avail / logoBitmap.height)
            val drawW = logoBitmap.width * ratio
            val drawH = logoBitmap.height * ratio
            canvas.drawBitmap(
                logoBitmap,
                Rect(0, 0, logoBitmap.width, logoBitmap.height),
                RectF(
                    logoX + (logoBoxSize - drawW) / 2f,
                    logoY + (logoBoxSize - drawH) / 2f,
                    logoX + (logoBoxSize + drawW) / 2f,
                    logoY + (logoBoxSize + drawH) / 2f
                ),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            logoBitmap.recycle()
        }

        // Store Text
        var headerY = 46f
        textPaint.textAlign = Paint.Align.LEFT
        textPaint.color = Color.rgb(15, 23, 42)
        textPaint.typeface = sansBold
        textPaint.textSize = 26f
        for (line in storeNameLines) {
            canvas.drawText(line, headerTextX, headerY, textPaint)
            headerY += 32f
        }
        if (taglineLines.isNotEmpty()) {
            textPaint.color = Color.rgb(29, 78, 216)
            textPaint.typeface = sansBold
            textPaint.textSize = 13f
            for (line in taglineLines) {
                canvas.drawText(line, headerTextX, headerY - 4f, textPaint)
                headerY += 18f
            }
        }
        textPaint.color = Color.rgb(71, 85, 105)
        textPaint.typeface = sansRegular
        textPaint.textSize = 14f
        for (line in addrLines) {
            canvas.drawText(line, headerTextX, headerY, textPaint)
            headerY += 20f
        }
        if (store.whatsapp.trim().isNotEmpty()) {
            textPaint.color = Color.rgb(51, 65, 85)
            canvas.drawText("WhatsApp: ${store.whatsapp.trim()}", headerTextX, headerY + 2f, textPaint)
            headerY += 22f
        }

        // Right Header: Tanda Terima Layanan
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.color = Color.rgb(29, 78, 216)
        textPaint.typeface = sansBold
        textPaint.textSize = 12f
        canvas.drawText("TANDA TERIMA LAYANAN SERVIS", width - padX, 44f, textPaint)

        textPaint.color = Color.rgb(15, 23, 42)
        textPaint.typeface = monoBold
        textPaint.textSize = 20f
        canvas.drawText(receipt.invoiceNumber.ifBlank { "INV-DRAFT" }, width - padX, 70f, textPaint)

        textPaint.color = Color.rgb(71, 85, 105)
        textPaint.typeface = sansRegular
        textPaint.textSize = 13f
        canvas.drawText("Masuk: ${ReceiptFormatters.formatDateIndo(receipt.date)}", width - padX, 91f, textPaint)

        // Status pill
        val (stBg, stBorder, stText) = when (receipt.serviceStatus) {
            ServiceStatus.SIAP_DIAMBIL, ServiceStatus.SELESAI ->
                Triple(Color.rgb(236, 253, 245), Color.rgb(167, 243, 208), Color.rgb(21, 128, 61))
            ServiceStatus.MENUNGGU_PART ->
                Triple(Color.rgb(255, 251, 235), Color.rgb(253, 230, 138), Color.rgb(180, 83, 9))
            ServiceStatus.PENGECEKAN, ServiceStatus.PROSES_SERVIS ->
                Triple(Color.rgb(239, 246, 255), Color.rgb(191, 219, 254), Color.rgb(29, 78, 216))
            ServiceStatus.BATAL ->
                Triple(Color.rgb(254, 242, 242), Color.rgb(254, 202, 202), Color.rgb(185, 28, 28))
            ServiceStatus.ANTRI ->
                Triple(Color.rgb(241, 245, 249), Color.rgb(203, 213, 225), Color.rgb(51, 65, 85))
        }
        val statusLabel = receipt.serviceStatus.label.uppercase()
        textPaint.typeface = sansBold
        textPaint.textSize = 11f
        val stW = textPaint.measureText(statusLabel) + 22f
        val badgeRect = RectF(width - padX - stW, 102f, width - padX, 127f)
        fillPaint.color = stBg
        canvas.drawRoundRect(badgeRect, 6f, 6f, fillPaint)
        strokePaint.color = stBorder
        canvas.drawRoundRect(badgeRect, 6f, 6f, strokePaint)
        textPaint.color = stText
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(statusLabel, width - padX - stW / 2f, 118f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        var curY = max(headerY, 134f) + 14f
        strokePaint.color = Color.rgb(226, 232, 240)
        canvas.drawLine(padX, curY, width - padX, curY, strokePaint)
        curY += 20f

        // Customer Box
        val custRect = RectF(padX, curY, padX + contentWidth, curY + 72f)
        fillPaint.color = Color.rgb(248, 250, 252)
        canvas.drawRoundRect(custRect, 10f, 10f, fillPaint)
        strokePaint.color = Color.rgb(226, 232, 240)
        canvas.drawRoundRect(custRect, 10f, 10f, strokePaint)
        textPaint.color = Color.rgb(100, 116, 139)
        textPaint.typeface = sansBold
        textPaint.textSize = 11f
        canvas.drawText("NAMA PELANGGAN", padX + 18f, curY + 24f, textPaint)
        canvas.drawText("NO. HP / WHATSAPP", padX + contentWidth / 2f + 12f, curY + 24f, textPaint)
        textPaint.color = Color.rgb(15, 23, 42)
        textPaint.textSize = 16f
        canvas.drawText(receipt.customerName.trim().ifEmpty { "Pelanggan Umum" }, padX + 18f, curY + 50f, textPaint)
        textPaint.typeface = monoRegular
        textPaint.textSize = 15f
        canvas.drawText(receipt.customerPhone.trim().ifEmpty { "-" }, padX + contentWidth / 2f + 12f, curY + 50f, textPaint)
        curY += 90f

        // Unit Details Table
        val unitRect = RectF(padX, curY, padX + contentWidth, curY + unitBoxH)
        fillPaint.color = Color.WHITE
        canvas.drawRoundRect(unitRect, 10f, 10f, fillPaint)
        strokePaint.color = Color.rgb(203, 213, 225)
        canvas.drawRoundRect(unitRect, 10f, 10f, strokePaint)

        val unitHeadRect = RectF(padX, curY, padX + contentWidth, curY + 38f)
        fillPaint.color = Color.rgb(15, 23, 42)
        canvas.drawRoundRect(unitHeadRect, 8f, 8f, fillPaint)
        textPaint.color = Color.WHITE
        textPaint.typeface = sansBold
        textPaint.textSize = 12f
        canvas.drawText("DETAIL UNIT DITERIMA", padX + 16f, curY + 23f, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT
        textPaint.color = Color.rgb(56, 189, 248)
        canvas.drawText("KONDISI AWAL", width - padX - 16f, curY + 23f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        var dy = curY + 38f
        measuredDetails.forEachIndexed { idx, entry ->
            val rowH = max(34f, entry.lines.size * 20f + 14f)
            if (idx % 2 == 1) {
                fillPaint.color = Color.rgb(248, 250, 252)
                canvas.drawRect(padX + 1f, dy, padX + contentWidth - 1f, dy + rowH, fillPaint)
            }
            textPaint.color = Color.rgb(100, 116, 139)
            textPaint.typeface = sansBold
            textPaint.textSize = 12.5f
            canvas.drawText(entry.label, padX + 16f, dy + 22f, textPaint)

            textPaint.color = Color.rgb(15, 23, 42)
            textPaint.typeface = if (idx == 0) sansBold else if (idx == 1) monoRegular else sansRegular
            textPaint.textSize = 14f
            var ly = dy + 22f
            for (line in entry.lines) {
                canvas.drawText(line, padX + 196f, ly, textPaint)
                ly += 20f
            }
            if (idx < measuredDetails.lastIndex) {
                strokePaint.color = Color.rgb(226, 232, 240)
                canvas.drawLine(padX + 12f, dy + rowH, width - padX - 12f, dy + rowH, strokePaint)
            }
            dy += rowH
        }
        curY += unitBoxH + 18f

        // DP or Cost Confirmation Banner
        val bannerRect = RectF(padX, curY, padX + contentWidth, curY + infoBannerH)
        if (receipt.amountPaid > 0L) {
            fillPaint.color = Color.rgb(236, 253, 245)
            canvas.drawRoundRect(bannerRect, 10f, 10f, fillPaint)
            strokePaint.color = Color.rgb(167, 243, 208)
            canvas.drawRoundRect(bannerRect, 10f, 10f, strokePaint)
            textPaint.color = Color.rgb(21, 128, 61)
            textPaint.typeface = sansBold
            textPaint.textSize = 11f
            canvas.drawText("UANG MUKA / DP DITERIMA", padX + 16f, curY + 24f, textPaint)
            textPaint.color = Color.rgb(22, 101, 52)
            textPaint.typeface = sansRegular
            textPaint.textSize = 13f
            canvas.drawText("Metode pembayaran: ${receipt.paymentMethod.label}", padX + 16f, curY + 46f, textPaint)
            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.typeface = monoBold
            textPaint.textSize = 18f
            canvas.drawText(ReceiptFormatters.formatRupiah(receipt.amountPaid), width - padX - 16f, curY + 42f, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        } else {
            fillPaint.color = Color.rgb(239, 246, 255)
            canvas.drawRoundRect(bannerRect, 10f, 10f, fillPaint)
            strokePaint.color = Color.rgb(191, 219, 254)
            canvas.drawRoundRect(bannerRect, 10f, 10f, strokePaint)
            textPaint.color = Color.rgb(30, 58, 138)
            textPaint.typeface = sansRegular
            textPaint.textSize = 13f
            canvas.drawText(
                "Biaya perbaikan & sparepart akan diinformasikan setelah pengecekan teknisi selesai.",
                padX + 16f,
                curY + 33f,
                textPaint
            )
        }
        curY += infoBannerH + 18f

        // Optional Note
        if (noteLines.isNotEmpty()) {
            val noteBoxH = noteLines.size * 19f + 42f
            val noteRect = RectF(padX, curY, padX + contentWidth, curY + noteBoxH)
            fillPaint.color = Color.rgb(255, 251, 235)
            canvas.drawRoundRect(noteRect, 8f, 8f, fillPaint)
            strokePaint.color = Color.rgb(253, 230, 138)
            canvas.drawRoundRect(noteRect, 8f, 8f, strokePaint)
            textPaint.color = Color.rgb(146, 64, 14)
            textPaint.typeface = sansBold
            textPaint.textSize = 11f
            canvas.drawText("CATATAN PENERIMAAN", padX + 16f, curY + 21f, textPaint)
            textPaint.typeface = sansRegular
            textPaint.textSize = 13f
            var ny = curY + 41f
            for (line in noteLines) {
                canvas.drawText(line, padX + 16f, ny, textPaint)
                ny += 19f
            }
            curY += noteBoxH + 16f
        }

        // QR Tracking Card
        val qrRect = RectF(padX, curY, padX + contentWidth, curY + qrCardH)
        fillPaint.color = Color.rgb(248, 250, 252)
        canvas.drawRoundRect(qrRect, 10f, 10f, fillPaint)
        strokePaint.color = Color.rgb(226, 232, 240)
        canvas.drawRoundRect(qrRect, 10f, 10f, strokePaint)

        val qrSize = 110f
        val qrX = padX + 14f
        val qrY = curY + (qrCardH - qrSize) / 2f
        val qrFrame = RectF(qrX, qrY, qrX + qrSize, qrY + qrSize)
        fillPaint.color = Color.WHITE
        canvas.drawRoundRect(qrFrame, 8f, 8f, fillPaint)
        strokePaint.color = Color.rgb(203, 213, 225)
        canvas.drawRoundRect(qrFrame, 8f, 8f, strokePaint)
        if (qrBitmap != null) {
            canvas.drawBitmap(
                qrBitmap,
                Rect(0, 0, qrBitmap.width, qrBitmap.height),
                RectF(qrX + 5f, qrY + 5f, qrX + qrSize - 5f, qrY + qrSize - 5f),
                Paint(Paint.ANTI_ALIAS_FLAG)
            )
            qrBitmap.recycle()
        }

        val qtX = qrX + qrSize + 18f
        val qtMaxW = contentWidth - qrSize - 52f
        textPaint.color = Color.rgb(29, 78, 216)
        textPaint.typeface = sansBold
        textPaint.textSize = 12f
        canvas.drawText("PANTAU PROGRES SERVIS REALTIME", qtX, curY + 34f, textPaint)
        textPaint.color = Color.rgb(15, 23, 42)
        textPaint.typeface = sansBold
        textPaint.textSize = 15f
        canvas.drawText(
            if (hasPhone) "Scan QR ini untuk memantau status unit Anda" else "Scan QR lalu masukkan No. WA untuk memantau",
            qtX,
            curY + 60f,
            textPaint
        )
        textPaint.color = Color.rgb(71, 85, 105)
        textPaint.typeface = monoRegular
        textPaint.textSize = 11f
        val urlLines = wrapText(textPaint, trackingUrl, qtMaxW).take(2)
        var uy = curY + 84f
        for (line in urlLines) {
            canvas.drawText(line, qtX, uy, textPaint)
            uy += 16f
        }
        curY += qrCardH + 20f

        // Dual Handover Signature Boxes
        val sigGap = 24f
        val sigColW = (contentWidth - sigGap) / 2f
        val leftSigRect = RectF(padX, curY, padX + sigColW, curY + sigRowH)
        val rightSigRect = RectF(padX + sigColW + sigGap, curY, padX + contentWidth, curY + sigRowH)
        fillPaint.color = Color.rgb(248, 250, 252)
        strokePaint.color = Color.rgb(226, 232, 240)
        canvas.drawRoundRect(leftSigRect, 10f, 10f, fillPaint)
        canvas.drawRoundRect(leftSigRect, 10f, 10f, strokePaint)
        canvas.drawRoundRect(rightSigRect, 10f, 10f, fillPaint)
        canvas.drawRoundRect(rightSigRect, 10f, 10f, strokePaint)

        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = Color.rgb(71, 85, 105)
        textPaint.typeface = sansRegular
        textPaint.textSize = 12f
        val leftCenter = padX + sigColW / 2f
        val rightCenter = padX + sigColW + sigGap + sigColW / 2f
        canvas.drawText("Yang Menyerahkan,", leftCenter, curY + 24f, textPaint)
        canvas.drawText("Penerima / Teknisi,", rightCenter, curY + 24f, textPaint)

        strokePaint.color = Color.rgb(148, 163, 184)
        canvas.drawLine(padX + 28f, curY + 80f, padX + sigColW - 28f, curY + 80f, strokePaint)
        canvas.drawLine(padX + sigColW + sigGap + 28f, curY + 80f, padX + contentWidth - 28f, curY + 80f, strokePaint)

        textPaint.color = Color.rgb(15, 23, 42)
        textPaint.typeface = sansBold
        textPaint.textSize = 13f
        canvas.drawText(receipt.customerName.trim().ifEmpty { "Pelanggan" }.take(28), leftCenter, curY + 99f, textPaint)
        canvas.drawText(storeName.take(28), rightCenter, curY + 99f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
        curY += sigRowH + 22f

        // Footer Terms
        if (warrantyLines.isNotEmpty()) {
            strokePaint.color = Color.rgb(226, 232, 240)
            canvas.drawLine(padX, curY, width - padX, curY, strokePaint)
            curY += 20f
            textPaint.color = Color.rgb(100, 116, 139)
            textPaint.typeface = sansBold
            textPaint.textSize = 11f
            canvas.drawText("SYARAT & KETENTUAN PENERIMAAN", padX, curY, textPaint)
            curY += 18f
            textPaint.color = Color.rgb(71, 85, 105)
            textPaint.typeface = sansRegular
            textPaint.textSize = 12f
            for (line in warrantyLines) {
                canvas.drawText(line, padX, curY, textPaint)
                curY += 18f
            }
        }

        return bitmap
    }

    private fun renderBitmapByType(
        context: Context,
        receipt: ReceiptRecord,
        store: StoreProfile,
        docType: ReceiptDocumentType,
        ownerUid: String?
    ): Bitmap {
        return when (docType) {
            ReceiptDocumentType.NOTA -> renderReceiptBitmap(context, receipt, store)
            ReceiptDocumentType.TANDA_TERIMA -> renderIntakeReceiptBitmap(context, receipt, store, ownerUid)
        }
    }

    private fun buildMessageByType(
        receipt: ReceiptRecord,
        store: StoreProfile,
        docType: ReceiptDocumentType,
        ownerUid: String?
    ): String {
        return when (docType) {
            ReceiptDocumentType.NOTA -> {
                val totals = ReceiptFormatters.calculateReceiptTotals(receipt)
                ReceiptFormatters.buildWhatsAppMessage(receipt, store, totals)
            }
            ReceiptDocumentType.TANDA_TERIMA -> {
                val trackingUrl = ServiceTrackingUtils.buildTrackingUrl(store, ownerUid, receipt.customerPhone)
                ReceiptFormatters.buildIntakeWhatsAppMessage(receipt, store, trackingUrl)
            }
        }
    }

    private fun safeInvoiceName(invoiceNumber: String): String {
        val raw = invoiceNumber.ifBlank { "Nota" }
        return raw.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    }

    suspend fun exportReceiptImage(
        context: Context,
        receipt: ReceiptRecord,
        store: StoreProfile,
        isJpeg: Boolean,
        docType: ReceiptDocumentType = ReceiptDocumentType.NOTA,
        ownerUid: String? = null
    ): String = withContext(Dispatchers.IO) {
        val bitmap = renderBitmapByType(context, receipt, store, docType, ownerUid)
        val ext = if (isJpeg) "jpg" else "png"
        val mime = if (isJpeg) "image/jpeg" else "image/png"
        val format = if (isJpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG
        val fileName = "${docType.filePrefix}_${safeInvoiceName(receipt.invoiceNumber)}.$ext"

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NotaServis")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Gagal membuat entri MediaStore.")
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(format, 95, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                "${docType.label} disimpan ke Galeri (Pictures/NotaServis/$fileName)."
            } else {
                val dir = File(context.cacheDir, "shared_images").apply { mkdirs() }
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(format, 95, out)
                }
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                withContext(Dispatchers.Main) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Simpan atau Bagikan ${docType.label}"))
                }
                "Gambar $fileName siap disimpan."
            }
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun generateReceiptPdfFile(
        context: Context,
        receipt: ReceiptRecord,
        store: StoreProfile,
        docType: ReceiptDocumentType = ReceiptDocumentType.NOTA,
        ownerUid: String? = null
    ): File = withContext(Dispatchers.IO) {
        val bitmap = renderBitmapByType(context, receipt, store, docType, ownerUid)
        val pdfDocument = PdfDocument()
        try {
            val pageWidthPt = 595 // A4 width at 72dpi
            val marginPt = 28f
            val contentWidthPt = pageWidthPt - marginPt * 2f
            val imgHeightPt = (bitmap.height.toFloat() / bitmap.width.toFloat()) * contentWidthPt
            val pageHeightPt = max(842, (imgHeightPt + marginPt * 2f).roundToInt())

            val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val destRect = RectF(marginPt, marginPt, marginPt + contentWidthPt, marginPt + imgHeightPt)
            page.canvas.drawBitmap(
                bitmap,
                Rect(0, 0, bitmap.width, bitmap.height),
                destRect,
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            pdfDocument.finishPage(page)

            val outDir = File(context.cacheDir, "shared_pdfs").apply { mkdirs() }
            val pdfFile = File(outDir, "${docType.filePrefix}_${safeInvoiceName(receipt.invoiceNumber)}.pdf")
            FileOutputStream(pdfFile).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfFile
        } finally {
            pdfDocument.close()
            bitmap.recycle()
        }
    }

    suspend fun shareReceiptPdfViaWhatsApp(
        context: Context,
        receipt: ReceiptRecord,
        store: StoreProfile,
        docType: ReceiptDocumentType = ReceiptDocumentType.NOTA,
        ownerUid: String? = null
    ): String {
        val message = buildMessageByType(receipt, store, docType, ownerUid)
        val pdfFile = generateReceiptPdfFile(context, receipt, store, docType, ownerUid)
        val pdfUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )

        withContext(Dispatchers.Main) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, pdfUri)
                putExtra(Intent.EXTRA_TEXT, message)
                putExtra(Intent.EXTRA_SUBJECT, "${docType.label} ${receipt.invoiceNumber}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(shareIntent, "Kirim ${docType.label} PDF ke WhatsApp")
            )
        }
        return "File ${pdfFile.name} siap dibagikan ke WhatsApp."
    }

    suspend fun generateReceiptJpegFile(
        context: Context,
        receipt: ReceiptRecord,
        store: StoreProfile,
        docType: ReceiptDocumentType = ReceiptDocumentType.NOTA,
        ownerUid: String? = null
    ): File = withContext(Dispatchers.IO) {
        val bitmap = renderBitmapByType(context, receipt, store, docType, ownerUid)
        try {
            val outDir = File(context.cacheDir, "shared_images").apply { mkdirs() }
            val jpgFile = File(outDir, "${docType.filePrefix}_${safeInvoiceName(receipt.invoiceNumber)}.jpg")
            FileOutputStream(jpgFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            jpgFile
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun shareReceiptJpegViaWhatsApp(
        context: Context,
        receipt: ReceiptRecord,
        store: StoreProfile,
        docType: ReceiptDocumentType = ReceiptDocumentType.NOTA,
        ownerUid: String? = null
    ): String {
        val message = buildMessageByType(receipt, store, docType, ownerUid)
        val jpgFile = generateReceiptJpegFile(context, receipt, store, docType, ownerUid)
        val jpgUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            jpgFile
        )

        withContext(Dispatchers.Main) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, jpgUri)
                putExtra(Intent.EXTRA_TEXT, message)
                putExtra(Intent.EXTRA_SUBJECT, "${docType.label} ${receipt.invoiceNumber}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(shareIntent, "Kirim ${docType.label} JPEG ke WhatsApp")
            )
        }
        return "File ${jpgFile.name} siap dibagikan ke WhatsApp."
    }

    fun printReceiptPdf(
        context: Context,
        receipt: ReceiptRecord,
        store: StoreProfile,
        docType: ReceiptDocumentType = ReceiptDocumentType.NOTA,
        ownerUid: String? = null
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "${docType.filePrefix}_${safeInvoiceName(receipt.invoiceNumber)}"

        val adapter = object : PrintDocumentAdapter() {
            private var cachedBitmap: Bitmap? = null

            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                if (cachedBitmap == null) {
                    cachedBitmap = renderBitmapByType(context, receipt, store, docType, ownerUid)
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val bitmap = cachedBitmap ?: renderBitmapByType(context, receipt, store, docType, ownerUid)
                val pdfDoc = PdfDocument()
                try {
                    val pageWidthPt = 595
                    val marginPt = 28f
                    val contentWidthPt = pageWidthPt - marginPt * 2f
                    val imgHeightPt = (bitmap.height.toFloat() / bitmap.width.toFloat()) * contentWidthPt
                    val pageHeightPt = max(842, (imgHeightPt + marginPt * 2f).roundToInt())

                    val page = pdfDoc.startPage(
                        PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, 1).create()
                    )
                    page.canvas.drawBitmap(
                        bitmap,
                        Rect(0, 0, bitmap.width, bitmap.height),
                        RectF(marginPt, marginPt, marginPt + contentWidthPt, marginPt + imgHeightPt),
                        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    )
                    pdfDoc.finishPage(page)

                    FileOutputStream(destination.fileDescriptor).use { out ->
                        pdfDoc.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                } finally {
                    pdfDoc.close()
                }
            }

            override fun onFinish() {
                cachedBitmap?.recycle()
                cachedBitmap = null
            }
        }

        printManager.print(jobName, adapter, null)
    }

    fun copyWhatsAppText(
        context: Context,
        receipt: ReceiptRecord,
        store: StoreProfile,
        docType: ReceiptDocumentType = ReceiptDocumentType.NOTA,
        ownerUid: String? = null
    ) {
        val message = buildMessageByType(receipt, store, docType, ownerUid)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(docType.label, message))
    }

    fun openWhatsAppUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }
    }
}
