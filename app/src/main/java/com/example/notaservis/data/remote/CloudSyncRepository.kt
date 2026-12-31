package com.example.notaservis.data.remote

import android.content.Context
import com.example.notaservis.R
import com.example.notaservis.data.model.ExpenseRecord
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.StoreProfile
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudSyncRepository(appContext: Context) {
    private val databaseId: String = appContext.getString(R.string.firestore_database_id)
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(databaseId)

    private fun receiptsCollection(uid: String) =
        firestore.collection("users").document(uid).collection("receipts")

    private fun expensesCollection(uid: String) =
        firestore.collection("users").document(uid).collection("expenses")

    private fun storeDoc(uid: String) =
        firestore.collection("users").document(uid).collection("settings").document("store")

    fun observeReceipts(uid: String, onError: (Throwable) -> Unit): Flow<List<ReceiptRecord>> {
        val path = "users/$uid/receipts"
        return receiptsCollection(uid)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snapshot ->
                snapshot.documents.mapNotNull { CloudSyncMapper.documentToReceipt(it) }
            }
            .catch { err ->
                FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, path)
                onError(err)
            }
    }

    fun observeExpenses(uid: String, onError: (Throwable) -> Unit): Flow<List<ExpenseRecord>> {
        val path = "users/$uid/expenses"
        return expensesCollection(uid)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snapshot ->
                snapshot.documents.mapNotNull { CloudSyncMapper.documentToExpense(it) }
            }
            .catch { err ->
                FirestoreErrorHandler.handleFirestoreError(err, OperationType.LIST, path)
                onError(err)
            }
    }

    fun observeStoreSetting(uid: String, onError: (Throwable) -> Unit): Flow<SyncedStoreData?> {
        val path = "users/$uid/settings/store"
        return storeDoc(uid)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snapshot -> CloudSyncMapper.documentToStore(snapshot) }
            .catch { err ->
                FirestoreErrorHandler.handleFirestoreError(err, OperationType.GET, path)
                onError(err)
            }
    }

    suspend fun fetchAllReceiptsOnce(uid: String): Result<List<ReceiptRecord>> {
        val path = "users/$uid/receipts"
        return try {
            val snap = receiptsCollection(uid).get().await()
            Result.success(snap.documents.mapNotNull { CloudSyncMapper.documentToReceipt(it) })
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchAllExpensesOnce(uid: String): Result<List<ExpenseRecord>> {
        val path = "users/$uid/expenses"
        return try {
            val snap = expensesCollection(uid).get().await()
            Result.success(snap.documents.mapNotNull { CloudSyncMapper.documentToExpense(it) })
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun fetchStoreOnce(uid: String): Result<SyncedStoreData?> {
        val path = "users/$uid/settings/store"
        return try {
            val snap = storeDoc(uid).get().await()
            Result.success(CloudSyncMapper.documentToStore(snap))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun upsertReceipt(uid: String, record: ReceiptRecord): Result<Unit> {
        val docId = CloudSyncMapper.sanitizeDocId(record.id)
        val path = "users/$uid/receipts/$docId"
        val docRef = receiptsCollection(uid).document(docId)
        return try {
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    tx.update(docRef, CloudSyncMapper.receiptToMutableMap(record))
                } else {
                    tx.set(docRef, CloudSyncMapper.receiptToCreateMap(uid, record))
                }
            }.await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReceipt(uid: String, id: String): Result<Unit> {
        val docId = CloudSyncMapper.sanitizeDocId(id)
        val path = "users/$uid/receipts/$docId"
        return try {
            receiptsCollection(uid).document(docId).delete().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertExpense(uid: String, record: ExpenseRecord): Result<Unit> {
        val docId = CloudSyncMapper.sanitizeDocId(record.id)
        val path = "users/$uid/expenses/$docId"
        val docRef = expensesCollection(uid).document(docId)
        return try {
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    tx.update(docRef, CloudSyncMapper.expenseToMutableMap(record))
                } else {
                    tx.set(docRef, CloudSyncMapper.expenseToCreateMap(uid, record))
                }
            }.await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(uid: String, id: String): Result<Unit> {
        val docId = CloudSyncMapper.sanitizeDocId(id)
        val path = "users/$uid/expenses/$docId"
        return try {
            expensesCollection(uid).document(docId).delete().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertStoreSetting(
        uid: String,
        profile: StoreProfile,
        clientUpdatedAt: Long
    ): Result<Unit> {
        val path = "users/$uid/settings/store"
        val docRef = storeDoc(uid)
        return try {
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    tx.update(docRef, CloudSyncMapper.storeToMutableMap(profile, clientUpdatedAt))
                } else {
                    tx.set(docRef, CloudSyncMapper.storeToCreateMap(uid, profile, clientUpdatedAt))
                }
            }.await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun publicTrackingDoc(trackingKey: String) =
        firestore.collection("publicTracking").document(trackingKey)

    suspend fun upsertPublicTrackingUnit(
        uid: String,
        record: ReceiptRecord,
        store: StoreProfile
    ): Result<Unit> {
        val trackingKey = com.example.notaservis.domain.ServiceTrackingUtils.computeTrackingKey(
            uid,
            record.customerPhone
        ) ?: return Result.success(Unit)
        val path = "publicTracking/$trackingKey"
        val docRef = publicTrackingDoc(trackingKey)
        val unitId = CloudSyncMapper.sanitizeDocId(record.id)
        val unitMap = CloudSyncMapper.receiptToTrackingUnitMap(record)
        val maskedName = com.example.notaservis.domain.ServiceTrackingUtils.maskCustomerName(record.customerName)
        return try {
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                val existingUnits = if (snap.exists()) {
                    (snap.get("units") as? List<*>)
                        .orEmpty()
                        .mapNotNull { it as? Map<*, *> }
                        .filter { (it["receiptId"] as? String) != unitId }
                } else {
                    emptyList()
                }
                val mergedUnits = (listOf(unitMap) + existingUnits)
                    .sortedByDescending { (it["unitUpdatedAt"] as? Number)?.toLong() ?: 0L }
                    .take(20)
                val storeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }.take(120)
                val storeWa = store.whatsapp.trim().take(50)
                val storeAddr = store.address.trim().take(300)
                if (snap.exists()) {
                    tx.update(
                        docRef,
                        mapOf(
                            "customerNameMasked" to maskedName,
                            "storeName" to storeName,
                            "storeWhatsapp" to storeWa,
                            "storeAddress" to storeAddr,
                            "units" to mergedUnits,
                            "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        docRef,
                        mapOf(
                            "ownerId" to uid,
                            "customerNameMasked" to maskedName,
                            "storeName" to storeName,
                            "storeWhatsapp" to storeWa,
                            "storeAddress" to storeAddr,
                            "units" to mergedUnits,
                            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                            "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removePublicTrackingUnit(
        uid: String,
        receiptId: String,
        customerPhone: String
    ): Result<Unit> {
        val trackingKey = com.example.notaservis.domain.ServiceTrackingUtils.computeTrackingKey(
            uid,
            customerPhone
        ) ?: return Result.success(Unit)
        val path = "publicTracking/$trackingKey"
        val docRef = publicTrackingDoc(trackingKey)
        val unitId = CloudSyncMapper.sanitizeDocId(receiptId)
        return try {
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) return@runTransaction
                if (snap.getString("ownerId") != uid) return@runTransaction
                val remaining = (snap.get("units") as? List<*>)
                    .orEmpty()
                    .mapNotNull { it as? Map<*, *> }
                    .filter { (it["receiptId"] as? String) != unitId }
                if (remaining.isEmpty()) {
                    tx.delete(docRef)
                } else {
                    tx.update(
                        docRef,
                        mapOf(
                            "units" to remaining,
                            "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            FirestoreErrorHandler.handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
