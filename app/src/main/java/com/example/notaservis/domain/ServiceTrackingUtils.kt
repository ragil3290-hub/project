package com.example.notaservis.domain

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.ServiceStatus
import com.example.notaservis.data.model.ServiceTimelineEntry
import com.example.notaservis.data.model.StoreProfile
import java.security.MessageDigest

object ServiceTrackingUtils {
    private const val MAX_TIMELINE_ENTRIES = 20

    /**
     * Normalizes Indonesian WhatsApp numbers into digits starting with 62 (e.g. 6281234567890).
     * Returns empty string if input has too few digits to be a valid phone number.
     */
    fun normalizeWhatsAppNumber(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        if (digits.length < 8) return ""
        return when {
            digits.startsWith("62") -> digits
            digits.startsWith("0") -> "62" + digits.drop(1)
            digits.startsWith("8") -> "62$digits"
            else -> digits
        }
    }

    fun sha256Hex(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    fun computeStoreScope(ownerUid: String): String {
        return sha256Hex(ownerUid.trim()).take(12)
    }

    /**
     * Deterministic tracking document key matching firestore.rules:
     * ^trk_[a-f0-9]{12}_[a-f0-9]{32}$
     */
    fun computeTrackingKey(ownerUid: String, rawPhone: String): String? {
        val normalizedPhone = normalizeWhatsAppNumber(rawPhone)
        if (ownerUid.isBlank() || normalizedPhone.isEmpty()) return null
        val storeScope = computeStoreScope(ownerUid)
        val phoneHash = sha256Hex("$storeScope:$normalizedPhone").take(32)
        return "trk_${storeScope}_$phoneHash"
    }

    /**
     * Masks customer name for public display (e.g. "Budi Santoso" -> "B*** S***").
     */
    fun maskCustomerName(rawName: String): String {
        val cleaned = rawName.trim()
        if (cleaned.isEmpty()) return "Pelanggan"
        return cleaned.split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(4)
            .joinToString(" ") { part ->
                if (part.length <= 1) "${part}*"
                else part.first() + "*".repeat((part.length - 1).coerceAtMost(4))
            }
            .take(80)
    }

    fun appendTimelineIfChanged(
        current: List<ServiceTimelineEntry>,
        newStatus: ServiceStatus,
        note: String,
        timestamp: Long = System.currentTimeMillis()
    ): List<ServiceTimelineEntry> {
        val cleanNote = note.trim().take(300)
        val last = current.lastOrNull()
        val next = if (last != null && last.status == newStatus.name && last.note == cleanNote) {
            current
        } else {
            current + ServiceTimelineEntry(
                status = newStatus.name,
                note = cleanNote,
                at = timestamp
            )
        }
        return next.takeLast(MAX_TIMELINE_ENTRIES)
    }

    /**
     * Builds GitHub Pages customer live tracking URL from store.githubRepo (e.g. ragil3290-hub/project).
     */
    fun buildTrackingBaseUrl(store: StoreProfile): String {
        val repo = store.githubRepo.trim().ifEmpty { StoreProfile.DEFAULT_GITHUB_REPO }
        val parts = repo.split("/").filter { it.isNotBlank() }
        return if (parts.size >= 2) {
            val owner = parts[0].lowercase()
            val name = parts[1]
            "https://$owner.github.io/$name/track.html"
        } else {
            "https://ragil3290-hub.github.io/project/track.html"
        }
    }

    fun buildTrackingUrl(
        store: StoreProfile,
        ownerUid: String?,
        customerPhone: String
    ): String {
        val base = buildTrackingBaseUrl(store)
        val normPhone = normalizeWhatsAppNumber(customerPhone)
        val params = mutableListOf<String>()
        if (!ownerUid.isNullOrBlank()) {
            params.add("t=${Uri.encode(computeStoreScope(ownerUid))}")
        }
        if (normPhone.isNotEmpty()) {
            params.add("wa=${Uri.encode(normPhone)}")
        }
        return if (params.isEmpty()) base else "$base?${params.joinToString("&")}"
    }

    fun copyTrackingLink(
        context: Context,
        store: StoreProfile,
        ownerUid: String?,
        customerPhone: String
    ): String {
        val url = buildTrackingUrl(store, ownerUid, customerPhone)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Link Progres Servis", url))
        return url
    }

    fun shareTrackingLinkViaWhatsApp(
        context: Context,
        record: ReceiptRecord,
        store: StoreProfile,
        ownerUid: String?
    ): Result<Unit> {
        val normPhone = normalizeWhatsAppNumber(record.customerPhone)
        if (normPhone.isEmpty()) {
            return Result.failure(IllegalArgumentException("Isi nomor WhatsApp pelanggan terlebih dahulu."))
        }
        val url = buildTrackingUrl(store, ownerUid, normPhone)
        val storeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }
        val unitLabel = record.device.deviceType.trim().ifEmpty { "Unit Servis" }
        val noteLine = if (record.technicianNote.trim().isNotEmpty()) {
            "\nCatatan teknisi: ${record.technicianNote.trim()}"
        } else ""
        val etaLine = if (record.estimatedFinish.trim().isNotEmpty()) {
            "\nEstimasi selesai: ${record.estimatedFinish.trim()}"
        } else ""
        val message = buildString {
            append("Halo ${record.customerName.trim().ifEmpty { "Kak" }},\n")
            append("Berikut status terbaru servis Anda di *$storeName*:\n\n")
            append("No. Nota: ${record.invoiceNumber}\n")
            append("Unit: $unitLabel\n")
            append("Status: *${record.serviceStatus.label}* (${record.progressPercent}%)")
            append(etaLine)
            append(noteLine)
            append("\n\nPantau progres secara realtime di sini:\n$url")
        }
        return runCatching {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://wa.me/$normPhone?text=${Uri.encode(message)}")
            )
            context.startActivity(intent)
        }
    }
}
