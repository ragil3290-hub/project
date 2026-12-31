package com.example.notaservis.data.remote

import com.example.notaservis.data.model.DeviceDetails
import com.example.notaservis.data.model.ExpenseCategory
import com.example.notaservis.data.model.ExpenseRecord
import com.example.notaservis.data.model.ItemCategory
import com.example.notaservis.data.model.LineItem
import com.example.notaservis.data.model.PaymentMethod
import com.example.notaservis.data.model.PaymentStatus
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.ServiceStatus
import com.example.notaservis.data.model.ServiceTimelineEntry
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.ServiceTrackingUtils
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

data class SyncedStoreData(
    val profile: StoreProfile,
    val clientUpdatedAt: Long
)

object CloudSyncMapper {
    private val validIdRegex = Regex("^[a-zA-Z0-9_-]{1,128}$")

    fun isValidDocId(id: String): Boolean = validIdRegex.matches(id)

    fun sanitizeDocId(rawId: String): String {
        val cleaned = rawId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(128)
        return cleaned.ifEmpty { "doc_${System.currentTimeMillis()}" }
    }

    fun receiptToMutableMap(record: ReceiptRecord): Map<String, Any> {
        val deviceMap = mapOf(
            "deviceType" to record.device.deviceType.take(200),
            "serialNumber" to record.device.serialNumber.take(120),
            "complaint" to record.device.complaint.take(1000),
            "accessories" to record.device.accessories.take(500)
        )
        val itemsList = record.items.take(100).map { item ->
            mapOf(
                "id" to item.id.take(128),
                "name" to item.name.take(200),
                "category" to item.category.name,
                "qty" to item.qty.coerceAtLeast(0),
                "unitPrice" to item.unitPrice.coerceAtLeast(0L)
            )
        }
        val timelineList = record.serviceTimeline.takeLast(20).map { entry ->
            mapOf(
                "status" to entry.status.take(40),
                "note" to entry.note.take(300),
                "at" to entry.at.coerceAtLeast(0L)
            )
        }
        return mapOf(
            "invoiceNumber" to record.invoiceNumber.take(100),
            "date" to record.date.take(20),
            "customerName" to record.customerName.take(160),
            "customerPhone" to record.customerPhone.take(50),
            "device" to deviceMap,
            "items" to itemsList,
            "amountPaid" to record.amountPaid.coerceAtLeast(0L),
            "paymentMethod" to record.paymentMethod.name,
            "paymentStatus" to record.paymentStatus.name,
            "notes" to record.notes.take(2000),
            "serviceStatus" to record.serviceStatus.name,
            "progressPercent" to record.progressPercent.coerceIn(0, 100),
            "technicianNote" to record.technicianNote.take(1000),
            "estimatedFinish" to record.estimatedFinish.take(40),
            "serviceTimeline" to timelineList,
            "trackingEnabled" to record.trackingEnabled,
            "clientUpdatedAt" to record.updatedAt.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun receiptToTrackingUnitMap(record: ReceiptRecord): Map<String, Any> {
        val timeline = record.serviceTimeline
            .ifEmpty {
                listOf(
                    ServiceTimelineEntry(
                        status = record.serviceStatus.name,
                        note = record.technicianNote.take(300),
                        at = record.updatedAt.coerceAtLeast(0L)
                    )
                )
            }
            .takeLast(10)
            .map { entry ->
                mapOf(
                    "status" to entry.status.take(40),
                    "note" to entry.note.take(300),
                    "at" to entry.at.coerceAtLeast(0L)
                )
            }
        return mapOf(
            "receiptId" to sanitizeDocId(record.id),
            "invoiceNumber" to record.invoiceNumber.take(100),
            "date" to record.date.take(20),
            "deviceType" to record.device.deviceType.trim().take(200),
            "complaint" to record.device.complaint.trim().take(400),
            "accessories" to record.device.accessories.trim().take(300),
            "serviceStatus" to record.serviceStatus.name,
            "progressPercent" to record.progressPercent.coerceIn(0, 100),
            "technicianNote" to record.technicianNote.trim().take(1000),
            "estimatedFinish" to record.estimatedFinish.trim().take(40),
            "paymentStatus" to record.paymentStatus.name,
            "timeline" to timeline,
            "unitUpdatedAt" to record.updatedAt.coerceAtLeast(0L)
        )
    }

    fun receiptToCreateMap(ownerId: String, record: ReceiptRecord): Map<String, Any> {
        return receiptToMutableMap(record) + mapOf(
            "ownerId" to ownerId,
            "createdAt" to FieldValue.serverTimestamp()
        )
    }

    fun documentToReceipt(doc: DocumentSnapshot): ReceiptRecord? {
        if (!doc.exists()) return null
        val deviceRaw = doc.get("device") as? Map<*, *>
        val device = DeviceDetails(
            deviceType = (deviceRaw?.get("deviceType") as? String).orEmpty(),
            serialNumber = (deviceRaw?.get("serialNumber") as? String).orEmpty(),
            complaint = (deviceRaw?.get("complaint") as? String).orEmpty(),
            accessories = (deviceRaw?.get("accessories") as? String).orEmpty()
        )

        val itemsRaw = doc.get("items") as? List<*>
        val items = itemsRaw.orEmpty().mapNotNull { entry ->
            val m = entry as? Map<*, *> ?: return@mapNotNull null
            val catName = (m["category"] as? String).orEmpty()
            val category = runCatching { ItemCategory.valueOf(catName) }.getOrDefault(ItemCategory.SERVIS)
            val qtyVal = (m["qty"] as? Number)?.toInt() ?: 1
            val priceVal = (m["unitPrice"] as? Number)?.toLong() ?: 0L
            LineItem(
                id = (m["id"] as? String).orEmpty().ifBlank { "item_${System.nanoTime()}" },
                name = (m["name"] as? String).orEmpty(),
                category = category,
                qty = qtyVal.coerceAtLeast(0),
                unitPrice = priceVal.coerceAtLeast(0L)
            )
        }

        val method = runCatching {
            PaymentMethod.valueOf(doc.getString("paymentMethod").orEmpty())
        }.getOrDefault(PaymentMethod.TUNAI)

        val status = runCatching {
            PaymentStatus.valueOf(doc.getString("paymentStatus").orEmpty())
        }.getOrDefault(PaymentStatus.BELUM_LUNAS)

        val serviceStatus = runCatching {
            ServiceStatus.valueOf(doc.getString("serviceStatus").orEmpty())
        }.getOrDefault(ServiceStatus.ANTRI)

        val progressPercent = (doc.getLong("progressPercent")?.toInt() ?: serviceStatus.defaultProgress)
            .coerceIn(0, 100)

        val timelineRaw = doc.get("serviceTimeline") as? List<*>
        val timeline = timelineRaw.orEmpty().mapNotNull { entry ->
            val m = entry as? Map<*, *> ?: return@mapNotNull null
            ServiceTimelineEntry(
                status = (m["status"] as? String).orEmpty().ifBlank { serviceStatus.name },
                note = (m["note"] as? String).orEmpty(),
                at = (m["at"] as? Number)?.toLong() ?: 0L
            )
        }

        val trackingEnabled = doc.getBoolean("trackingEnabled") ?: true

        val createdTs = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val updatedTs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val clientUpdatedAt = doc.getLong("clientUpdatedAt") ?: updatedTs?.toDate()?.time ?: System.currentTimeMillis()
        val createdAt = createdTs?.toDate()?.time ?: clientUpdatedAt

        return ReceiptRecord(
            id = doc.id,
            invoiceNumber = doc.getString("invoiceNumber").orEmpty(),
            date = doc.getString("date").orEmpty(),
            customerName = doc.getString("customerName").orEmpty(),
            customerPhone = doc.getString("customerPhone").orEmpty(),
            device = device,
            items = items,
            amountPaid = (doc.getLong("amountPaid") ?: 0L).coerceAtLeast(0L),
            paymentMethod = method,
            paymentStatus = status,
            notes = doc.getString("notes").orEmpty(),
            createdAt = createdAt,
            updatedAt = clientUpdatedAt,
            storeSnapshot = null,
            serviceStatus = serviceStatus,
            progressPercent = progressPercent,
            technicianNote = doc.getString("technicianNote").orEmpty(),
            estimatedFinish = doc.getString("estimatedFinish").orEmpty(),
            serviceTimeline = timeline,
            trackingEnabled = trackingEnabled
        )
    }

    fun expenseToMutableMap(record: ExpenseRecord): Map<String, Any> {
        return mapOf(
            "date" to record.date.take(20),
            "title" to record.title.trim().take(200).ifEmpty { "Pengeluaran" },
            "category" to record.category.name,
            "amount" to record.amount.coerceAtLeast(1L),
            "notes" to record.notes.take(1000),
            "clientCreatedAt" to record.createdAt.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun expenseToCreateMap(ownerId: String, record: ExpenseRecord): Map<String, Any> {
        return expenseToMutableMap(record) + mapOf(
            "ownerId" to ownerId,
            "createdAt" to FieldValue.serverTimestamp()
        )
    }

    fun documentToExpense(doc: DocumentSnapshot): ExpenseRecord? {
        if (!doc.exists()) return null
        val title = doc.getString("title")?.trim().orEmpty()
        val amount = doc.getLong("amount") ?: 0L
        if (title.isEmpty() || amount <= 0L) return null
        val category = runCatching {
            ExpenseCategory.valueOf(doc.getString("category").orEmpty())
        }.getOrDefault(ExpenseCategory.OPERASIONAL)
        val createdTs = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val clientCreatedAt = doc.getLong("clientCreatedAt") ?: createdTs?.toDate()?.time ?: System.currentTimeMillis()
        return ExpenseRecord(
            id = doc.id,
            date = doc.getString("date").orEmpty(),
            title = title,
            category = category,
            amount = amount,
            notes = doc.getString("notes").orEmpty(),
            createdAt = clientCreatedAt
        )
    }

    fun storeToMutableMap(profile: StoreProfile, clientUpdatedAt: Long): Map<String, Any> {
        return mapOf(
            "name" to profile.name.take(120),
            "tagline" to profile.tagline.take(200),
            "address" to profile.address.take(500),
            "whatsapp" to profile.whatsapp.take(50),
            "bankName" to profile.bankName.take(100),
            "bankAccountNumber" to profile.bankAccountNumber.take(80),
            "bankAccountHolder" to profile.bankAccountHolder.take(120),
            "warrantyNote" to profile.warrantyNote.take(2000),
            "githubRepo" to profile.githubRepo.take(160),
            "clientUpdatedAt" to clientUpdatedAt.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    fun storeToCreateMap(ownerId: String, profile: StoreProfile, clientUpdatedAt: Long): Map<String, Any> {
        return storeToMutableMap(profile, clientUpdatedAt) + mapOf(
            "ownerId" to ownerId,
            "createdAt" to FieldValue.serverTimestamp()
        )
    }

    fun documentToStore(doc: DocumentSnapshot): SyncedStoreData? {
        if (!doc.exists()) return null
        val updatedTs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val clientUpdatedAt = doc.getLong("clientUpdatedAt") ?: updatedTs?.toDate()?.time ?: 0L
        val profile = StoreProfile(
            name = doc.getString("name") ?: StoreProfile.DEFAULT_NAME,
            tagline = doc.getString("tagline") ?: StoreProfile.DEFAULT_TAGLINE,
            address = doc.getString("address") ?: StoreProfile.DEFAULT_ADDRESS,
            whatsapp = doc.getString("whatsapp") ?: StoreProfile.DEFAULT_WHATSAPP,
            bankName = doc.getString("bankName") ?: StoreProfile.DEFAULT_BANK_NAME,
            bankAccountNumber = doc.getString("bankAccountNumber") ?: StoreProfile.DEFAULT_BANK_ACCOUNT_NUMBER,
            bankAccountHolder = doc.getString("bankAccountHolder") ?: StoreProfile.DEFAULT_BANK_ACCOUNT_HOLDER,
            warrantyNote = doc.getString("warrantyNote") ?: StoreProfile.DEFAULT_WARRANTY,
            logoPath = null, // Preserve local logo per device
            githubRepo = doc.getString("githubRepo") ?: StoreProfile.DEFAULT_GITHUB_REPO
        )
        return SyncedStoreData(profile = profile, clientUpdatedAt = clientUpdatedAt)
    }
}
