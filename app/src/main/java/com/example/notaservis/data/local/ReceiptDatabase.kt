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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.notaservis.data.model.DeviceDetails
import com.example.notaservis.data.model.ExpenseCategory
import com.example.notaservis.data.model.ExpenseRecord
import com.example.notaservis.data.model.LineItem
import com.example.notaservis.data.model.PaymentMethod
import com.example.notaservis.data.model.PaymentStatus
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.ServiceStatus
import com.example.notaservis.data.model.ServiceTimelineEntry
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
    val paymentMethod: String = PaymentMethod.TUNAI.name,
    val paymentStatus: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
    val storeSnapshotJson: String?,
    val serviceStatus: String = ServiceStatus.ANTRI.name,
    val progressPercent: Int = ServiceStatus.ANTRI.defaultProgress,
    val technicianNote: String = "",
    val estimatedFinish: String = "",
    val serviceTimelineJson: String = "[]",
    val trackingEnabled: Int = 1
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val date: String,
    val title: String,
    val category: String,
    val amount: Long,
    val notes: String,
    val createdAt: Long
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

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY date DESC, createdAt DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpense(entity: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: String)
}

@Database(
    entities = [ReceiptEntity::class, ExpenseEntity::class],
    version = 3,
    exportSchema = false
)
abstract class ReceiptDatabase : RoomDatabase() {
    abstract fun receiptDao(): ReceiptDao
    abstract fun expenseDao(): ExpenseDao

    companion object {
        @Volatile
        private var INSTANCE: ReceiptDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE receipts ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT 'TUNAI'"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS expenses (
                        id TEXT NOT NULL PRIMARY KEY,
                        date TEXT NOT NULL,
                        title TEXT NOT NULL,
                        category TEXT NOT NULL,
                        amount INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE receipts ADD COLUMN serviceStatus TEXT NOT NULL DEFAULT 'ANTRI'")
                db.execSQL("ALTER TABLE receipts ADD COLUMN progressPercent INTEGER NOT NULL DEFAULT 15")
                db.execSQL("ALTER TABLE receipts ADD COLUMN technicianNote TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE receipts ADD COLUMN estimatedFinish TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE receipts ADD COLUMN serviceTimelineJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE receipts ADD COLUMN trackingEnabled INTEGER NOT NULL DEFAULT 1")
            }
        }

        fun getInstance(context: Context): ReceiptDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ReceiptDatabase::class.java,
                    "nota_servis.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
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
            paymentMethod = record.paymentMethod.name,
            paymentStatus = record.paymentStatus.name,
            notes = record.notes,
            createdAt = record.createdAt,
            updatedAt = record.updatedAt,
            storeSnapshotJson = record.storeSnapshot?.let { json.encodeToString(it) },
            serviceStatus = record.serviceStatus.name,
            progressPercent = record.progressPercent.coerceIn(0, 100),
            technicianNote = record.technicianNote,
            estimatedFinish = record.estimatedFinish,
            serviceTimelineJson = json.encodeToString(record.serviceTimeline),
            trackingEnabled = if (record.trackingEnabled) 1 else 0
        )
    }

    fun toDomain(entity: ReceiptEntity): ReceiptRecord {
        val device = runCatching {
            json.decodeFromString<DeviceDetails>(entity.deviceJson)
        }.getOrDefault(DeviceDetails())

        val items = runCatching {
            json.decodeFromString<List<LineItem>>(entity.itemsJson)
        }.getOrDefault(emptyList())

        val method = runCatching {
            PaymentMethod.valueOf(entity.paymentMethod)
        }.getOrDefault(PaymentMethod.TUNAI)

        val status = runCatching {
            PaymentStatus.valueOf(entity.paymentStatus)
        }.getOrDefault(PaymentStatus.BELUM_LUNAS)

        val serviceStatus = runCatching {
            ServiceStatus.valueOf(entity.serviceStatus)
        }.getOrDefault(ServiceStatus.ANTRI)

        val timeline = runCatching {
            json.decodeFromString<List<ServiceTimelineEntry>>(entity.serviceTimelineJson)
        }.getOrDefault(emptyList())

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
            paymentMethod = method,
            paymentStatus = status,
            notes = entity.notes,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
            storeSnapshot = snapshot,
            serviceStatus = serviceStatus,
            progressPercent = entity.progressPercent.coerceIn(0, 100),
            technicianNote = entity.technicianNote,
            estimatedFinish = entity.estimatedFinish,
            serviceTimeline = timeline,
            trackingEnabled = entity.trackingEnabled != 0
        )
    }
}

internal object ExpenseMapper {
    fun toEntity(record: ExpenseRecord): ExpenseEntity {
        return ExpenseEntity(
            id = record.id,
            date = record.date,
            title = record.title,
            category = record.category.name,
            amount = record.amount,
            notes = record.notes,
            createdAt = record.createdAt
        )
    }

    fun toDomain(entity: ExpenseEntity): ExpenseRecord {
        val category = runCatching {
            ExpenseCategory.valueOf(entity.category)
        }.getOrDefault(ExpenseCategory.OPERASIONAL)

        return ExpenseRecord(
            id = entity.id,
            date = entity.date,
            title = entity.title,
            category = category,
            amount = entity.amount,
            notes = entity.notes,
            createdAt = entity.createdAt
        )
    }
}
