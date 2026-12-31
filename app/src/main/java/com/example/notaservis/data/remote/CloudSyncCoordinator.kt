package com.example.notaservis.data.remote

import android.content.Context
import com.example.notaservis.data.model.ExpenseRecord
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.data.repository.ReceiptRepository
import com.example.notaservis.ui.components.CloudSyncStatus
import com.example.notaservis.ui.components.CloudSyncUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class CloudSyncCoordinator(
    private val scope: CoroutineScope,
    private val repository: ReceiptRepository,
    private val authManager: CloudAuthManager,
    private val cloudRepository: CloudSyncRepository,
    private val onToast: (String) -> Unit
) {
    private val _syncState = MutableStateFlow(CloudSyncUiState())
    val syncState: StateFlow<CloudSyncUiState> = _syncState.asStateFlow()

    private var listenerJob: Job? = null
    private var activeUid: String? = null
    private var storePushJob: Job? = null

    private val knownCloudReceiptIds = ConcurrentHashMap.newKeySet<String>()
    private val knownCloudExpenseIds = ConcurrentHashMap.newKeySet<String>()
    private val pendingDeleteReceiptIds = ConcurrentHashMap.newKeySet<String>()
    private val pendingDeleteExpenseIds = ConcurrentHashMap.newKeySet<String>()
    private var initialReceiptSnapshotHandled = false
    private var initialExpenseSnapshotHandled = false

    init {
        scope.launch {
            authManager.currentUser.collect { user ->
                if (user == null) {
                    stopListeners()
                    activeUid = null
                    _syncState.value = CloudSyncUiState(
                        user = null,
                        status = CloudSyncStatus.SIGNED_OUT
                    )
                } else if (user.uid != activeUid) {
                    stopListeners()
                    activeUid = user.uid
                    _syncState.update {
                        it.copy(
                            user = user,
                            status = CloudSyncStatus.SYNCING,
                            message = null
                        )
                    }
                    startSyncForUser(user.uid)
                } else {
                    _syncState.update { it.copy(user = user) }
                }
            }
        }
    }

    private fun stopListeners() {
        listenerJob?.cancel()
        listenerJob = null
        storePushJob?.cancel()
        storePushJob = null
        knownCloudReceiptIds.clear()
        knownCloudExpenseIds.clear()
        pendingDeleteReceiptIds.clear()
        pendingDeleteExpenseIds.clear()
        initialReceiptSnapshotHandled = false
        initialExpenseSnapshotHandled = false
    }

    private fun nowTimeText(): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    private fun startSyncForUser(uid: String) {
        listenerJob = scope.launch {
            // Perform safe initial bidirectional merge first so existing local data is never lost
            performFullMerge(uid, silent = true)

            launch {
                cloudRepository.observeReceipts(uid) { err ->
                    _syncState.update {
                        it.copy(
                            status = CloudSyncStatus.ERROR,
                            message = FirestoreErrorHandler.formatFriendlyMessage(err)
                        )
                    }
                }.collect { remoteReceipts ->
                    mergeIncomingReceipts(remoteReceipts)
                }
            }

            launch {
                cloudRepository.observeExpenses(uid) { err ->
                    _syncState.update {
                        it.copy(
                            status = CloudSyncStatus.ERROR,
                            message = FirestoreErrorHandler.formatFriendlyMessage(err)
                        )
                    }
                }.collect { remoteExpenses ->
                    mergeIncomingExpenses(remoteExpenses)
                }
            }

            launch {
                cloudRepository.observeStoreSetting(uid) { err ->
                    _syncState.update {
                        it.copy(
                            status = CloudSyncStatus.ERROR,
                            message = FirestoreErrorHandler.formatFriendlyMessage(err)
                        )
                    }
                }.collect { remoteStore ->
                    if (remoteStore != null) {
                        mergeIncomingStore(remoteStore)
                    }
                }
            }
        }
    }

    private suspend fun mergeIncomingReceipts(remoteReceipts: List<ReceiptRecord>) {
        val remoteIds = remoteReceipts.map { it.id }.toSet()
        val localReceipts = repository.history.first().associateBy { it.id }

        if (initialReceiptSnapshotHandled) {
            val removedIds = knownCloudReceiptIds.filter { it !in remoteIds }
            for (removedId in removedIds) {
                repository.deleteReceiptFromHistory(removedId)
            }
        }

        for (remote in remoteReceipts) {
            if (remote.id in pendingDeleteReceiptIds) continue
            val local = localReceipts[remote.id]
            if (local == null || remote.updatedAt > local.updatedAt) {
                repository.saveReceiptToHistory(
                    remote.copy(storeSnapshot = local?.storeSnapshot)
                )
            }
        }

        knownCloudReceiptIds.clear()
        knownCloudReceiptIds.addAll(remoteIds)
        initialReceiptSnapshotHandled = true
        _syncState.update {
            it.copy(
                status = CloudSyncStatus.SYNCED,
                lastSyncedAt = nowTimeText(),
                message = null
            )
        }
    }

    private suspend fun mergeIncomingExpenses(remoteExpenses: List<ExpenseRecord>) {
        val remoteIds = remoteExpenses.map { it.id }.toSet()
        val localExpenses = repository.expenses.first().associateBy { it.id }

        if (initialExpenseSnapshotHandled) {
            val removedIds = knownCloudExpenseIds.filter { it !in remoteIds }
            for (removedId in removedIds) {
                repository.deleteExpense(removedId)
            }
        }

        for (remote in remoteExpenses) {
            if (remote.id in pendingDeleteExpenseIds) continue
            if (localExpenses[remote.id] == null) {
                repository.saveExpense(remote)
            }
        }

        knownCloudExpenseIds.clear()
        knownCloudExpenseIds.addAll(remoteIds)
        initialExpenseSnapshotHandled = true
        _syncState.update {
            it.copy(
                status = CloudSyncStatus.SYNCED,
                lastSyncedAt = nowTimeText(),
                message = null
            )
        }
    }

    private suspend fun mergeIncomingStore(remoteStore: SyncedStoreData) {
        val localUpdatedAt = repository.storeUpdatedAt.first()
        if (remoteStore.clientUpdatedAt > localUpdatedAt) {
            val currentLocal = repository.storeProfile.first()
            repository.saveStoreProfile(
                profile = remoteStore.profile.copy(logoPath = currentLocal.logoPath),
                updatedAt = remoteStore.clientUpdatedAt
            )
            _syncState.update {
                it.copy(
                    status = CloudSyncStatus.SYNCED,
                    lastSyncedAt = nowTimeText(),
                    message = null
                )
            }
        }
    }

    fun attemptAutoSignIn(context: Context) {
        scope.launch {
            authManager.attemptAutoSignIn(context)
        }
    }

    fun signIn(context: Context) {
        if (_syncState.value.authBusy) return
        scope.launch {
            _syncState.update { it.copy(authBusy = true, message = null) }
            val result = authManager.signInWithGoogle(context)
            result.onSuccess { account ->
                _syncState.update {
                    it.copy(
                        user = account,
                        authBusy = false,
                        status = CloudSyncStatus.SYNCING,
                        message = null
                    )
                }
                onToast("Terhubung sebagai ${account.email ?: account.displayName ?: "Akun Google"}.")
            }.onFailure { err ->
                _syncState.update {
                    it.copy(
                        authBusy = false,
                        status = CloudSyncStatus.ERROR,
                        message = err.message
                    )
                }
                onToast(err.message ?: "Gagal login dengan akun Google.")
            }
        }
    }

    fun signOut() {
        if (_syncState.value.authBusy) return
        scope.launch {
            _syncState.update { it.copy(authBusy = true, message = null) }
            stopListeners()
            activeUid = null
            authManager.signOut()
            _syncState.value = CloudSyncUiState(
                user = null,
                status = CloudSyncStatus.SIGNED_OUT
            )
            onToast("Akun Google dilepas. Data tetap aman di perangkat ini.")
        }
    }

    fun syncNow() {
        val uid = activeUid ?: return
        scope.launch {
            performFullMerge(uid, silent = false)
        }
    }

    private suspend fun performFullMerge(uid: String, silent: Boolean) {
        _syncState.update { it.copy(status = CloudSyncStatus.SYNCING, message = null) }
        try {
            val remoteReceipts = cloudRepository.fetchAllReceiptsOnce(uid).getOrThrow()
            val remoteExpenses = cloudRepository.fetchAllExpensesOnce(uid).getOrThrow()
            val remoteStore = cloudRepository.fetchStoreOnce(uid).getOrThrow()

            val localReceipts = repository.history.first()
            val localExpenses = repository.expenses.first()
            val localStore = repository.storeProfile.first()
            val localStoreUpdatedAt = repository.storeUpdatedAt.first()

            val remoteReceiptMap = remoteReceipts.associateBy { it.id }
            val localReceiptMap = localReceipts.associateBy { it.id }

            // Push newer or missing local receipts to cloud
            for (local in localReceipts) {
                val remote = remoteReceiptMap[local.id]
                if (remote == null || local.updatedAt > remote.updatedAt) {
                    cloudRepository.upsertReceipt(uid, local)
                }
            }
            // Pull newer or missing cloud receipts to local
            for (remote in remoteReceipts) {
                val local = localReceiptMap[remote.id]
                if (local == null || remote.updatedAt > local.updatedAt) {
                    repository.saveReceiptToHistory(
                        remote.copy(storeSnapshot = local?.storeSnapshot)
                    )
                }
            }

            // Ensure recent receipts with WA number are mirrored to publicTracking
            val mergedForTracking = (remoteReceiptMap + localReceiptMap.filterKeys { it !in remoteReceiptMap })
                .values
                .filter { it.trackingEnabled && it.customerPhone.isNotBlank() }
                .sortedByDescending { it.updatedAt }
                .take(20)
            for (rec in mergedForTracking) {
                cloudRepository.upsertPublicTrackingUnit(uid, rec, localStore)
            }

            val remoteExpenseMap = remoteExpenses.associateBy { it.id }
            val localExpenseMap = localExpenses.associateBy { it.id }

            for (local in localExpenses) {
                if (remoteExpenseMap[local.id] == null) {
                    cloudRepository.upsertExpense(uid, local)
                }
            }
            for (remote in remoteExpenses) {
                if (localExpenseMap[remote.id] == null) {
                    repository.saveExpense(remote)
                }
            }

            if (remoteStore == null) {
                val ts = if (localStoreUpdatedAt > 0L) localStoreUpdatedAt else System.currentTimeMillis()
                cloudRepository.upsertStoreSetting(uid, localStore, ts)
            } else if (remoteStore.clientUpdatedAt > localStoreUpdatedAt) {
                repository.saveStoreProfile(
                    profile = remoteStore.profile.copy(logoPath = localStore.logoPath),
                    updatedAt = remoteStore.clientUpdatedAt
                )
            } else if (localStoreUpdatedAt > remoteStore.clientUpdatedAt) {
                cloudRepository.upsertStoreSetting(uid, localStore, localStoreUpdatedAt)
            }

            knownCloudReceiptIds.clear()
            knownCloudReceiptIds.addAll(remoteReceiptMap.keys + localReceiptMap.keys)
            knownCloudExpenseIds.clear()
            knownCloudExpenseIds.addAll(remoteExpenseMap.keys + localExpenseMap.keys)
            initialReceiptSnapshotHandled = true
            initialExpenseSnapshotHandled = true

            _syncState.update {
                it.copy(
                    status = CloudSyncStatus.SYNCED,
                    lastSyncedAt = nowTimeText(),
                    message = null
                )
            }
            if (!silent) onToast("Sinkronisasi cloud selesai.")
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val friendly = FirestoreErrorHandler.formatFriendlyMessage(e)
            _syncState.update {
                it.copy(status = CloudSyncStatus.ERROR, message = friendly)
            }
            if (!silent) onToast(friendly)
        }
    }

    fun pushReceipt(record: ReceiptRecord, previousPhone: String? = null) {
        val uid = activeUid ?: return
        scope.launch {
            _syncState.update { it.copy(status = CloudSyncStatus.SYNCING) }
            val result = cloudRepository.upsertReceipt(uid, record)
            result.onSuccess {
                knownCloudReceiptIds.add(record.id)
                val store = repository.storeProfile.first()
                if (!previousPhone.isNullOrBlank()) {
                    val prevKey = com.example.notaservis.domain.ServiceTrackingUtils.computeTrackingKey(uid, previousPhone)
                    val nextKey = com.example.notaservis.domain.ServiceTrackingUtils.computeTrackingKey(uid, record.customerPhone)
                    if (prevKey != null && prevKey != nextKey) {
                        cloudRepository.removePublicTrackingUnit(uid, record.id, previousPhone)
                    }
                }
                if (record.trackingEnabled && record.customerPhone.isNotBlank()) {
                    cloudRepository.upsertPublicTrackingUnit(uid, record, store)
                } else {
                    cloudRepository.removePublicTrackingUnit(uid, record.id, record.customerPhone)
                }
                _syncState.update {
                    it.copy(status = CloudSyncStatus.SYNCED, lastSyncedAt = nowTimeText(), message = null)
                }
            }.onFailure { err ->
                _syncState.update {
                    it.copy(
                        status = CloudSyncStatus.ERROR,
                        message = FirestoreErrorHandler.formatFriendlyMessage(err)
                    )
                }
            }
        }
    }

    fun deleteReceipt(id: String, customerPhone: String = "") {
        val uid = activeUid ?: return
        pendingDeleteReceiptIds.add(id)
        scope.launch {
            _syncState.update { it.copy(status = CloudSyncStatus.SYNCING) }
            val result = cloudRepository.deleteReceipt(uid, id)
            pendingDeleteReceiptIds.remove(id)
            result.onSuccess {
                knownCloudReceiptIds.remove(id)
                if (customerPhone.isNotBlank()) {
                    cloudRepository.removePublicTrackingUnit(uid, id, customerPhone)
                }
                _syncState.update {
                    it.copy(status = CloudSyncStatus.SYNCED, lastSyncedAt = nowTimeText(), message = null)
                }
            }.onFailure { err ->
                _syncState.update {
                    it.copy(
                        status = CloudSyncStatus.ERROR,
                        message = FirestoreErrorHandler.formatFriendlyMessage(err)
                    )
                }
            }
        }
    }

    fun pushExpense(record: ExpenseRecord) {
        val uid = activeUid ?: return
        scope.launch {
            _syncState.update { it.copy(status = CloudSyncStatus.SYNCING) }
            val result = cloudRepository.upsertExpense(uid, record)
            result.onSuccess {
                knownCloudExpenseIds.add(record.id)
                _syncState.update {
                    it.copy(status = CloudSyncStatus.SYNCED, lastSyncedAt = nowTimeText(), message = null)
                }
            }.onFailure { err ->
                _syncState.update {
                    it.copy(
                        status = CloudSyncStatus.ERROR,
                        message = FirestoreErrorHandler.formatFriendlyMessage(err)
                    )
                }
            }
        }
    }

    fun deleteExpense(id: String) {
        val uid = activeUid ?: return
        pendingDeleteExpenseIds.add(id)
        scope.launch {
            _syncState.update { it.copy(status = CloudSyncStatus.SYNCING) }
            val result = cloudRepository.deleteExpense(uid, id)
            pendingDeleteExpenseIds.remove(id)
            result.onSuccess {
                knownCloudExpenseIds.remove(id)
                _syncState.update {
                    it.copy(status = CloudSyncStatus.SYNCED, lastSyncedAt = nowTimeText(), message = null)
                }
            }.onFailure { err ->
                _syncState.update {
                    it.copy(
                        status = CloudSyncStatus.ERROR,
                        message = FirestoreErrorHandler.formatFriendlyMessage(err)
                    )
                }
            }
        }
    }

    fun scheduleStorePush(profile: StoreProfile, clientUpdatedAt: Long) {
        val uid = activeUid ?: return
        storePushJob?.cancel()
        storePushJob = scope.launch {
            kotlinx.coroutines.delay(750)
            _syncState.update { it.copy(status = CloudSyncStatus.SYNCING) }
            val result = cloudRepository.upsertStoreSetting(uid, profile, clientUpdatedAt)
            result.onSuccess {
                _syncState.update {
                    it.copy(status = CloudSyncStatus.SYNCED, lastSyncedAt = nowTimeText(), message = null)
                }
            }.onFailure { err ->
                _syncState.update {
                    it.copy(
                        status = CloudSyncStatus.ERROR,
                        message = FirestoreErrorHandler.formatFriendlyMessage(err)
                    )
                }
            }
        }
    }
}
