package com.example.notaservis.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.notaservis.data.model.ReceiptRecord
import com.example.notaservis.data.model.StoreProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nota_servis_prefs")

class PreferencesStore(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val STORE_PROFILE = stringPreferencesKey("hic_store_profile_v1")
        val STORE_UPDATED_AT = longPreferencesKey("hic_store_updated_at_v1")
        val DRAFT_RECEIPT = stringPreferencesKey("hic_draft_receipt_v1")
    }

    val storeProfile: Flow<StoreProfile> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.STORE_PROFILE]
        if (raw.isNullOrBlank()) {
            StoreProfile.Default
        } else {
            runCatching { json.decodeFromString<StoreProfile>(raw) }
                .getOrDefault(StoreProfile.Default)
        }
    }

    val storeUpdatedAt: Flow<Long> = context.dataStore.data.map { prefs ->
        prefs[Keys.STORE_UPDATED_AT] ?: 0L
    }

    val draftReceipt: Flow<ReceiptRecord?> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.DRAFT_RECEIPT]
        if (raw.isNullOrBlank()) {
            null
        } else {
            runCatching { json.decodeFromString<ReceiptRecord>(raw) }.getOrNull()
        }
    }

    suspend fun saveStoreProfile(
        profile: StoreProfile,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.STORE_PROFILE] = json.encodeToString(profile)
            prefs[Keys.STORE_UPDATED_AT] = updatedAt
        }
    }

    suspend fun saveDraftReceipt(draft: ReceiptRecord) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DRAFT_RECEIPT] = json.encodeToString(draft)
        }
    }
}
