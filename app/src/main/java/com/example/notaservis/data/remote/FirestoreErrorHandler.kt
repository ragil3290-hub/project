package com.example.notaservis.data.remote

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

object FirestoreErrorHandler {
    private const val TAG = "FirestoreError"

    fun handleFirestoreError(
        exception: Throwable,
        operationType: OperationType,
        path: String?
    ) {
        if (exception is CancellationException) throw exception

        val user = runCatching { Firebase.auth.currentUser }.getOrNull()
        val providers = JSONArray().apply {
            user?.providerData?.forEach { info ->
                put(info.providerId)
            }
        }

        val payload = JSONObject().apply {
            put("error", exception.message ?: exception.javaClass.simpleName)
            put("operationType", operationType.value)
            put("path", path ?: JSONObject.NULL)
            put("authInfo", JSONObject().apply {
                put("userId", user?.uid ?: JSONObject.NULL)
                put("isEmailVerified", user?.isEmailVerified ?: false)
                put("providerIds", providers)
            })
        }

        Log.e(TAG, payload.toString(), exception)
    }

    fun formatFriendlyMessage(exception: Throwable): String {
        val raw = exception.message.orEmpty()
        return when {
            raw.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "Izin akses cloud ditolak. Pastikan Anda masuk dengan akun Google yang benar."
            raw.contains("UNAVAILABLE", ignoreCase = true) || raw.contains("network", ignoreCase = true) ->
                "Koneksi internet terputus. Data tetap tersimpan aman secara lokal."
            raw.contains("UNAUTHENTICATED", ignoreCase = true) ->
                "Sesi login Google berakhir. Silakan masuk kembali."
            else -> "Sinkronisasi gagal: ${raw.ifBlank { "Periksa koneksi internet." }}"
        }
    }
}
