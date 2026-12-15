package com.example.notaservis.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.notaservis.data.model.DeviceDetails
import com.example.notaservis.data.model.LineItem
import com.example.notaservis.data.model.PaymentStatus
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.StoreProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "receipts")
data class ReceiptEntity(
    @PrimaryKey val id: String,
    val invoiceNumber: String,
    val date: String,
    val customerName: String,
    val customerPhone: String,
    val deviceJson: String,
    val itemsJson: String,
    val amountPaid: Long,
    val paymentStatus: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
    val storeSnapshotJson: String?
)

@Dao
interface ReceiptDao {
    @Query("SELECT * FROM receipts ORDER BY updatedAt DESC")
    fun getAllReceipts(): Flow<List<ReceiptEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReceipt(entity: ReceiptEntity)

    @Query("DELETE FROM receipts WHERE id = :id")
    suspend fun deleteReceiptById(id: String)
}

@Database(entities = [ReceiptEntity::class], version = 1, exportSchema = false)
abstract class ReceiptDatabase : RoomDatabase() {
    abstract fun receiptDao(): ReceiptDao

    companion object {
        @Volatile
        private var INSTANCE: ReceiptDatabase? = null

        fun getInstance(context: Context): ReceiptDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ReceiptDatabase::class.java,
                    "nota_servis.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

internal object ReceiptMapper {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun toEntity(record: ReceiptRecord): ReceiptEntity {
        return ReceiptEntity(
            id = record.id,
            invoiceNumber = record.invoiceNumber,
            date = record.date,
            customerName = record.customerName,
            customerPhone = record.customerPhone,
            deviceJson = json.encodeToString(record.device),
            itemsJson = json.encodeToString(record.items),
            amountPaid = record.amountPaid,
            paymentStatus = record.paymentStatus.name,
            notes = record.notes,
            createdAt = record.createdAt,
            updatedAt = record.updatedAt,
            storeSnapshotJson = record.storeSnapshot?.let { json.encodeToString(it) }
        )
    }

    fun toDomain(entity: ReceiptEntity): ReceiptRecord {
        val device = runCatching {
            json.decodeFromString<DeviceDetails>(entity.deviceJson)
        }.getOrDefault(DeviceDetails())

        val items = runCatching {
            json.decodeFromString<List<LineItem>>(entity.itemsJson)
        }.getOrDefault(emptyList())

        val status = runCatching {
            PaymentStatus.valueOf(entity.paymentStatus)
        }.getOrDefault(PaymentStatus.BELUM_LUNAS)

        val snapshot = entity.storeSnapshotJson?.let { raw ->
            runCatching { json.decodeFromString<StoreProfile>(raw) }.getOrNull()
        }

        return ReceiptRecord(
            id = entity.id,
            invoiceNumber = entity.invoiceNumber,
            date = entity.date,
            customerName = entity.customerName,
            customerPhone = entity.customerPhone,
            device = device,
            items = items,
            amountPaid = entity.amountPaid,
            paymentStatus = status,
            notes = entity.notes,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            storeSnapshot = snapshot
        )
    }
}
