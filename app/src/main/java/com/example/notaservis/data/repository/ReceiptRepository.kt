package com.example.notaservis.data.repository

import com.example.notaservis.data.local.PreferencesStore
import com.example.notaservis.data.local.ReceiptDao
import com.example.notaservis.data.local.ReceiptMapper
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.StoreProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ReceiptRepository(
    private val receiptDao: ReceiptDao,
    private val preferencesStore: PreferencesStore
) {
    val history: Flow<List<ReceiptRecord>> = receiptDao.getAllReceipts().map { list ->
        list.map { ReceiptMapper.toDomain(it) }
    }

    val storeProfile: Flow<StoreProfile> = preferencesStore.storeProfile

    val draftReceipt: Flow<ReceiptRecord?> = preferencesStore.draftReceipt

    suspend fun saveReceiptToHistory(record: ReceiptRecord) {
        receiptDao.upsertReceipt(ReceiptMapper.toEntity(record))
    }

    suspend fun deleteReceiptFromHistory(id: String) {
        receiptDao.deleteReceiptById(id)
    }

    suspend fun saveStoreProfile(profile: StoreProfile) {
        preferencesStore.saveStoreProfile(profile)
    }

    suspend fun saveDraftReceipt(draft: ReceiptRecord) {
        preferencesStore.saveDraftReceipt(draft)
    }
}
