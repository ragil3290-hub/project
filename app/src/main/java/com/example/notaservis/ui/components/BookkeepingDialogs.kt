package com.example.notaservis.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.notaservis.data.model.ExpenseCategory
import com.example.notaservis.domain.ReceiptFormatters
import com.example.notaservis.ui.screens.editorFieldColors
import com.example.notaservis.ui.theme.AppColors
import com.example.notaservis.ui.theme.JetBrainsMonoFamily
import com.example.notaservis.util.ExcelExportFormat
import com.example.notaservis.util.ExcelExportResult
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookkeepingDatePickerDialog(
    initialDate: String,
    onDismiss: () -> Unit,
    onDateSelected: (String) -> Unit
) {
    val initialMillis = remember(initialDate) {
        if (initialDate.isBlank()) {
            System.currentTimeMillis()
        } else {
            runCatching {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(initialDate)?.time
            }.getOrNull() ?: System.currentTimeMillis()
        }
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }
                        onDateSelected(sdf.format(Date(millis)))
                    }
                    onDismiss()
                }
            ) {
                Text("Pilih")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddExpenseDialog(
    onDismiss: () -> Unit,
    onSave: (date: String, title: String, category: ExpenseCategory, amount: Long, notes: String) -> Unit
) {
    var date by remember { mutableStateOf(ReceiptFormatters.getTodayDateInput()) }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ExpenseCategory.SPAREPART) }
    var amountText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    val parsedAmount = ReceiptFormatters.parseNumericInput(amountText)
    val canSave = title.trim().isNotEmpty() && parsedAmount > 0L

    if (showDatePicker) {
        BookkeepingDatePickerDialog(
            initialDate = date,
            onDismiss = { showDatePicker = false },
            onDateSelected = { selected -> date = selected }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text(
                text = "Catat Pengeluaran Toko",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = AppColors.Slate900
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Catat biaya modal sparepart, perlengkapan (lakban, timah, pasta), transport, atau pengeluaran harian lainnya.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Slate600
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Tanggal Pengeluaran",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppColors.Slate700
                    )
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showDatePicker = true }
                            .testTag("expense_date_picker_button"),
                        shape = RoundedCornerShape(10.dp),
                        color = AppColors.Slate50,
                        border = BorderStroke(1.dp, AppColors.Slate300)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = "Pilih tanggal pengeluaran",
                                tint = AppColors.Blue700,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = ReceiptFormatters.formatDateIndo(date),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppColors.Slate900
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Keterangan Pengeluaran") },
                    placeholder = { Text("Contoh: Beli SSD, lakban, bensin") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = editorFieldColors(containerColor = AppColors.Slate50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_title_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Kategori",
                        style = MaterialTheme.typography.labelMedium,
                        color = AppColors.Slate700
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExpenseCategory.entries.forEach { option ->
                            val selected = category == option
                            FilterChip(
                                selected = selected,
                                onClick = { category = option },
                                label = {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AppColors.Blue50,
                                    selectedLabelColor = AppColors.Blue700
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        val digits = ReceiptFormatters.parseNumericInput(raw)
                        amountText = ReceiptFormatters.formatNumberInput(digits)
                    },
                    label = { Text("Nominal (Rp)") },
                    placeholder = { Text("Contoh: 50.000") },
                    prefix = {
                        Text(
                            text = "Rp ",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = AppColors.Slate500
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(10.dp),
                    colors = editorFieldColors(containerColor = AppColors.Slate50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_amount_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan (Opsional)") },
                    placeholder = { Text("Misal: Supplier atau nomor bon") },
                    maxLines = 2,
                    shape = RoundedCornerShape(10.dp),
                    colors = editorFieldColors(containerColor = AppColors.Slate50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(date, title, category, parsedAmount, notes)
                    onDismiss()
                },
                enabled = canSave,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_expense_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.Blue700,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Simpan", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Batal", color = AppColors.Slate600)
            }
        }
    )
}

@Composable
fun ExcelExportDialog(
    transactionCount: Int,
    expenseCount: Int,
    exportResult: ExcelExportResult?,
    isExporting: Boolean,
    onDismiss: () -> Unit,
    onSelectFormat: (ExcelExportFormat) -> Unit,
    onShareResult: (ExcelExportResult) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text(
                text = if (exportResult == null) "Export Pembukuan ke Excel" else "Laporan Siap",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = AppColors.Slate900
            )
        },
        text = {
            if (exportResult == null) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Menyertakan $transactionCount transaksi dan $expenseCount pengeluaran sesuai filter aktif. Berjalan 100% offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Slate600
                    )

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isExporting) {
                                onSelectFormat(ExcelExportFormat.XLS)
                            }
                            .testTag("export_xls_option"),
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Emerald50,
                        border = BorderStroke(1.dp, AppColors.Emerald200)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.TableChart,
                                contentDescription = null,
                                tint = AppColors.Emerald700,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Format Excel (.xls)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AppColors.Emerald800
                                )
                                Text(
                                    text = "Tabel rapi dengan header & baris TOTAL otomatis",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.Emerald700
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !isExporting) {
                                onSelectFormat(ExcelExportFormat.CSV)
                            }
                            .testTag("export_csv_option"),
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Blue50,
                        border = BorderStroke(1.dp, AppColors.Blue200)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = AppColors.Blue700,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Format CSV Excel (.csv)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AppColors.Blue800
                                )
                                Text(
                                    text = "Pemisah titik koma (;) khusus Excel Indonesia",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.Blue700
                                )
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = AppColors.Emerald700,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = exportResult.fileName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = AppColors.Slate900
                        )
                    }
                    Text(
                        text = exportResult.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Slate600
                    )
                    Button(
                        onClick = { onShareResult(exportResult) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("share_exported_excel_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Blue700,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Bagikan / Buka di Excel", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        },
        confirmButton = {
            if (exportResult != null) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AppColors.Slate200)
                ) {
                    Text("Tutup")
                }
            }
        },
        dismissButton = {
            if (exportResult == null) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal", color = AppColors.Slate600)
                }
            }
        }
    )
}
