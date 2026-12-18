package com.example.notaservis

import com.example.notaservis.data.model.DeviceDetails
import com.example.notaservis.data.model.ExpenseCategory
import com.example.notaservis.data.model.ExpenseRecord
import com.example.notaservis.data.model.ItemCategory
import com.example.notaservis.data.model.LineItem
import com.example.notaservis.data.model.PaymentMethod
import com.example.notaservis.data.model.PaymentStatus
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.BookkeepingCategoryFilter
import com.example.notaservis.domain.BookkeepingEngine
import com.example.notaservis.util.ExcelExportFormat
import com.example.notaservis.util.ExcelExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookkeepingTest {

    private val sampleReceipts = listOf(
        ReceiptRecord(
            id = "r1",
            invoiceNumber = "INV-20261215-001",
            date = "2026-12-15",
            customerName = "Budi Santoso",
            customerPhone = "081234567890",
            device = DeviceDetails(
                deviceType = "Laptop Asus",
                complaint = "Mati total"
            ),
            items = listOf(
                LineItem("i1", "Servis Motherboard", ItemCategory.SERVIS, 1, 350_000L),
                LineItem("i2", "SSD NVMe 256GB", ItemCategory.PENJUALAN_PART, 1, 450_000L)
            ),
            amountPaid = 800_000L,
            paymentMethod = PaymentMethod.TRANSFER,
            paymentStatus = PaymentStatus.LUNAS
        ),
        ReceiptRecord(
            id = "r2",
            invoiceNumber = "INV-20261216-001",
            date = "2026-12-16",
            customerName = "Siti Aminah",
            customerPhone = "089876543210",
            device = DeviceDetails(
                deviceType = "Printer Epson",
                complaint = "Tinta macet"
            ),
            items = listOf(
                LineItem("i3", "Cleaning Head", ItemCategory.SERVIS, 1, 150_000L)
            ),
            amountPaid = 150_000L,
            paymentMethod = PaymentMethod.TUNAI,
            paymentStatus = PaymentStatus.LUNAS
        ),
        ReceiptRecord(
            id = "r3",
            invoiceNumber = "INV-20261218-001",
            date = "2026-12-18",
            customerName = "Andi Wijaya",
            customerPhone = "085511223344",
            items = listOf(
                LineItem("i4", "RAM DDR4 8GB", ItemCategory.PENJUALAN_PART, 2, 250_000L)
            ),
            amountPaid = 500_000L,
            paymentMethod = PaymentMethod.TUNAI,
            paymentStatus = PaymentStatus.LUNAS
        )
    )

    private val sampleExpenses = listOf(
        ExpenseRecord(
            id = "e1",
            date = "2026-12-15",
            title = "Beli SSD Supplier",
            category = ExpenseCategory.SPAREPART,
            amount = 300_000L,
            notes = "Stok part"
        ),
        ExpenseRecord(
            id = "e2",
            date = "2026-12-18",
            title = "Lakban & Bensin",
            category = ExpenseCategory.OPERASIONAL,
            amount = 50_000L
        )
    )

    @Test
    fun `buildReport computes totals accurately across all receipts and expenses`() {
        val report = BookkeepingEngine.buildReport(
            receipts = sampleReceipts,
            expenses = sampleExpenses
        )

        assertEquals(3, report.summary.transactionCount)
        assertEquals(2, report.summary.expenseCount)
        assertEquals(500_000L, report.summary.serviceIncome)
        assertEquals(950_000L, report.summary.salesIncome)
        assertEquals(1_450_000L, report.summary.grossTurnover)
        assertEquals(350_000L, report.summary.totalExpense)
        assertEquals(1_100_000L, report.summary.netIncome)
    }

    @Test
    fun `buildReport filters by date range category and customer phone`() {
        val rangeReport = BookkeepingEngine.buildReport(
            receipts = sampleReceipts,
            expenses = sampleExpenses,
            startDate = "2026-12-16",
            endDate = "2026-12-18"
        )
        assertEquals(2, rangeReport.summary.transactionCount)
        assertEquals(150_000L, rangeReport.summary.serviceIncome)
        assertEquals(500_000L, rangeReport.summary.salesIncome)
        assertEquals(50_000L, rangeReport.summary.totalExpense)

        val servisOnly = BookkeepingEngine.buildReport(
            receipts = sampleReceipts,
            expenses = sampleExpenses,
            categoryFilter = BookkeepingCategoryFilter.SERVIS_ONLY
        )
        assertEquals(2, servisOnly.summary.transactionCount)
        assertEquals(500_000L, servisOnly.summary.serviceIncome)
        assertEquals(0L, servisOnly.summary.salesIncome)
        assertEquals(350_000L, servisOnly.rows.first { it.id == "r1" }.totalAmount)

        val phoneFiltered = BookkeepingEngine.buildReport(
            receipts = sampleReceipts,
            expenses = sampleExpenses,
            query = "08987654"
        )
        assertEquals(1, phoneFiltered.summary.transactionCount)
        assertEquals("Siti Aminah", phoneFiltered.rows.first().customerName)
    }

    @Test
    fun `excel exporter builds filename csv with bom semicolon and xls with total rows`() {
        val report = BookkeepingEngine.buildReport(sampleReceipts, sampleExpenses)
        val csvFileName = ExcelExporter.defaultFileName(ExcelExportFormat.CSV, "2026-12-18")
        val xlsFileName = ExcelExporter.defaultFileName(ExcelExportFormat.XLS, "2026-12-18")

        assertEquals("Laporan_Pembukuan_2026-12-18.csv", csvFileName)
        assertEquals("Laporan_Pembukuan_2026-12-18.xls", xlsFileName)

        val csv = ExcelExporter.buildCsvContent(
            report = report,
            store = StoreProfile.Default,
            filterDescription = "Semua Tanggal | Kategori: Semua",
            generatedDate = "2026-12-18"
        )
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("No;Tanggal;No. Nota;Nama Pelanggan"))
        assertTrue(csv.contains("INV-20261215-001"))
        assertTrue(csv.contains("TOTAL OMZET KESELURUHAN;;;;;;;;;1450000"))
        assertTrue(csv.contains("TOTAL PENDAPATAN BERSIH;;;;;;;;;1100000"))

        val xls = ExcelExporter.buildHtmlXlsContent(
            report = report,
            store = StoreProfile.Default,
            filterDescription = "Semua Tanggal | Kategori: Semua",
            generatedDate = "2026-12-18"
        )
        assertTrue(xls.contains("<table"))
        assertTrue(xls.contains("Budi Santoso"))
        assertTrue(xls.contains("TOTAL PEMASUKAN SERVIS"))
        assertTrue(xls.contains("TOTAL PENDAPATAN BERSIH"))
    }
}
