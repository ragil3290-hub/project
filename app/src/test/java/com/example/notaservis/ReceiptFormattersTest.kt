package com.example.notaservis

import com.example.notaservis.data.model.DeviceDetails
import com.example.notaservis.data.model.ItemCategory
import com.example.notaservis.data.model.LineItem
import com.example.notaservis.data.model.PaymentMethod
import com.example.notaservis.data.model.PaymentStatus
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.ReceiptFormatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptFormattersTest {

    @Test
    fun formatRupiah_formatsIndonesianCurrency() {
        assertEquals("Rp 150.000", ReceiptFormatters.formatRupiah(150_000L))
        assertEquals("Rp 0", ReceiptFormatters.formatRupiah(0L))
    }

    @Test
    fun formatDateIndo_formatsMonthNames() {
        assertEquals("15 Desember 2026", ReceiptFormatters.formatDateIndo("2026-12-15"))
        assertEquals("1 Januari 2026", ReceiptFormatters.formatDateIndo("2026-01-01"))
    }

    @Test
    fun generateInvoiceNumber_incrementsSequenceForSameDate() {
        val history = listOf(
            ReceiptRecord(id = "1", invoiceNumber = "INV-20261215-001", date = "2026-12-15"),
            ReceiptRecord(id = "2", invoiceNumber = "INV-20261215-003", date = "2026-12-15")
        )
        assertEquals(
            "INV-20261215-004",
            ReceiptFormatters.generateInvoiceNumber("2026-12-15", history)
        )
        assertEquals(
            "INV-20261216-001",
            ReceiptFormatters.generateInvoiceNumber("2026-12-16", history)
        )
    }

    @Test
    fun calculateReceiptTotals_calculatesRemainingAndChange() {
        val receipt = ReceiptRecord(
            id = "r1",
            invoiceNumber = "INV-20261215-001",
            date = "2026-12-15",
            items = listOf(
                LineItem("i1", "Install OS", ItemCategory.SERVIS, 1, 100_000L),
                LineItem("i2", "SSD 512GB", ItemCategory.PENJUALAN_PART, 2, 250_000L)
            ),
            amountPaid = 400_000L,
            paymentStatus = PaymentStatus.DP
        )
        val totals = ReceiptFormatters.calculateReceiptTotals(receipt)
        assertEquals(600_000L, totals.subtotal)
        assertEquals(400_000L, totals.amountPaid)
        assertEquals(200_000L, totals.remainingDue)
        assertEquals(0L, totals.changeDue)

        val overpaid = receipt.copy(amountPaid = 650_000L, paymentStatus = PaymentStatus.LUNAS)
        val overTotals = ReceiptFormatters.calculateReceiptTotals(overpaid)
        assertEquals(0L, overTotals.remainingDue)
        assertEquals(50_000L, overTotals.changeDue)
    }

    @Test
    fun normalizeWhatsAppNumber_convertsLeadingZeroAndEight() {
        assertEquals("6281234567890", ReceiptFormatters.normalizeWhatsAppNumber("0812-3456-7890"))
        assertEquals("6281234567890", ReceiptFormatters.normalizeWhatsAppNumber("81234567890"))
        assertEquals("6281234567890", ReceiptFormatters.normalizeWhatsAppNumber("+62 812 3456 7890"))
    }

    @Test
    fun buildWhatsAppMessage_includesStoreDeviceAndItems() {
        val receipt = ReceiptRecord(
            id = "r1",
            invoiceNumber = "INV-20261215-001",
            date = "2026-12-15",
            customerName = "Budi",
            device = DeviceDetails(deviceType = "Asus Vivobook"),
            items = listOf(LineItem("i1", "Repasta", ItemCategory.SERVIS, 1, 75_000L)),
            amountPaid = 75_000L,
            paymentStatus = PaymentStatus.LUNAS
        )
        val totals = ReceiptFormatters.calculateReceiptTotals(receipt)
        val msg = ReceiptFormatters.buildWhatsAppMessage(receipt, StoreProfile.Default, totals)
        assertTrue(msg.contains("HUDA INSTINK COMP"))
        assertTrue(msg.contains("INV-20261215-001"))
        assertTrue(msg.contains("Asus Vivobook"))
        assertTrue(msg.contains("Repasta"))
        assertTrue(msg.contains("Metode Bayar  : Tunai"))
    }

    @Test
    fun formatStoreBankAccount_andTransferMessage_includeBankDetailsOnlyOnTransfer() {
        val storeWithBank = StoreProfile.Default.copy(
            bankName = "BCA",
            bankAccountNumber = "1234567890",
            bankAccountHolder = "Huda Instink"
        )
        assertTrue(storeWithBank.hasBankAccount())
        assertFalse(StoreProfile.Default.hasBankAccount())
        assertEquals(
            "BCA · 1234567890 (a.n. Huda Instink)",
            ReceiptFormatters.formatStoreBankAccount(storeWithBank)
        )

        val baseReceipt = ReceiptRecord(
            id = "r2",
            invoiceNumber = "INV-20261215-002",
            date = "2026-12-15",
            items = listOf(LineItem("i1", "Ganti LCD", ItemCategory.SERVIS, 1, 500_000L)),
            amountPaid = 500_000L,
            paymentMethod = PaymentMethod.TRANSFER,
            paymentStatus = PaymentStatus.LUNAS
        )
        val totals = ReceiptFormatters.calculateReceiptTotals(baseReceipt)
        val transferMsg = ReceiptFormatters.buildWhatsAppMessage(baseReceipt, storeWithBank, totals)
        assertTrue(transferMsg.contains("Metode Bayar  : Transfer"))
        assertTrue(transferMsg.contains("Rekening Toko : BCA · 1234567890 (a.n. Huda Instink)"))

        val cashMsg = ReceiptFormatters.buildWhatsAppMessage(
            baseReceipt.copy(paymentMethod = PaymentMethod.TUNAI),
            storeWithBank,
            totals
        )
        assertTrue(cashMsg.contains("Metode Bayar  : Tunai"))
        assertFalse(cashMsg.contains("Rekening Toko :"))
    }
}
