package com.example.notaservis.data.repository

import com.example.notaservis.data.local.ExpenseDao
import com.example.notaservis.data.local.ExpenseMapper
import com.example.notaservis.data.local.PreferencesStore
import com.example.notaservis.data.local.ReceiptDao
import com.example.notaservis.data.local.ReceiptMapper
import com.example.notaservis.data.model.ExpenseRecord
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.StoreProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ReceiptRepository(
    private val receiptDao: ReceiptDao,
    private val expenseDao: ExpenseDao,
    private val preferencesStore: PreferencesStore
) {
    val history: Flow<List<ReceiptRecord>> = receiptDao.getAllReceipts().map { list ->
        list.map { ReceiptMapper.toDomain(it) }
    }

    val expenses: Flow<List<ExpenseRecord>> = expenseDao.getAllExpenses().map { list ->
        list.map { ExpenseMapper.toDomain(it) }
    }

    val storeProfile: Flow<StoreProfile> = preferencesStore.storeProfile

    val storeUpdatedAt: Flow<Long> = preferencesStore.storeUpdatedAt

    val draftReceipt: Flow<ReceiptRecord?> = preferencesStore.draftReceipt

    suspend fun saveReceiptToHistory(record: ReceiptRecord) {
        receiptDao.upsertReceipt(ReceiptMapper.toEntity(record))
    }

    suspend fun deleteReceiptFromHistory(id: String) {
        receiptDao.deleteReceiptById(id)
    }

    suspend fun saveExpense(record: ExpenseRecord) {
        expenseDao.upsertExpense(ExpenseMapper.toEntity(record))
    }

    suspend fun deleteExpense(id: String) {
        expenseDao.deleteExpenseById(id)
    }

    suspend fun saveStoreProfile(
        profile: StoreProfile,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        preferencesStore.saveStoreProfile(profile, updatedAt)
    }

    suspend fun saveDraftReceipt(draft: ReceiptRecord) {
        preferencesStore.saveDraftReceipt(draft)
    }
}
