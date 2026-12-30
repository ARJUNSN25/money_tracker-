package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

/**
 * Logs structured, PII-redacted diagnostics for Firestore failures without emitting
 * user emails or raw user IDs into Android logcat.
 */
fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = try {
        FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    }

    val providerIds = currentUser?.providerData?.map { it.providerId } ?: emptyList()
    val errorCode = (rootError as? FirebaseFirestoreException)?.code?.name ?: "UNKNOWN"

    val authInfoJson = JSONObject().apply {
        put("isSignedIn", currentUser != null)
        put("emailVerified", currentUser?.isEmailVerified ?: false)
        put("providers", JSONArray(providerIds))
    }

    val errorInfoJson = JSONObject().apply {
        put("errorCode", errorCode)
        put("operationType", operationType.value)
        put("path", redactUserPath(path))
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", jsonString)
    return jsonString
}

private fun redactUserPath(rawPath: String?): String? {
    if (rawPath.isNullOrBlank()) return rawPath
    return rawPath.replace(Regex("^users/[^/]+"), "users/{uid}")
}
