package com.example.notaservis.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.notaservis.data.model.DeviceDetails
import com.example.notaservis.data.model.ExpenseCategory
import com.example.notaservis.data.model.ExpenseRecord
import com.example.notaservis.data.model.ItemCategory
import com.example.notaservis.data.model.LineItem
import com.example.notaservis.data.model.PaymentMethod
import com.example.notaservis.data.model.PaymentStatus
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.ReceiptTotals
import com.example.notaservis.data.model.ServiceStatus
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.data.remote.CloudAuthManager
import com.example.notaservis.data.remote.CloudSyncCoordinator
import com.example.notaservis.data.remote.CloudSyncRepository
import com.example.notaservis.data.repository.ReceiptRepository
import com.example.notaservis.domain.ReceiptFormatters
import com.example.notaservis.domain.ServiceTrackingUtils
import com.example.notaservis.domain.ServiceWarrantyChecker
import com.example.notaservis.domain.WarrantyCheckResult
import com.example.notaservis.domain.WarrantyLookupState
import com.example.notaservis.ui.components.CloudSyncUiState
import com.example.notaservis.util.AppUpdateChecker
import com.example.notaservis.util.AppUpdateInfo
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class AppTab {
    EDITOR,
    PREVIEW,
    HISTORY,
    BOOKKEEPING,
    SETTINGS
}

data class MainUiState(
    val isLoading: Boolean = true,
    val activeTab: AppTab = AppTab.EDITOR,
    val store: StoreProfile = StoreProfile.Default,
    val history: List<ReceiptRecord> = emptyList(),
    val expenses: List<ExpenseRecord> = emptyList(),
    val draft: ReceiptRecord = createEmptyDraft(emptyList()),
    val totals: ReceiptTotals = ReceiptTotals(0L, 0L, 0L, 0L),
    val isSavedInHistory: Boolean = false,
    val showDeviceSection: Boolean = true,
    val storeSavedAt: String? = null,
    val checkingUpdate: Boolean = false,
    val availableUpdate: AppUpdateInfo? = null,
    val updateStatusMessage: String? = null,
    val updateCheckError: Boolean = false,
    val showUpdateDialog: Boolean = false,
    val warrantyBlockConflict: WarrantyCheckResult? = null
)

private fun createEmptyItem(category: ItemCategory = ItemCategory.SERVIS): LineItem {
    return LineItem(
        id = UUID.randomUUID().toString(),
        name = "",
        category = category,
        qty = 1,
        unitPrice = 0L
    )
}

private fun createEmptyDraft(history: List<ReceiptRecord>): ReceiptRecord {
    val today = ReceiptFormatters.getTodayDateInput()
    val now = System.currentTimeMillis()
    return ReceiptRecord(
        id = UUID.randomUUID().toString(),
        invoiceNumber = ReceiptFormatters.generateInvoiceNumber(today, history),
        date = today,
        customerName = "",
        customerPhone = "",
        device = DeviceDetails(),
        items = listOf(createEmptyItem(ItemCategory.SERVIS)),
        amountPaid = 0L,
        paymentStatus = PaymentStatus.BELUM_LUNAS,
        notes = "",
        createdAt = now,
        updatedAt = now
    )
}

@OptIn(FlowPreview::class)
class MainViewModel(
    private val repository: ReceiptRepository,
    cloudAuthManager: CloudAuthManager,
    cloudSyncRepository: CloudSyncRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val draftSaveTrigger = MutableStateFlow<ReceiptRecord?>(null)

    private val syncCoordinator = CloudSyncCoordinator(
        scope = viewModelScope,
        repository = repository,
        authManager = cloudAuthManager,
        cloudRepository = cloudSyncRepository,
        onToast = { showToast(it) }
    )

    val syncState: StateFlow<CloudSyncUiState> = syncCoordinator.syncState

    init {
        viewModelScope.launch {
            val initialHistory = repository.history.first()
            val initialExpenses = repository.expenses.first()
            val initialStore = repository.storeProfile.first()
            val initialDraft = createEmptyDraft(initialHistory)
            repository.saveDraftReceipt(initialDraft)

            _uiState.update {
                val totals = ReceiptFormatters.calculateReceiptTotals(initialDraft)
                it.copy(
                    isLoading = false,
                    store = initialStore,
                    history = initialHistory,
                    expenses = initialExpenses,
                    draft = initialDraft,
                    totals = totals,
                    isSavedInHistory = false
                )
            }

            launch {
                combine(
                    repository.history,
                    repository.expenses,
                    repository.storeProfile
                ) { history, expenses, store ->
                    Triple(history, expenses, store)
                }.collect { (history, expenses, store) ->
                    _uiState.update { current ->
                        current.copy(
                            history = history,
                            expenses = expenses,
                            store = store,
                            isSavedInHistory = history.any { it.id == current.draft.id }
                        )
                    }
                }
            }

            launch {
                draftSaveTrigger
                    .debounce(250)
                    .collect { draft ->
                        if (draft != null) {
                            repository.saveDraftReceipt(draft)
                        }
                    }
            }
        }
    }

    fun showToast(message: String) {
        _toastEvents.tryEmit(message)
    }

    fun attemptAutoSignIn(context: Context) {
        syncCoordinator.attemptAutoSignIn(context)
    }

    fun signInWithGoogle(context: Context) {
        syncCoordinator.signIn(context)
    }

    fun signOutGoogle() {
        syncCoordinator.signOut()
    }

    fun syncCloudNow() {
        syncCoordinator.syncNow()
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(showUpdateDialog = false) }
    }

    fun checkForAppUpdate(context: Context, silent: Boolean = false) {
        if (_uiState.value.checkingUpdate) return
        val appContext = context.applicationContext
        val repoSlug = _uiState.value.store.githubRepo.ifBlank { StoreProfile.DEFAULT_GITHUB_REPO }

        viewModelScope.launch {
            if (!silent) {
                _uiState.update {
                    it.copy(
                        checkingUpdate = true,
                        updateStatusMessage = "Memeriksa rilis terbaru di GitHub...",
                        updateCheckError = false
                    )
                }
            }

            val result = AppUpdateChecker.checkLatestGitHubRelease(appContext, repoSlug)
            result.onSuccess { info ->
                _uiState.update { current ->
                    val statusMsg = if (info.isUpdateAvailable) {
                        "Tersedia versi baru v${info.latestVersionName} (saat ini v${info.currentVersionName})."
                    } else if (!silent) {
                        "Aplikasi sudah versi terbaru (v${info.currentVersionName})."
                    } else {
                        current.updateStatusMessage
                    }
                    current.copy(
                        checkingUpdate = false,
                        availableUpdate = if (info.isUpdateAvailable) info else null,
                        updateStatusMessage = statusMsg,
                        updateCheckError = false,
                        showUpdateDialog = if (info.isUpdateAvailable) true else current.showUpdateDialog
                    )
                }
            }.onFailure { err ->
                if (!silent) {
                    _uiState.update {
                        it.copy(
                            checkingUpdate = false,
                            updateStatusMessage = err.message ?: "Gagal memeriksa pembaruan GitHub.",
                            updateCheckError = true
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleDeviceSection() {
        _uiState.update { it.copy(showDeviceSection = !it.showDeviceSection) }
    }

    fun updateStoreProfile(updated: StoreProfile) {
        val now = System.currentTimeMillis()
        val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))
        _uiState.update { it.copy(store = updated, storeSavedAt = timeText) }
        viewModelScope.launch {
            repository.saveStoreProfile(updated, now)
        }
        syncCoordinator.scheduleStorePush(updated, now)
    }

    fun resetStoreProfile() {
        updateStoreProfile(StoreProfile.Default)
        showToast("Pengaturan toko dikembalikan ke default.")
    }

    private fun updateDraft(transform: (ReceiptRecord) -> ReceiptRecord) {
        _uiState.update { current ->
            val updatedDraft = transform(current.draft).copy(updatedAt = System.currentTimeMillis())
            val totals = ReceiptFormatters.calculateReceiptTotals(updatedDraft)
            draftSaveTrigger.value = updatedDraft
            current.copy(
                draft = updatedDraft,
                totals = totals
            )
        }
    }

    fun updateInvoiceNumber(invoiceNumber: String) {
        updateDraft { it.copy(invoiceNumber = invoiceNumber) }
    }

    fun regenerateInvoiceNumber() {
        val history = _uiState.value.history
        updateDraft { prev ->
            prev.copy(
                invoiceNumber = ReceiptFormatters.generateInvoiceNumber(prev.date, history)
            )
        }
        showToast("Nomor nota baru dibuat otomatis.")
    }

    fun updateDate(newDate: String) {
        val state = _uiState.value
        val shouldUpdateInv = !state.isSavedInHistory
        updateDraft { prev ->
            prev.copy(
                date = newDate,
                invoiceNumber = if (shouldUpdateInv) {
                    ReceiptFormatters.generateInvoiceNumber(newDate, state.history)
                } else {
                    prev.invoiceNumber
                }
            )
        }
    }

    fun updateCustomerName(name: String) {
        updateDraft { it.copy(customerName = name) }
    }

    fun updateCustomerPhone(phone: String) {
        updateDraft { it.copy(customerPhone = phone) }
    }

    fun updateDeviceDetails(transform: (DeviceDetails) -> DeviceDetails) {
        updateDraft { it.copy(device = transform(it.device)) }
    }

    fun addItem(category: ItemCategory) {
        updateDraft { prev ->
            prev.copy(items = prev.items + createEmptyItem(category))
        }
    }

    fun updateItem(itemId: String, transform: (LineItem) -> LineItem) {
        updateDraft { prev ->
            prev.copy(
                items = prev.items.map { item ->
                    if (item.id == itemId) transform(item) else item
                }
            )
        }
    }

    fun removeItem(itemId: String) {
        updateDraft { prev ->
            if (prev.items.size <= 1) {
                prev.copy(items = listOf(createEmptyItem(ItemCategory.SERVIS)))
            } else {
                prev.copy(items = prev.items.filterNot { it.id == itemId })
            }
        }
    }

    fun updateAmountPaid(paid: Long) {
        updateDraft { prev ->
            val currentSubtotal = prev.items.sumOf {
                it.qty.coerceAtLeast(0).toLong() * it.unitPrice.coerceAtLeast(0L)
            }
            val autoStatus = when {
                paid <= 0L -> PaymentStatus.BELUM_LUNAS
                currentSubtotal > 0L && paid >= currentSubtotal -> PaymentStatus.LUNAS
                paid > 0L && paid < currentSubtotal -> PaymentStatus.DP
                else -> prev.paymentStatus
            }
            prev.copy(amountPaid = paid, paymentStatus = autoStatus)
        }
    }

    fun setFullPayment() {
        val subtotal = _uiState.value.totals.subtotal
        updateDraft { prev ->
            prev.copy(
                amountPaid = subtotal,
                paymentStatus = PaymentStatus.LUNAS
            )
        }
    }

    fun updatePaymentStatus(status: PaymentStatus) {
        updateDraft { it.copy(paymentStatus = status) }
    }

    fun updatePaymentMethod(method: PaymentMethod) {
        updateDraft { it.copy(paymentMethod = method) }
    }

    fun updateNotes(notes: String) {
        updateDraft { it.copy(notes = notes) }
    }

    fun updateServiceStatus(status: ServiceStatus) {
        updateDraft { prev ->
            prev.copy(
                serviceStatus = status,
                progressPercent = status.defaultProgress
            )
        }
    }

    fun updateTechnicianNote(note: String) {
        updateDraft { it.copy(technicianNote = note) }
    }

    fun updateEstimatedFinish(eta: String) {
        updateDraft { it.copy(estimatedFinish = eta) }
    }

    fun updateTrackingEnabled(enabled: Boolean) {
        updateDraft { it.copy(trackingEnabled = enabled) }
    }

    fun findActiveWarrantyConflictForDraft(state: MainUiState = _uiState.value): WarrantyCheckResult? {
        if (state.isSavedInHistory || state.history.any { it.id == state.draft.id }) return null
        val refDate = state.draft.date.ifBlank { ServiceWarrantyChecker.todayIso() }
        val lookup = ServiceWarrantyChecker.checkWarrantyBySn(
            sn = state.draft.device.serialNumber,
            history = state.history,
            referenceDate = refDate,
            excludeReceiptId = state.draft.id
        )
        return (lookup as? WarrantyLookupState.Active)?.result
    }

    fun dismissWarrantyBlockDialog() {
        _uiState.update { it.copy(warrantyBlockConflict = null) }
    }

    fun saveCurrentDraftToHistory() {
        val state = _uiState.value
        val warrantyConflict = findActiveWarrantyConflictForDraft(state)
        if (warrantyConflict != null) {
            _uiState.update { it.copy(warrantyBlockConflict = warrantyConflict) }
            showToast(
                "Nota baru tidak dapat dibuat: unit masih dalam masa garansi servis (${warrantyConflict.matchedReceipt.invoiceNumber}, sisa ${warrantyConflict.remainingDays} hari)."
            )
            return
        }
        val wasSaved = state.isSavedInHistory
        val existing = state.history.firstOrNull { it.id == state.draft.id }
        val now = System.currentTimeMillis()
        val nextTimeline = ServiceTrackingUtils.appendTimelineIfChanged(
            current = state.draft.serviceTimeline.ifEmpty { existing?.serviceTimeline.orEmpty() },
            newStatus = state.draft.serviceStatus,
            note = state.draft.technicianNote,
            timestamp = now
        )
        val recordToSave = state.draft.copy(
            progressPercent = state.draft.serviceStatus.defaultProgress,
            serviceTimeline = nextTimeline,
            updatedAt = now,
            storeSnapshot = state.store
        )
        viewModelScope.launch {
            repository.saveReceiptToHistory(recordToSave)
            repository.saveDraftReceipt(recordToSave)
            _uiState.update {
                it.copy(draft = recordToSave, isSavedInHistory = true, warrantyBlockConflict = null)
            }
            syncCoordinator.pushReceipt(recordToSave, previousPhone = existing?.customerPhone)
            showToast(
                if (wasSaved) "Nota ${recordToSave.invoiceNumber} diperbarui di riwayat."
                else "Nota ${recordToSave.invoiceNumber} disimpan ke riwayat."
            )
        }
    }

    fun updateReceiptServiceProgress(
        recordId: String,
        newStatus: ServiceStatus,
        technicianNote: String,
        estimatedFinish: String,
        trackingEnabled: Boolean
    ) {
        val existing = _uiState.value.history.firstOrNull { it.id == recordId } ?: return
        val now = System.currentTimeMillis()
        val nextTimeline = ServiceTrackingUtils.appendTimelineIfChanged(
            current = existing.serviceTimeline,
            newStatus = newStatus,
            note = technicianNote,
            timestamp = now
        )
        val updated = existing.copy(
            serviceStatus = newStatus,
            progressPercent = newStatus.defaultProgress,
            technicianNote = technicianNote,
            estimatedFinish = estimatedFinish,
            trackingEnabled = trackingEnabled,
            serviceTimeline = nextTimeline,
            updatedAt = now
        )
        viewModelScope.launch {
            repository.saveReceiptToHistory(updated)
            if (_uiState.value.draft.id == updated.id) {
                repository.saveDraftReceipt(updated)
                _uiState.update { it.copy(draft = updated) }
            }
            syncCoordinator.pushReceipt(updated, previousPhone = existing.customerPhone)
            showToast("Progres ${updated.invoiceNumber}: ${newStatus.label} (${newStatus.defaultProgress}%).")
        }
    }

    fun createNewDraft() {
        val history = _uiState.value.history
        val fresh = createEmptyDraft(history)
        val totals = ReceiptFormatters.calculateReceiptTotals(fresh)
        _uiState.update {
            it.copy(
                draft = fresh,
                totals = totals,
                isSavedInHistory = false,
                activeTab = AppTab.EDITOR,
                showDeviceSection = true,
                warrantyBlockConflict = null
            )
        }
        viewModelScope.launch {
            repository.saveDraftReceipt(fresh)
        }
        showToast("Siap membuat nota baru (${fresh.invoiceNumber}).")
    }

    fun loadFromHistory(record: ReceiptRecord, openPreview: Boolean) {
        val totals = ReceiptFormatters.calculateReceiptTotals(record)
        _uiState.update {
            it.copy(
                draft = record,
                totals = totals,
                isSavedInHistory = true,
                showDeviceSection = ReceiptFormatters.hasDeviceDetails(record.device),
                activeTab = if (openPreview) AppTab.PREVIEW else AppTab.EDITOR,
                warrantyBlockConflict = null
            )
        }
        viewModelScope.launch {
            repository.saveDraftReceipt(record)
        }
        showToast("Nota ${record.invoiceNumber} dimuat.")
    }

    fun deleteFromHistory(id: String) {
        val customerPhone = _uiState.value.history.firstOrNull { it.id == id }?.customerPhone.orEmpty()
        viewModelScope.launch {
            repository.deleteReceiptFromHistory(id)
            syncCoordinator.deleteReceipt(id, customerPhone)
            showToast("Nota dihapus dari riwayat.")
        }
    }

    fun addExpense(
        date: String,
        title: String,
        category: ExpenseCategory,
        amount: Long,
        notes: String
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty() || amount <= 0L) {
            showToast("Isi keterangan dan nominal pengeluaran dengan benar.")
            return
        }
        val cleanDate = date.trim().ifEmpty { ReceiptFormatters.getTodayDateInput() }
        val record = ExpenseRecord(
            id = UUID.randomUUID().toString(),
            date = cleanDate,
            title = cleanTitle,
            category = category,
            amount = amount,
            notes = notes.trim(),
            createdAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            repository.saveExpense(record)
            syncCoordinator.pushExpense(record)
            showToast("Pengeluaran \"$cleanTitle\" berhasil dicatat.")
        }
    }

    fun deleteExpense(id: String) {
        viewModelScope.launch {
            repository.deleteExpense(id)
            syncCoordinator.deleteExpense(id)
            showToast("Catatan pengeluaran dihapus.")
        }
    }

    class Factory(
        private val repository: ReceiptRepository,
        private val cloudAuthManager: CloudAuthManager,
        private val cloudSyncRepository: CloudSyncRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, cloudAuthManager, cloudSyncRepository) as T
        }
    }
}
