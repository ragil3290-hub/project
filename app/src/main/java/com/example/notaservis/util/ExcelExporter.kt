package com.example.notaservis.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.BookkeepingReport
import com.example.notaservis.domain.ReceiptFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class ExcelExportFormat(
    val extension: String,
    val mimeType: String,
    val label: String
) {
    XLS("xls", "application/vnd.ms-excel", "Excel (.xls)"),
    CSV("csv", "text/csv", "CSV Excel (.csv)")
}

data class ExcelExportResult(
    val fileName: String,
    val message: String,
    val shareUri: Uri,
    val mimeType: String
)

object ExcelExporter {

    fun defaultFileName(
        format: ExcelExportFormat,
        dateStr: String = ReceiptFormatters.getTodayDateInput()
    ): String {
        val safeDate = dateStr.trim().ifEmpty { ReceiptFormatters.getTodayDateInput() }
            .replace(Regex("[^0-9A-Za-z_-]"), "-")
        return "Laporan_Pembukuan_${safeDate}.${format.extension}"
    }

    fun buildCsvContent(
        report: BookkeepingReport,
        store: StoreProfile,
        filterDescription: String,
        generatedDate: String = ReceiptFormatters.getTodayDateInput()
    ): String {
        val storeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }
        val sb = StringBuilder()
        // UTF-8 BOM so Microsoft Excel on Windows/Android detects UTF-8 and semicolon separator reliably
        sb.append('\uFEFF')

        fun addRow(vararg cols: Any) {
            sb.append(cols.joinToString(";") { escapeCsvCell(it.toString()) })
            sb.append("\r\n")
        }

        addRow("LAPORAN PEMBUKUAN KEUANGAN", storeName)
        addRow("Filter Aktif", filterDescription)
        addRow("Tanggal Export", ReceiptFormatters.formatDateIndo(generatedDate))
        addRow("")

        addRow("RINCIAN TRANSAKSI")
        addRow(
            "No",
            "Tanggal",
            "No. Nota",
            "Nama Pelanggan",
            "No. HP",
            "Jenis Transaksi",
            "Rincian Item / Keluhan",
            "Metode Pembayaran",
            "Status",
            "Total Nominal"
        )

        report.rows.forEachIndexed { index, row ->
            addRow(
                index + 1,
                row.date,
                row.invoiceNumber,
                row.customerName,
                row.customerPhone,
                row.transactionTypeLabel,
                row.detailsSummary,
                row.paymentMethodLabel,
                row.paymentStatus.label,
                row.totalAmount
            )
        }

        if (report.expenses.isNotEmpty()) {
            addRow("")
            addRow("PENGELUARAN OPERASIONAL / MODAL")
            addRow("No", "Tanggal", "Keterangan", "Kategori", "Catatan", "Nominal")
            report.expenses.forEachIndexed { index, exp ->
                addRow(
                    index + 1,
                    exp.date,
                    exp.title,
                    exp.category.label,
                    exp.notes.ifBlank { "-" },
                    exp.amount
                )
            }
        }

        addRow("")
        addRow("RINGKASAN KEUANGAN")
        addRow("TOTAL PEMASUKAN SERVIS", "", "", "", "", "", "", "", "", report.summary.serviceIncome)
        addRow("TOTAL PEMASUKAN PENJUALAN", "", "", "", "", "", "", "", "", report.summary.salesIncome)
        addRow("TOTAL OMZET KESELURUHAN", "", "", "", "", "", "", "", "", report.summary.grossTurnover)
        addRow("TOTAL PENGELUARAN / MODAL", "", "", "", "", "", "", "", "", report.summary.totalExpense)
        addRow("TOTAL PENDAPATAN BERSIH", "", "", "", "", "", "", "", "", report.summary.netIncome)

        return sb.toString()
    }

    fun buildHtmlXlsContent(
        report: BookkeepingReport,
        store: StoreProfile,
        filterDescription: String,
        generatedDate: String = ReceiptFormatters.getTodayDateInput()
    ): String {
        val storeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }
        val sb = StringBuilder()

        sb.append(
            """
            <html xmlns:o="urn:schemas-microsoft-com:office:office"
                  xmlns:x="urn:schemas-microsoft-com:office:excel"
                  xmlns="http://www.w3.org/TR/REC-html40">
            <head>
            <meta charset="UTF-8" />
            <style>
                body { font-family: Arial, sans-serif; font-size: 11pt; color: #0F172A; }
                h2 { margin: 0 0 4px 0; color: #1E3A8A; }
                .meta { color: #475569; margin-bottom: 12px; font-size: 10pt; }
                table { border-collapse: collapse; width: 100%; margin-bottom: 18px; }
                th { background-color: #1D4ED8; color: #FFFFFF; font-weight: bold; border: 1px solid #CBD5E1; padding: 8px; text-align: left; }
                td { border: 1px solid #CBD5E1; padding: 7px 8px; vertical-align: top; }
                .num { text-align: right; mso-number-format:"\#\,\#\#0"; }
                .total-row td { background-color: #EFF6FF; font-weight: bold; color: #0F172A; border-top: 2px solid #1D4ED8; }
                .net-row td { background-color: #ECFDF5; font-weight: bold; color: #166534; border-top: 2px solid #15803D; }
                .expense-head th { background-color: #B45309; }
            </style>
            </head>
            <body>
            <h2>Laporan Pembukuan Keuangan - ${escapeHtml(storeName)}</h2>
            <div class="meta">
                Filter: ${escapeHtml(filterDescription)}<br/>
                Tanggal Export: ${escapeHtml(ReceiptFormatters.formatDateIndo(generatedDate))}
            </div>
            """.trimIndent()
        )

        sb.append(
            """
            <table>
                <thead>
                    <tr>
                        <th>No</th>
                        <th>Tanggal</th>
                        <th>No. Nota</th>
                        <th>Nama Pelanggan</th>
                        <th>No. HP</th>
                        <th>Jenis Transaksi</th>
                        <th>Rincian Item / Keluhan</th>
                        <th>Metode Pembayaran</th>
                        <th>Status</th>
                        <th>Total Nominal (Rp)</th>
                    </tr>
                </thead>
                <tbody>
            """.trimIndent()
        )

        if (report.rows.isEmpty()) {
            sb.append(
                """
                <tr>
                    <td colspan="10">Tidak ada transaksi sesuai filter aktif.</td>
                </tr>
                """.trimIndent()
            )
        } else {
            report.rows.forEachIndexed { idx, row ->
                sb.append(
                    """
                    <tr>
                        <td>${idx + 1}</td>
                        <td>${escapeHtml(row.date)}</td>
                        <td>${escapeHtml(row.invoiceNumber)}</td>
                        <td>${escapeHtml(row.customerName)}</td>
                        <td>${escapeHtml(row.customerPhone)}</td>
                        <td>${escapeHtml(row.transactionTypeLabel)}</td>
                        <td>${escapeHtml(row.detailsSummary)}</td>
                        <td>${escapeHtml(row.paymentMethodLabel)}</td>
                        <td>${escapeHtml(row.paymentStatus.label)}</td>
                        <td class="num">${row.totalAmount}</td>
                    </tr>
                    """.trimIndent()
                )
            }
        }

        sb.append(
            """
                </tbody>
                <tfoot>
                    <tr class="total-row">
                        <td colspan="9">TOTAL PEMASUKAN SERVIS</td>
                        <td class="num">${report.summary.serviceIncome}</td>
                    </tr>
                    <tr class="total-row">
                        <td colspan="9">TOTAL PEMASUKAN PENJUALAN</td>
                        <td class="num">${report.summary.salesIncome}</td>
                    </tr>
                    <tr class="total-row">
                        <td colspan="9">TOTAL OMZET KESELURUHAN</td>
                        <td class="num">${report.summary.grossTurnover}</td>
                    </tr>
                    <tr class="total-row">
                        <td colspan="9">TOTAL PENGELUARAN / MODAL</td>
                        <td class="num">${report.summary.totalExpense}</td>
                    </tr>
                    <tr class="net-row">
                        <td colspan="9">TOTAL PENDAPATAN BERSIH</td>
                        <td class="num">${report.summary.netIncome}</td>
                    </tr>
                </tfoot>
            </table>
            """.trimIndent()
        )

        if (report.expenses.isNotEmpty()) {
            sb.append(
                """
                <h3>Rincian Pengeluaran Operasional</h3>
                <table>
                    <thead class="expense-head">
                        <tr>
                            <th>No</th>
                            <th>Tanggal</th>
                            <th>Keterangan</th>
                            <th>Kategori</th>
                            <th>Catatan</th>
                            <th>Nominal (Rp)</th>
                        </tr>
                    </thead>
                    <tbody>
                """.trimIndent()
            )
            report.expenses.forEachIndexed { idx, exp ->
                sb.append(
                    """
                    <tr>
                        <td>${idx + 1}</td>
                        <td>${escapeHtml(exp.date)}</td>
                        <td>${escapeHtml(exp.title)}</td>
                        <td>${escapeHtml(exp.category.label)}</td>
                        <td>${escapeHtml(exp.notes.ifBlank { "-" })}</td>
                        <td class="num">${exp.amount}</td>
                    </tr>
                    """.trimIndent()
                )
            }
            sb.append(
                """
                    </tbody>
                    <tfoot>
                        <tr class="total-row">
                            <td colspan="5">TOTAL PENGELUARAN OPERASIONAL</td>
                            <td class="num">${report.summary.totalExpense}</td>
                        </tr>
                    </tfoot>
                </table>
                """.trimIndent()
            )
        }

        sb.append("</body></html>")
        return sb.toString()
    }

    suspend fun exportBookkeepingFile(
        context: Context,
        report: BookkeepingReport,
        store: StoreProfile,
        filterDescription: String,
        format: ExcelExportFormat
    ): ExcelExportResult = withContext(Dispatchers.IO) {
        val today = ReceiptFormatters.getTodayDateInput()
        val fileName = defaultFileName(format, today)
        val content = when (format) {
            ExcelExportFormat.CSV -> buildCsvContent(report, store, filterDescription, today)
            ExcelExportFormat.XLS -> buildHtmlXlsContent(report, store, filterDescription, today)
        }
        val bytes = content.toByteArray(Charsets.UTF_8)

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val cacheFile = File(exportDir, fileName)
        FileOutputStream(cacheFile).use { out ->
            out.write(bytes)
        }
        val shareUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            cacheFile
        )

        val savedLocationMessage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, format.mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/NotaServis")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val insertedUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (insertedUri != null) {
                resolver.openOutputStream(insertedUri)?.use { out ->
                    out.write(bytes)
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(insertedUri, values, null, null)
                "Laporan disimpan di Download/NotaServis/$fileName."
            } else {
                "File $fileName siap disimpan atau dibagikan."
            }
        } else {
            "File $fileName siap disimpan atau dibagikan."
        }

        ExcelExportResult(
            fileName = fileName,
            message = savedLocationMessage,
            shareUri = shareUri,
            mimeType = format.mimeType
        )
    }

    fun launchShareExcelIntent(context: Context, result: ExcelExportResult) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, result.shareUri)
            putExtra(Intent.EXTRA_SUBJECT, result.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Simpan atau Bagikan ${result.fileName}"))
    }

    private fun escapeCsvCell(raw: String): String {
        val cleaned = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        val needsQuotes = cleaned.contains(';') || cleaned.contains('"') || cleaned.contains(',')
        return if (needsQuotes) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else {
            cleaned
        }
    }

    private fun escapeHtml(raw: String): String {
        return raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }
}
