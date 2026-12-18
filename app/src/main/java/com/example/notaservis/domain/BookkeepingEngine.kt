package com.example.notaservis.domain

import com.example.notaservis.data.model.ExpenseRecord
import com.example.notaservis.data.model.ItemCategory
import com.example.notaservis.data.model.PaymentStatus
import com.example.notaservis.data.model.ReceiptRecord

enum class BookkeepingCategoryFilter(val label: String) {
    ALL("Semua"),
    SERVIS_ONLY("Servis Saja"),
    PENJUALAN_ONLY("Penjualan Saja")
}

data class BookkeepingRow(
    val id: String,
    val date: String,
    val invoiceNumber: String,
    val customerName: String,
    val customerPhone: String,
    val transactionTypeLabel: String,
    val detailsSummary: String,
    val paymentMethodLabel: String,
    val paymentStatus: PaymentStatus,
    val serviceAmount: Long,
    val salesAmount: Long,
    val totalAmount: Long
)

data class BookkeepingSummary(
    val serviceIncome: Long,
    val salesIncome: Long,
    val totalExpense: Long,
    val grossTurnover: Long,
    val netIncome: Long,
    val transactionCount: Int,
    val expenseCount: Int
)

data class BookkeepingReport(
    val rows: List<BookkeepingRow>,
    val expenses: List<ExpenseRecord>,
    val summary: BookkeepingSummary
)

object BookkeepingEngine {

    fun buildReport(
        receipts: List<ReceiptRecord>,
        expenses: List<ExpenseRecord>,
        startDate: String = "",
        endDate: String = "",
        categoryFilter: BookkeepingCategoryFilter = BookkeepingCategoryFilter.ALL,
        query: String = ""
    ): BookkeepingReport {
        val normalizedStart = startDate.trim()
        val normalizedEnd = endDate.trim()
        val normalizedQuery = query.trim().lowercase()

        val filteredRows = receipts
            .asSequence()
            .filter { record ->
                isWithinDateRange(record.date, normalizedStart, normalizedEnd) &&
                    matchesReceiptQuery(record, normalizedQuery)
            }
            .mapNotNull { record ->
                toBookkeepingRow(record, categoryFilter)
            }
            .sortedWith(
                compareByDescending<BookkeepingRow> { it.date }
                    .thenByDescending { it.invoiceNumber }
            )
            .toList()

        val filteredExpenses = expenses
            .asSequence()
            .filter { expense ->
                isWithinDateRange(expense.date, normalizedStart, normalizedEnd) &&
                    matchesExpenseQuery(expense, normalizedQuery)
            }
            .sortedWith(
                compareByDescending<ExpenseRecord> { it.date }
                    .thenByDescending { it.createdAt }
            )
            .toList()

        val serviceIncome = filteredRows.sumOf { it.serviceAmount }
        val salesIncome = filteredRows.sumOf { it.salesAmount }
        val grossTurnover = serviceIncome + salesIncome
        val totalExpense = filteredExpenses.sumOf { it.amount.coerceAtLeast(0L) }
        val netIncome = grossTurnover - totalExpense

        return BookkeepingReport(
            rows = filteredRows,
            expenses = filteredExpenses,
            summary = BookkeepingSummary(
                serviceIncome = serviceIncome,
                salesIncome = salesIncome,
                totalExpense = totalExpense,
                grossTurnover = grossTurnover,
                netIncome = netIncome,
                transactionCount = filteredRows.size,
                expenseCount = filteredExpenses.size
            )
        )
    }

    private fun isWithinDateRange(dateStr: String, startDate: String, endDate: String): Boolean {
        val normalizedDate = dateStr.trim()
        if (normalizedDate.isEmpty()) {
            return startDate.isEmpty() && endDate.isEmpty()
        }
        if (startDate.isNotEmpty() && normalizedDate < startDate) {
            return false
        }
        if (endDate.isNotEmpty() && normalizedDate > endDate) {
            return false
        }
        return true
    }

    private fun matchesReceiptQuery(record: ReceiptRecord, q: String): Boolean {
        if (q.isEmpty()) return true
        return record.customerName.lowercase().contains(q) ||
            record.customerPhone.lowercase().contains(q) ||
            record.invoiceNumber.lowercase().contains(q)
    }

    private fun matchesExpenseQuery(expense: ExpenseRecord, q: String): Boolean {
        if (q.isEmpty()) return true
        return expense.title.lowercase().contains(q) ||
            expense.notes.lowercase().contains(q) ||
            expense.category.label.lowercase().contains(q)
    }

    private fun toBookkeepingRow(
        record: ReceiptRecord,
        categoryFilter: BookkeepingCategoryFilter
    ): BookkeepingRow? {
        val activeItems = record.items.filter { it.name.isNotBlank() || it.unitPrice > 0L }

        val relevantItems = when (categoryFilter) {
            BookkeepingCategoryFilter.ALL -> activeItems
            BookkeepingCategoryFilter.SERVIS_ONLY -> activeItems.filter { it.category == ItemCategory.SERVIS }
            BookkeepingCategoryFilter.PENJUALAN_ONLY -> activeItems.filter { it.category == ItemCategory.PENJUALAN_PART }
        }

        if (categoryFilter != BookkeepingCategoryFilter.ALL && relevantItems.isEmpty()) {
            return null
        }

        var serviceTotal = 0L
        var salesTotal = 0L
        var hasService = false
        var hasSales = false

        for (item in relevantItems) {
            val lineTotal = item.qty.coerceAtLeast(0).toLong() * item.unitPrice.coerceAtLeast(0L)
            when (item.category) {
                ItemCategory.SERVIS -> {
                    hasService = true
                    serviceTotal += lineTotal
                }
                ItemCategory.PENJUALAN_PART -> {
                    hasSales = true
                    salesTotal += lineTotal
                }
            }
        }

        val typeLabel = when {
            hasService && hasSales -> "Servis & Penjualan"
            hasService -> "Servis"
            hasSales -> "Penjualan"
            else -> if (record.device.complaint.isNotBlank() || record.device.deviceType.isNotBlank()) "Servis" else "Umum"
        }

        val itemSummary = relevantItems.joinToString(", ") { item ->
            val name = item.name.trim().ifEmpty { item.category.label }
            if (item.qty > 1) "$name (${item.qty}x)" else name
        }

        val complaintText = if (categoryFilter != BookkeepingCategoryFilter.PENJUALAN_ONLY) {
            record.device.complaint.trim()
        } else {
            ""
        }

        val details = buildList {
            if (itemSummary.isNotEmpty()) add(itemSummary)
            if (complaintText.isNotEmpty()) add("Keluhan: $complaintText")
        }.joinToString(" | ").ifEmpty { "-" }

        return BookkeepingRow(
            id = record.id,
            date = record.date,
            invoiceNumber = record.invoiceNumber,
            customerName = record.customerName.trim().ifEmpty { "Pelanggan Umum" },
            customerPhone = record.customerPhone.trim().ifEmpty { "-" },
            transactionTypeLabel = typeLabel,
            detailsSummary = details,
            paymentMethodLabel = record.paymentMethod.label,
            paymentStatus = record.paymentStatus,
            serviceAmount = serviceTotal,
            salesAmount = salesTotal,
            totalAmount = serviceTotal + salesTotal
        )
    }
}
