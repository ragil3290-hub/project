package com.example.notaservis.domain

import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.ServiceStatus
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class WarrantyCheckResult(
    val isActiveWarranty: Boolean,
    val matchedReceipt: ReceiptRecord,
    val normalizedSn: String,
    val daysElapsed: Int,
    val remainingDays: Int,
    val expiredDaysAgo: Int,
    val warrantyUntilDate: String
)

sealed interface WarrantyLookupState {
    data object Idle : WarrantyLookupState
    data object InvalidSn : WarrantyLookupState
    data class NotFound(val normalizedSn: String) : WarrantyLookupState
    data class Active(val result: WarrantyCheckResult) : WarrantyLookupState
    data class Expired(val result: WarrantyCheckResult) : WarrantyLookupState
}

object ServiceWarrantyChecker {
    const val WARRANTY_DAYS = 90

    private const val MILLIS_PER_DAY = 86_400_000L
    private val ISO_DATE_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")
    private val STRIP_REGEX = Regex("[\\s-]+")
    private val IGNORED_SN_VALUES = setOf(
        "-", "--", "NA", "N/A", "NONE", "TIDAKADA", "TIDAK ADA", "NULL", "0", "00", "000", "0000"
    )

    /**
     * Normalizes a device serial number for case-, space-, and hyphen-insensitive matching.
     * Returns empty string when the input is blank, too short, or a common placeholder.
     */
    fun normalizeSerialNumber(raw: String): String {
        val trimmedUpper = raw.trim().uppercase(Locale.US)
        if (trimmedUpper.isEmpty() || trimmedUpper in IGNORED_SN_VALUES) return ""
        val cleaned = trimmedUpper.replace(STRIP_REGEX, "")
        if (cleaned.length < 3 || cleaned in IGNORED_SN_VALUES) return ""
        return cleaned
    }

    /**
     * API 24-safe ISO YYYY-MM-DD parser returning UTC epoch day, or null if invalid.
     */
    fun parseIsoEpochDay(isoDate: String): Long? {
        val match = ISO_DATE_REGEX.matchEntire(isoDate.trim()) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31) return null

        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            isLenient = false
            set(year, month - 1, day, 0, 0, 0)
        }
        return runCatching {
            val millis = cal.timeInMillis
            millis / MILLIS_PER_DAY
        }.getOrNull()
    }

    fun addDaysIso(isoDate: String, days: Int): String {
        val epochDay = parseIsoEpochDay(isoDate) ?: return isoDate
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            timeInMillis = (epochDay + days) * MILLIS_PER_DAY
        }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    fun todayIso(): String {
        val cal = Calendar.getInstance()
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    /**
     * Checks whether a given serial number still has active 90-day service warranty
     * relative to [referenceDate] (default: today).
     */
    fun checkWarrantyBySn(
        sn: String,
        history: List<ReceiptRecord>,
        referenceDate: String = todayIso(),
        excludeReceiptId: String? = null
    ): WarrantyLookupState {
        val normalizedSn = normalizeSerialNumber(sn)
        if (normalizedSn.isEmpty()) return WarrantyLookupState.InvalidSn

        val refEpochDay = parseIsoEpochDay(referenceDate) ?: parseIsoEpochDay(todayIso()) ?: return WarrantyLookupState.NotFound(normalizedSn)

        val candidates = history
            .asSequence()
            .filter { it.id != excludeReceiptId }
            .filter { it.serviceStatus != ServiceStatus.BATAL }
            .mapNotNull { rec ->
                val recSn = normalizeSerialNumber(rec.device.serialNumber)
                if (recSn != normalizedSn) return@mapNotNull null
                val epochDay = parseIsoEpochDay(rec.date) ?: return@mapNotNull null
                Triple(rec, epochDay, rec.createdAt)
            }
            .toList()

        if (candidates.isEmpty()) return WarrantyLookupState.NotFound(normalizedSn)

        val eligiblePast = candidates.filter { it.second <= refEpochDay }
        val chosen = (if (eligiblePast.isNotEmpty()) eligiblePast else candidates)
            .maxWithOrNull(compareBy<Triple<ReceiptRecord, Long, Long>> { it.second }.thenBy { it.third })
            ?: return WarrantyLookupState.NotFound(normalizedSn)

        val matched = chosen.first
        val issueEpochDay = chosen.second
        val daysElapsed = (refEpochDay - issueEpochDay).toInt().coerceAtLeast(0)
        val warrantyUntilDate = addDaysIso(matched.date, WARRANTY_DAYS)
        val isActive = daysElapsed < WARRANTY_DAYS

        val result = WarrantyCheckResult(
            isActiveWarranty = isActive,
            matchedReceipt = matched,
            normalizedSn = normalizedSn,
            daysElapsed = daysElapsed,
            remainingDays = if (isActive) WARRANTY_DAYS - daysElapsed else 0,
            expiredDaysAgo = if (isActive) 0 else daysElapsed - WARRANTY_DAYS,
            warrantyUntilDate = warrantyUntilDate
        )
        return if (isActive) WarrantyLookupState.Active(result) else WarrantyLookupState.Expired(result)
    }

    /**
     * Finds receipts in [history] whose serial number matches an earlier non-cancelled receipt
     * issued strictly less than [WARRANTY_DAYS] days prior.
     */
    fun findActiveWarrantyForReceipts(history: List<ReceiptRecord>): Map<String, WarrantyCheckResult> {
        val grouped = mutableMapOf<String, MutableList<Pair<ReceiptRecord, Long>>>()
        for (rec in history) {
            if (rec.serviceStatus == ServiceStatus.BATAL) continue
            val sn = normalizeSerialNumber(rec.device.serialNumber)
            if (sn.isEmpty()) continue
            val epochDay = parseIsoEpochDay(rec.date) ?: continue
            grouped.getOrPut(sn) { mutableListOf() }.add(rec to epochDay)
        }

        val activeMap = mutableMapOf<String, WarrantyCheckResult>()
        for ((sn, entries) in grouped) {
            if (entries.size < 2) continue
            val sorted = entries.sortedWith(
                compareBy<Pair<ReceiptRecord, Long>> { it.second }.thenBy { it.first.createdAt }
            )
            for (i in 1 until sorted.size) {
                val (current, curDay) = sorted[i]
                val (previous, prevDay) = sorted[i - 1]
                val daysElapsed = (curDay - prevDay).toInt()
                if (daysElapsed in 0 until WARRANTY_DAYS) {
                    activeMap[current.id] = WarrantyCheckResult(
                        isActiveWarranty = true,
                        matchedReceipt = previous,
                        normalizedSn = sn,
                        daysElapsed = daysElapsed,
                        remainingDays = WARRANTY_DAYS - daysElapsed,
                        expiredDaysAgo = 0,
                        warrantyUntilDate = addDaysIso(previous.date, WARRANTY_DAYS)
                    )
                }
            }
        }
        return activeMap
    }
}
