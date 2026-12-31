package com.example.notaservis.domain

import com.example.notaservis.data.model.DeviceDetails
import com.example.notaservis.data.model.PaymentMethod
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.ReceiptTotals
import com.example.notaservis.data.model.StoreProfile
import java.net.URLEncoder
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

enum class ReceiptDocumentType(val label: String, val filePrefix: String) {
    NOTA("Nota Servis", "Nota"),
    TANDA_TERIMA("Tanda Terima", "TandaTerima")
}

object ReceiptFormatters {
    private val idLocale = Locale.Builder().setLanguage("id").setRegion("ID").build()

    fun formatRupiah(amount: Long): String {
        val formatter = NumberFormat.getIntegerInstance(idLocale)
        return "Rp ${formatter.format(amount)}"
    }

    fun formatNumberInput(amount: Long): String {
        if (amount <= 0L) return ""
        val formatter = NumberFormat.getIntegerInstance(idLocale)
        return formatter.format(amount)
    }

    fun parseNumericInput(raw: String): Long {
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) return 0L
        return digits.take(15).toLongOrNull() ?: 0L
    }

    fun getTodayDateInput(): String {
        val cal = Calendar.getInstance()
        val y = cal.get(Calendar.YEAR)
        val m = (cal.get(Calendar.MONTH) + 1).toString().padStart(2, '0')
        val d = cal.get(Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
        return "$y-$m-$d"
    }

    fun formatDateIndo(dateStr: String): String {
        if (dateStr.isBlank()) return "-"
        val parts = dateStr.split("-")
        if (parts.size != 3) return dateStr
        val year = parts[0].toIntOrNull() ?: return dateStr
        val monthIndex = (parts[1].toIntOrNull() ?: return dateStr) - 1
        val day = parts[2].toIntOrNull() ?: return dateStr
        val months = listOf(
            "Januari", "Februari", "Maret", "April", "Mei", "Juni",
            "Juli", "Agustus", "September", "Oktober", "November", "Desember"
        )
        if (monthIndex !in 0..11) return dateStr
        return "$day ${months[monthIndex]} $year"
    }

    fun generateInvoiceNumber(dateStr: String, history: List<ReceiptRecord>): String {
        val compactDate = (dateStr.ifBlank { getTodayDateInput() }).replace("-", "")
        val prefix = "INV-$compactDate-"
        var maxSeq = 0

        for (record in history) {
            if (record.invoiceNumber.startsWith(prefix)) {
                val suffix = record.invoiceNumber.removePrefix(prefix)
                val seq = suffix.toIntOrNull()
                if (seq != null && seq > maxSeq) {
                    maxSeq = seq
                }
            }
        }

        val nextSeq = (maxSeq + 1).toString().padStart(3, '0')
        return "$prefix$nextSeq"
    }

    fun calculateReceiptTotals(receipt: ReceiptRecord): ReceiptTotals {
        val subtotal = receipt.items.sumOf { item ->
            val qty = item.qty.coerceAtLeast(0).toLong()
            val price = item.unitPrice.coerceAtLeast(0L)
            qty * price
        }
        val amountPaid = receipt.amountPaid.coerceAtLeast(0L)
        val diff = subtotal - amountPaid
        return ReceiptTotals(
            subtotal = subtotal,
            amountPaid = amountPaid,
            remainingDue = if (diff > 0L) diff else 0L,
            changeDue = if (diff < 0L) abs(diff) else 0L
        )
    }

    fun hasDeviceDetails(device: DeviceDetails): Boolean {
        return device.deviceType.isNotBlank() ||
            device.serialNumber.isNotBlank() ||
            device.complaint.isNotBlank() ||
            device.accessories.isNotBlank()
    }

    fun normalizeWhatsAppNumber(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        if (digits.isEmpty()) return ""
        return when {
            digits.startsWith("0") -> "62" + digits.drop(1)
            digits.startsWith("8") -> "62$digits"
            else -> digits
        }
    }

    fun buildWhatsAppMessage(
        receipt: ReceiptRecord,
        store: StoreProfile,
        totals: ReceiptTotals
    ): String {
        val lines = mutableListOf<String>()
        val storeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }

        lines.add("*${storeName.uppercase()}*")
        if (store.tagline.trim().isNotEmpty()) {
            lines.add(store.tagline.trim())
        }
        if (store.address.trim().isNotEmpty()) {
            lines.add(store.address.trim())
        }
        if (store.whatsapp.trim().isNotEmpty()) {
            lines.add("WA Toko: ${store.whatsapp.trim()}")
        }
        lines.add("--------------------------------")
        lines.add("*NOTA DIGITAL SERVIS & PENJUALAN*")
        lines.add("No. Nota : *${receipt.invoiceNumber}*")
        lines.add("Tanggal  : ${formatDateIndo(receipt.date)}")
        lines.add("Pelanggan: ${receipt.customerName.trim().ifEmpty { "Pelanggan Umum" }}")
        if (receipt.customerPhone.trim().isNotEmpty()) {
            lines.add("No. HP   : ${receipt.customerPhone.trim()}")
        }

        if (hasDeviceDetails(receipt.device)) {
            lines.add("")
            lines.add("*Detail Perangkat:*")
            if (receipt.device.deviceType.trim().isNotEmpty()) {
                lines.add("- Unit: ${receipt.device.deviceType.trim()}")
            }
            if (receipt.device.serialNumber.trim().isNotEmpty()) {
                lines.add("- SN: ${receipt.device.serialNumber.trim()}")
            }
            if (receipt.device.complaint.trim().isNotEmpty()) {
                lines.add("- Keluhan: ${receipt.device.complaint.trim()}")
            }
            if (receipt.device.accessories.trim().isNotEmpty()) {
                lines.add("- Kelengkapan: ${receipt.device.accessories.trim()}")
            }
        }

        lines.add("")
        lines.add("*Rincian Item & Jasa:*")
        val validItems = receipt.items.filter { it.name.isNotBlank() || it.unitPrice > 0L }
        if (validItems.isEmpty()) {
            lines.add("- (Belum ada item)")
        } else {
            validItems.forEachIndexed { index, item ->
                val sub = item.qty.coerceAtLeast(0).toLong() * item.unitPrice.coerceAtLeast(0L)
                lines.add("${index + 1}. ${item.name.trim().ifEmpty { "Item" }} (${item.category.label})")
                lines.add("   ${item.qty} x ${formatRupiah(item.unitPrice)} = *${formatRupiah(sub)}*")
            }
        }

        lines.add("--------------------------------")
        lines.add("*Total Tagihan : ${formatRupiah(totals.subtotal)}*")
        lines.add("Dibayar / DP  : ${formatRupiah(totals.amountPaid)}")
        if (totals.remainingDue > 0L) {
            lines.add("Sisa Bayar    : *${formatRupiah(totals.remainingDue)}*")
        } else if (totals.changeDue > 0L) {
            lines.add("Kembalian     : ${formatRupiah(totals.changeDue)}")
        }
        lines.add("Metode Bayar  : ${receipt.paymentMethod.label}")
        if (receipt.paymentMethod == PaymentMethod.TRANSFER && store.hasBankAccount()) {
            lines.add("Rekening Toko : ${formatStoreBankAccount(store)}")
        }
        lines.add("Status        : *${receipt.paymentStatus.label.uppercase()}*")

        if (receipt.notes.trim().isNotEmpty()) {
            lines.add("")
            lines.add("Catatan: ${receipt.notes.trim()}")
        }

        if (store.warrantyNote.trim().isNotEmpty()) {
            lines.add("")
            lines.add("_${store.warrantyNote.trim()}_")
        }

        lines.add("")
        lines.add("Terima kasih telah mempercayakan perangkat Anda kepada *$storeName*.")

        return lines.joinToString("\n")
    }

    fun formatStoreBankAccount(store: StoreProfile): String {
        val bank = store.bankName.trim()
        val number = store.bankAccountNumber.trim()
        val holder = store.bankAccountHolder.trim()
        val mainPart = listOfNotNull(
            bank.takeIf { it.isNotEmpty() },
            number.takeIf { it.isNotEmpty() }
        ).joinToString(" · ")
        return when {
            mainPart.isNotEmpty() && holder.isNotEmpty() -> "$mainPart (a.n. $holder)"
            mainPart.isNotEmpty() -> mainPart
            holder.isNotEmpty() -> "a.n. $holder"
            else -> ""
        }
    }

    fun buildStoreConfirmWhatsAppUrl(
        store: StoreProfile,
        invoiceNumber: String
    ): String {
        val inv = invoiceNumber.trim().ifEmpty { "INV-DRAFT" }
        val text = "konfirmasi invoice $inv"
        val encoded = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
        val storePhone = normalizeWhatsAppNumber(store.whatsapp)
        return if (storePhone.isNotEmpty()) {
            "https://wa.me/$storePhone?text=$encoded"
        } else {
            "https://wa.me/?text=$encoded"
        }
    }

    fun buildIntakeWhatsAppMessage(
        receipt: ReceiptRecord,
        store: StoreProfile,
        trackingUrl: String? = null
    ): String {
        val lines = mutableListOf<String>()
        val storeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }

        lines.add("*${storeName.uppercase()}*")
        if (store.tagline.trim().isNotEmpty()) {
            lines.add(store.tagline.trim())
        }
        if (store.address.trim().isNotEmpty()) {
            lines.add(store.address.trim())
        }
        if (store.whatsapp.trim().isNotEmpty()) {
            lines.add("WA Toko: ${store.whatsapp.trim()}")
        }
        lines.add("--------------------------------")
        lines.add("*TANDA TERIMA LAYANAN SERVIS*")
        lines.add("No. Nota  : *${receipt.invoiceNumber.ifBlank { "INV-DRAFT" }}*")
        lines.add("Tgl Masuk : ${formatDateIndo(receipt.date)}")
        lines.add("Pelanggan : ${receipt.customerName.trim().ifEmpty { "Pelanggan Umum" }}")
        if (receipt.customerPhone.trim().isNotEmpty()) {
            lines.add("No. HP    : ${receipt.customerPhone.trim()}")
        }
        lines.add("Status    : *${receipt.serviceStatus.label}*")

        lines.add("")
        lines.add("*Detail Unit Diterima:*")
        val hasAny = hasDeviceDetails(receipt.device)
        if (!hasAny) {
            lines.add("- (Detail perangkat belum diisi)")
        } else {
            if (receipt.device.deviceType.trim().isNotEmpty()) {
                lines.add("- Unit        : ${receipt.device.deviceType.trim()}")
            }
            if (receipt.device.serialNumber.trim().isNotEmpty()) {
                lines.add("- No. Seri/SN : ${receipt.device.serialNumber.trim()}")
            }
            if (receipt.device.complaint.trim().isNotEmpty()) {
                lines.add("- Keluhan     : ${receipt.device.complaint.trim()}")
            }
            if (receipt.device.accessories.trim().isNotEmpty()) {
                lines.add("- Kelengkapan : ${receipt.device.accessories.trim()}")
            }
        }

        if (receipt.estimatedFinish.trim().isNotEmpty()) {
            lines.add("")
            lines.add("Estimasi Selesai: *${receipt.estimatedFinish.trim()}*")
        }
        if (receipt.amountPaid > 0L) {
            lines.add("Uang Muka / DP  : *${formatRupiah(receipt.amountPaid)}* (${receipt.paymentMethod.label})")
        } else {
            lines.add("")
            lines.add("_Biaya servis akan diinformasikan setelah pengecekan teknisi._")
        }

        val publicNote = receipt.technicianNote.trim().ifEmpty { receipt.notes.trim() }
        if (publicNote.isNotEmpty()) {
            lines.add("")
            lines.add("Catatan: $publicNote")
        }

        if (!trackingUrl.isNullOrBlank()) {
            lines.add("")
            lines.add("Pantau progres servis secara realtime:")
            lines.add(trackingUrl)
        }

        if (store.warrantyNote.trim().isNotEmpty()) {
            lines.add("")
            lines.add("_${store.warrantyNote.trim()}_")
        }

        lines.add("")
        lines.add("Harap simpan tanda terima ini sebagai bukti pengambilan unit di *$storeName*.")

        return lines.joinToString("\n")
    }
}
