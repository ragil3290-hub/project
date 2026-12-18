package com.example.notaservis.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notaservis.data.model.ExpenseCategory
import com.example.notaservis.data.model.ExpenseRecord
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.BookkeepingCategoryFilter
import com.example.notaservis.domain.BookkeepingEngine
import com.example.notaservis.domain.BookkeepingRow
import com.example.notaservis.domain.ReceiptFormatters
import com.example.notaservis.ui.components.AddExpenseDialog
import com.example.notaservis.ui.components.BookkeepingDatePickerDialog
import com.example.notaservis.ui.components.ExcelExportDialog
import com.example.notaservis.ui.components.PaymentStatusBadge
import com.example.notaservis.ui.theme.AppColors
import com.example.notaservis.ui.theme.JetBrainsMonoFamily
import com.example.notaservis.util.ExcelExportResult
import com.example.notaservis.util.ExcelExporter
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private enum class DatePreset(val label: String) {
    ALL("Semua Waktu"),
    TODAY("Hari Ini"),
    LAST_7_DAYS("7 Hari"),
    THIS_MONTH("Bulan Ini")
}

private enum class ActiveDateTarget {
    START,
    END
}

@Composable
fun BookkeepingScreen(
    receipts: List<ReceiptRecord>,
    expenses: List<ExpenseRecord>,
    store: StoreProfile,
    onAddExpense: (date: String, title: String, category: ExpenseCategory, amount: Long, notes: String) -> Unit,
    onDeleteExpense: (String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var startDate by remember { mutableStateOf("") }
    var endDate by remember { mutableStateOf("") }
    var activePreset by remember { mutableStateOf(DatePreset.ALL) }
    var categoryFilter by remember { mutableStateOf(BookkeepingCategoryFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    var datePickerTarget by remember { mutableStateOf<ActiveDateTarget?>(null) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var lastExportResult by remember { mutableStateOf<ExcelExportResult?>(null) }
    var confirmDeleteExpenseId by remember { mutableStateOf<String?>(null) }

    val report = remember(receipts, expenses, startDate, endDate, categoryFilter, searchQuery) {
        BookkeepingEngine.buildReport(
            receipts = receipts,
            expenses = expenses,
            startDate = startDate,
            endDate = endDate,
            categoryFilter = categoryFilter,
            query = searchQuery
        )
    }

    val filterDescription = remember(startDate, endDate, categoryFilter, searchQuery) {
        val dateText = when {
            startDate.isNotEmpty() && endDate.isNotEmpty() -> "$startDate s/d $endDate"
            startDate.isNotEmpty() -> "Mulai $startDate"
            endDate.isNotEmpty() -> "Sampai $endDate"
            else -> "Semua Tanggal"
        }
        val queryText = if (searchQuery.isNotBlank()) " | Pencarian: ${searchQuery.trim()}" else ""
        "$dateText | Kategori: ${categoryFilter.label}$queryText"
    }

    datePickerTarget?.let { target ->
        val initial = if (target == ActiveDateTarget.START) startDate else endDate
        BookkeepingDatePickerDialog(
            initialDate = initial,
            onDismiss = { datePickerTarget = null },
            onDateSelected = { selected ->
                if (target == ActiveDateTarget.START) {
                    startDate = selected
                    if (endDate.isNotEmpty() && endDate < selected) {
                        endDate = selected
                    }
                } else {
                    endDate = selected
                    if (startDate.isNotEmpty() && startDate > selected) {
                        startDate = selected
                    }
                }
                activePreset = DatePreset.ALL
            }
        )
    }

    if (showAddExpenseDialog) {
        AddExpenseDialog(
            onDismiss = { showAddExpenseDialog = false },
            onSave = onAddExpense
        )
    }

    if (showExportDialog) {
        ExcelExportDialog(
            transactionCount = report.rows.size,
            expenseCount = report.expenses.size,
            exportResult = lastExportResult,
            isExporting = isExporting,
            onDismiss = {
                showExportDialog = false
                lastExportResult = null
            },
            onSelectFormat = { format ->
                if (isExporting) return@ExcelExportDialog
                scope.launch {
                    isExporting = true
                    runCatching {
                        ExcelExporter.exportBookkeepingFile(
                            context = context,
                            report = report,
                            store = store,
                            filterDescription = filterDescription,
                            format = format
                        )
                    }.onSuccess { res ->
                        lastExportResult = res
                        onNotify(res.message)
                    }.onFailure { err ->
                        onNotify("Gagal mengekspor laporan: ${err.message ?: "kesalahan tidak diketahui"}")
                    }
                    isExporting = false
                }
            },
            onShareResult = { res ->
                runCatching {
                    ExcelExporter.launchShareExcelIntent(context, res)
                }.onFailure {
                    onNotify("Tidak ada aplikasi untuk membagikan file ini.")
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header & Quick Action Bar
        item {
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PEMBUKUAN & LAPORAN KEUANGAN",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                color = AppColors.Sky400
                            )
                            Text(
                                text = ReceiptFormatters.formatRupiah(report.summary.netIncome),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White
                            )
                            Text(
                                text = "Pendapatan Bersih (Omzet ${ReceiptFormatters.formatRupiah(report.summary.grossTurnover)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                        ) {
                            Text(
                                text = "${report.summary.transactionCount} Nota",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                lastExportResult = null
                                showExportDialog = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_excel_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Emerald600,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Export ke Excel",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { showAddExpenseDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("add_expense_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color.White,
                                containerColor = Color.White.copy(alpha = 0.08f)
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Pengeluaran",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 4 Financial Summary Cards (2x2 Grid)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BookkeepingSummaryCard(
                        title = "Pemasukan Servis",
                        amount = report.summary.serviceIncome,
                        icon = Icons.Default.Build,
                        accentColor = AppColors.Blue700,
                        containerBg = AppColors.Blue50,
                        modifier = Modifier.weight(1f)
                    )
                    BookkeepingSummaryCard(
                        title = "Pemasukan Penjualan",
                        amount = report.summary.salesIncome,
                        icon = Icons.Default.PointOfSale,
                        accentColor = AppColors.Emerald700,
                        containerBg = AppColors.Emerald50,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BookkeepingSummaryCard(
                        title = "Pengeluaran / Modal",
                        amount = report.summary.totalExpense,
                        icon = Icons.Default.MoneyOff,
                        accentColor = AppColors.Amber700,
                        containerBg = AppColors.Amber50,
                        modifier = Modifier.weight(1f)
                    )
                    BookkeepingSummaryCard(
                        title = "Omzet Keseluruhan",
                        amount = report.summary.grossTurnover,
                        icon = Icons.Default.TrendingUp,
                        accentColor = AppColors.Slate900,
                        containerBg = AppColors.Slate100,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Filters Card: Date Range + Category + Customer Name/Phone Search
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
                    Text(
                        text = "Filter Laporan",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = AppColors.Slate900
                    )

                    // Quick Date Presets
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DatePreset.entries.forEach { preset ->
                            val selected = activePreset == preset &&
                                (preset != DatePreset.ALL || (startDate.isEmpty() && endDate.isEmpty()))
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        activePreset = preset
                                        val (s, e) = resolvePresetDates(preset)
                                        startDate = s
                                        endDate = e
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) AppColors.Blue50 else AppColors.Slate100,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) AppColors.Blue300 else AppColors.Slate200
                                )
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) AppColors.Blue700 else AppColors.Slate700
                                    )
                                }
                            }
                        }
                    }

                    // Date Range Picker Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DateRangeFieldButton(
                            label = "Dari Tanggal",
                            dateValue = startDate,
                            onClick = { datePickerTarget = ActiveDateTarget.START },
                            onClear = if (startDate.isNotEmpty()) {
                                {
                                    startDate = ""
                                    activePreset = DatePreset.ALL
                                }
                            } else null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_start_date_button")
                        )
                        DateRangeFieldButton(
                            label = "Sampai Tanggal",
                            dateValue = endDate,
                            onClick = { datePickerTarget = ActiveDateTarget.END },
                            onClear = if (endDate.isNotEmpty()) {
                                {
                                    endDate = ""
                                    activePreset = DatePreset.ALL
                                }
                            } else null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_end_date_button")
                        )
                    }

                    // Customer Name / Phone / Invoice Filter
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                "Filter nama pelanggan, nomor HP, atau no. nota...",
                                color = AppColors.Slate400,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Filter nama atau nomor HP",
                                tint = AppColors.Blue700
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Bersihkan filter",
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
                            .testTag("bookkeeping_search_input")
                    )

                    // Category Segmented Selector
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppColors.Slate100)
                            .padding(4.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BookkeepingCategoryFilter.entries.forEach { cat ->
                            val selected = categoryFilter == cat
                            Surface(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { categoryFilter = cat }
                                    .testTag("bookkeeping_cat_${cat.name.lowercase()}"),
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) Color.White else Color.Transparent,
                                shadowElevation = if (selected) 1.dp else 0.dp
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = cat.label,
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

        // Transaction Details Table
        item {
            BookkeepingTransactionsTable(
                rows = report.rows,
                grossTurnover = report.summary.grossTurnover
            )
        }

        // Operational Expenses Section
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Pengeluaran Operasional (${report.expenses.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = AppColors.Slate900
                    )
                    Text(
                        text = "Total: ${ReceiptFormatters.formatRupiah(report.summary.totalExpense)}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFamily
                        ),
                        color = AppColors.Amber700
                    )
                }

                OutlinedButton(
                    onClick = { showAddExpenseDialog = true },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AppColors.Blue200)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = AppColors.Blue700,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Catat",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppColors.Blue700
                    )
                }
            }
        }

        if (report.expenses.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, AppColors.Slate200)
                ) {
                    Text(
                        text = "Belum ada pengeluaran operasional pada periode/filter ini. Ketuk \"+ Catat\" untuk menambahkan pengeluaran modal atau operasional toko.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Slate500,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    )
                }
            }
        } else {
            items(report.expenses, key = { it.id }) { expense ->
                ExpenseRecordCard(
                    expense = expense,
                    isDeleting = confirmDeleteExpenseId == expense.id,
                    onRequestDelete = { confirmDeleteExpenseId = expense.id },
                    onConfirmDelete = {
                        onDeleteExpense(expense.id)
                        confirmDeleteExpenseId = null
                    },
                    onCancelDelete = { confirmDeleteExpenseId = null }
                )
            }
        }
    }
}

@Composable
private fun BookkeepingSummaryCard(
    title: String,
    amount: Long,
    icon: ImageVector,
    accentColor: Color,
    containerBg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Slate200),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = containerBg,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = AppColors.Slate600,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = ReceiptFormatters.formatRupiah(amount),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DateRangeFieldButton(
    label: String,
    dateValue: String,
    onClick: () -> Unit,
    onClear: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = AppColors.Slate50,
        border = BorderStroke(1.dp, AppColors.Slate200)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CalendarToday,
                    contentDescription = label,
                    tint = AppColors.Blue700,
                    modifier = Modifier.size(15.dp)
                )
                Column {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = AppColors.Slate500
                    )
                    Text(
                        text = if (dateValue.isEmpty()) "Semua" else dateValue,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = AppColors.Slate900,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onClear != null) {
                IconButton(
                    onClick = onClear
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Hapus $label",
                        tint = AppColors.Slate500,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BookkeepingTransactionsTable(
    rows: List<BookkeepingRow>,
    grossTurnover: Long
) {
    val hScroll = rememberScrollState()

    val wDate = 96.dp
    val wInvoice = 134.dp
    val wCustomer = 148.dp
    val wType = 126.dp
    val wDetails = 220.dp
    val wMethod = 104.dp
    val wAmount = 132.dp

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Slate200),
        shadowElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tabel Rincian Transaksi",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = AppColors.Slate900
                )
                Text(
                    text = "Geser kanan ↔",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppColors.Slate500
                )
            }

            if (rows.isEmpty()) {
                HorizontalDivider(color = AppColors.Slate200)
                Text(
                    text = "Belum ada transaksi yang sesuai dengan filter rentang tanggal, kategori, atau pelanggan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Slate500,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScroll)
                ) {
                    // Header Row
                    Row(
                        modifier = Modifier
                            .background(AppColors.Slate900)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TableHeaderCell("Tanggal", wDate)
                        TableHeaderCell("No. Nota", wInvoice)
                        TableHeaderCell("Nama Pelanggan", wCustomer)
                        TableHeaderCell("Jenis", wType)
                        TableHeaderCell("Rincian Item / Keluhan", wDetails)
                        TableHeaderCell("Metode", wMethod)
                        TableHeaderCell("Total Nominal", wAmount, alignEnd = true)
                    }

                    // Data Rows
                    rows.forEachIndexed { index, row ->
                        val rowBg = if (index % 2 == 1) AppColors.Slate50 else Color.White
                        Row(
                            modifier = Modifier
                                .background(rowBg)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = row.date,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = AppColors.Slate700,
                                modifier = Modifier.width(wDate)
                            )
                            Text(
                                text = row.invoiceNumber,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = AppColors.Blue700,
                                modifier = Modifier.width(wInvoice),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Column(modifier = Modifier.width(wCustomer)) {
                                Text(
                                    text = row.customerName,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = AppColors.Slate900,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (row.customerPhone != "-") {
                                    Text(
                                        text = row.customerPhone,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily
                                        ),
                                        color = AppColors.Slate500,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = row.transactionTypeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Slate800,
                                modifier = Modifier.width(wType),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = row.detailsSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Slate600,
                                modifier = Modifier
                                    .width(wDetails)
                                    .padding(end = 8.dp),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Column(
                                modifier = Modifier.width(wMethod),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = row.paymentMethodLabel,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = AppColors.Slate800
                                )
                                PaymentStatusBadge(status = row.paymentStatus)
                            }
                            Text(
                                text = ReceiptFormatters.formatRupiah(row.totalAmount),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.Bold
                                ),
                                color = AppColors.Slate900,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(wAmount)
                            )
                        }
                        HorizontalDivider(color = AppColors.Slate100)
                    }

                    // Table Bottom TOTAL Row
                    Row(
                        modifier = Modifier
                            .background(AppColors.Blue50)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TOTAL PEMASUKAN (${rows.size} TRANSAKSI)",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = AppColors.Blue900,
                            modifier = Modifier.width(wDate + wInvoice + wCustomer + wType + wDetails + wMethod)
                        )
                        Text(
                            text = ReceiptFormatters.formatRupiah(grossTurnover),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.Bold
                            ),
                            color = AppColors.Blue800,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(wAmount)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TableHeaderCell(
    text: String,
    width: Dp,
    alignEnd: Boolean = false
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = Color.White,
        textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        modifier = Modifier.width(width)
    )
}

@Composable
private fun ExpenseRecordCard(
    expense: ExpenseRecord,
    isDeleting: Boolean,
    onRequestDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Slate200),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        text = expense.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = AppColors.Slate900
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = AppColors.Amber50,
                            border = BorderStroke(1.dp, AppColors.Amber200)
                        ) {
                            Text(
                                text = expense.category.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = AppColors.Amber700,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = ReceiptFormatters.formatDateIndo(expense.date),
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate500
                        )
                    }
                    if (expense.notes.isNotBlank()) {
                        Text(
                            text = expense.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate600
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "-${ReceiptFormatters.formatRupiah(expense.amount)}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.Bold
                        ),
                        color = AppColors.Amber700
                    )
                    if (!isDeleting) {
                        IconButton(onClick = onRequestDelete) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Hapus pengeluaran",
                                tint = AppColors.Red600,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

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
            }
        }
    }
}

private fun resolvePresetDates(preset: DatePreset): Pair<String, String> {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val cal = Calendar.getInstance()
    val today = sdf.format(cal.time)
    return when (preset) {
        DatePreset.ALL -> "" to ""
        DatePreset.TODAY -> today to today
        DatePreset.LAST_7_DAYS -> {
            cal.add(Calendar.DAY_OF_YEAR, -6)
            sdf.format(cal.time) to today
        }
        DatePreset.THIS_MONTH -> {
            cal.set(Calendar.DAY_OF_MONTH, 1)
            sdf.format(cal.time) to today
        }
    }
}
