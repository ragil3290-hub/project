package com.example.notaservis.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class ItemCategory(val label: String) {
    SERVIS("Servis"),
    PENJUALAN_PART("Penjualan Part")
}

@Serializable
enum class PaymentStatus(val label: String) {
    LUNAS("Lunas"),
    DP("DP"),
    BELUM_LUNAS("Belum Lunas")
}

@Serializable
enum class PaymentMethod(val label: String) {
    TUNAI("Tunai"),
    TRANSFER("Transfer")
}

@Serializable
data class StoreProfile(
    val name: String = DEFAULT_NAME,
    val tagline: String = DEFAULT_TAGLINE,
    val address: String = DEFAULT_ADDRESS,
    val whatsapp: String = DEFAULT_WHATSAPP,
    val bankName: String = DEFAULT_BANK_NAME,
    val bankAccountNumber: String = DEFAULT_BANK_ACCOUNT_NUMBER,
    val bankAccountHolder: String = DEFAULT_BANK_ACCOUNT_HOLDER,
    val warrantyNote: String = DEFAULT_WARRANTY,
    val logoPath: String? = null,
    val githubRepo: String = DEFAULT_GITHUB_REPO
) {
    fun hasBankAccount(): Boolean {
        return bankName.isNotBlank() || bankAccountNumber.isNotBlank() || bankAccountHolder.isNotBlank()
    }

    companion object {
        const val DEFAULT_NAME = "Huda Instink Comp"
        const val DEFAULT_TAGLINE = "Servis Laptop, Komputer & Printer"
        const val DEFAULT_ADDRESS = "Dsn. Jati RT.001 RW.002 Ngampel Ngusikan Jombang"
        const val DEFAULT_WHATSAPP = "081359296780"
        const val DEFAULT_BANK_NAME = ""
        const val DEFAULT_BANK_ACCOUNT_NUMBER = ""
        const val DEFAULT_BANK_ACCOUNT_HOLDER = ""
        const val DEFAULT_GITHUB_REPO = "ragil3290-hub/project"
        const val DEFAULT_WARRANTY =
            "Garansi servis & sparepart berlaku sesuai kesepakatan nota (wajib menunjukkan nota ini saat klaim). Barang servis yang tidak diambil lebih dari 30 hari di luar tanggung jawab toko."

        val Default = StoreProfile()
    }
}

@Serializable
data class LineItem(
    val id: String,
    val name: String = "",
    val category: ItemCategory = ItemCategory.SERVIS,
    val qty: Int = 1,
    val unitPrice: Long = 0L
)

@Serializable
data class DeviceDetails(
    val deviceType: String = "",
    val serialNumber: String = "",
    val complaint: String = "",
    val accessories: String = ""
)

@Serializable
enum class ServiceStatus(val label: String, val defaultProgress: Int) {
    ANTRI("Unit Diterima / Antri", 15),
    PENGECEKAN("Sedang Dicek Teknisi", 35),
    MENUNGGU_PART("Menunggu Sparepart", 50),
    PROSES_SERVIS("Sedang Dikerjakan", 70),
    SIAP_DIAMBIL("Siap Diambil", 90),
    SELESAI("Sudah Diambil / Selesai", 100),
    BATAL("Servis Dibatalkan", 100)
}

@Serializable
data class ServiceTimelineEntry(
    val status: String = ServiceStatus.ANTRI.name,
    val note: String = "",
    val at: Long = System.currentTimeMillis()
)

@Serializable
data class ReceiptRecord(
    val id: String,
    val invoiceNumber: String,
    val date: String, // YYYY-MM-DD
    val customerName: String = "",
    val customerPhone: String = "",
    val device: DeviceDetails = DeviceDetails(),
    val items: List<LineItem> = emptyList(),
    val amountPaid: Long = 0L,
    val paymentMethod: PaymentMethod = PaymentMethod.TUNAI,
    val paymentStatus: PaymentStatus = PaymentStatus.BELUM_LUNAS,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val storeSnapshot: StoreProfile? = null,
    val serviceStatus: ServiceStatus = ServiceStatus.ANTRI,
    val progressPercent: Int = serviceStatus.defaultProgress,
    val technicianNote: String = "",
    val estimatedFinish: String = "",
    val serviceTimeline: List<ServiceTimelineEntry> = emptyList(),
    val trackingEnabled: Boolean = true
)

data class ReceiptTotals(
    val subtotal: Long,
    val amountPaid: Long,
    val remainingDue: Long,
    val changeDue: Long
)

@Serializable
enum class ExpenseCategory(val label: String) {
    SPAREPART("Modal / Sparepart"),
    OPERASIONAL("Operasional Toko"),
    TRANSPORT("Transport / Ongkir"),
    LAINNYA("Lainnya")
}

@Serializable
data class ExpenseRecord(
    val id: String,
    val date: String, // YYYY-MM-DD
    val title: String,
    val category: ExpenseCategory = ExpenseCategory.OPERASIONAL,
    val amount: Long,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
