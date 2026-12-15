package com.example.notaservis.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.notaservis.data.model.DeviceDetails
import com.example.notaservis.data.model.ItemCategory
import com.example.notaservis.data.model.LineItem
import com.example.notaservis.data.model.PaymentMethod
import com.example.notaservis.data.model.PaymentStatus
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.ReceiptTotals
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.data.repository.ReceiptRepository
import com.example.notaservis.domain.ReceiptFormatters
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
    SETTINGS
}

data class MainUiState(
    val isLoading: Boolean = true,
    val activeTab: AppTab = AppTab.EDITOR,
    val store: StoreProfile = StoreProfile.Default,
    val history: List<ReceiptRecord> = emptyList(),
    val draft: ReceiptRecord = createEmptyDraft(emptyList()),
    val totals: ReceiptTotals = ReceiptTotals(0L, 0L, 0L, 0L),
    val isSavedInHistory: Boolean = false,
    val showDeviceSection: Boolean = true,
    val storeSavedAt: String? = null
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
    private val repository: ReceiptRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val draftSaveTrigger = MutableStateFlow<ReceiptRecord?>(null)

    init {
        viewModelScope.launch {
            val initialHistory = repository.history.first()
            val initialStore = repository.storeProfile.first()
            val initialDraft = createEmptyDraft(initialHistory)
            repository.saveDraftReceipt(initialDraft)

            _uiState.update {
                val totals = ReceiptFormatters.calculateReceiptTotals(initialDraft)
                it.copy(
                    isLoading = false,
                    store = initialStore,
                    history = initialHistory,
                    draft = initialDraft,
                    totals = totals,
                    isSavedInHistory = false
                )
            }

            launch {
                combine(repository.history, repository.storeProfile) { history, store ->
                    history to store
                }.collect { (history, store) ->
                    _uiState.update { current ->
                        current.copy(
                            history = history,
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

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleDeviceSection() {
        _uiState.update { it.copy(showDeviceSection = !it.showDeviceSection) }
    }

    fun updateStoreProfile(updated: StoreProfile) {
        val timeText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        _uiState.update { it.copy(store = updated, storeSavedAt = timeText) }
        viewModelScope.launch {
            repository.saveStoreProfile(updated)
        }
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

    fun saveCurrentDraftToHistory() {
        val state = _uiState.value
        val wasSaved = state.isSavedInHistory
        val recordToSave = state.draft.copy(
            updatedAt = System.currentTimeMillis(),
            storeSnapshot = state.store
        )
        viewModelScope.launch {
            repository.saveReceiptToHistory(recordToSave)
            repository.saveDraftReceipt(recordToSave)
            _uiState.update {
                it.copy(draft = recordToSave, isSavedInHistory = true)
            }
            showToast(
                if (wasSaved) "Nota ${recordToSave.invoiceNumber} diperbarui di riwayat."
                else "Nota ${recordToSave.invoiceNumber} disimpan ke riwayat."
            )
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
                showDeviceSection = true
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
                activeTab = if (openPreview) AppTab.PREVIEW else AppTab.EDITOR
            )
        }
        viewModelScope.launch {
            repository.saveDraftReceipt(record)
        }
        showToast("Nota ${record.invoiceNumber} dimuat.")
    }

    fun deleteFromHistory(id: String) {
        viewModelScope.launch {
            repository.deleteReceiptFromHistory(id)
            showToast("Nota dihapus dari riwayat.")
        }
    }

    class Factory(private val repository: ReceiptRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository) as T
        }
    }
}
