package com.example.notaservis

import android.app.Application
import com.example.notaservis.data.local.PreferencesStore
import com.example.notaservis.data.local.ReceiptDatabase
import com.example.notaservis.data.repository.ReceiptRepository

class NotaServisApp : Application() {
    val database: ReceiptDatabase by lazy { ReceiptDatabase.getInstance(this) }
    val preferencesStore: PreferencesStore by lazy { PreferencesStore(this) }
    val repository: ReceiptRepository by lazy {
        ReceiptRepository(database.receiptDao(), database.expenseDao(), preferencesStore)
    }
}
