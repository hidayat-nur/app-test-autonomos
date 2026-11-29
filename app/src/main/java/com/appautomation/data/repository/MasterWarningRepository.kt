package com.appautomation.data.repository

import android.util.Log
import com.appautomation.domain.daily.WarningFlags
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Apps the owner flagged with a Warning in the admin web (master_apps.warning). Read-only, live. */
@Singleton
class MasterWarningRepository @Inject constructor(private val firestore: FirebaseFirestore) {

    sealed class Result {
        data class Ok(val apps: List<WarningFlags.WarningApp>, val fromCache: Boolean) : Result()
        data class Error(val message: String) : Result()
    }

    fun observe(): Flow<Result> = callbackFlow {
        val reg = firestore.collection("master_apps").whereEqualTo("warning", true)
            // Metadata changes too: the cache→server switch often carries the same documents, and without it
            // the "Offline" banner would stay up although the phone is online (same fix as the Today screen).
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) {
                    Log.w("MasterWarningRepo", "warnings unavailable", err)
                    trySend(Result.Error(err.message ?: "Daftar warning tidak bisa dimuat"))
                    close()   // dead listener: end the flow so a retry re-subscribes
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().map { d ->
                    WarningFlags.MasterRow(
                        id = d.id,
                        packageName = d.getString("packageName").orEmpty(),
                        warning = d.getBoolean("warning") == true,
                        note = d.getString("warningNote").orEmpty(),
                        status = d.getString("status").orEmpty(),
                        appName = d.getString("appName") ?: d.getString("clientName").orEmpty(),
                        updatedAt = d.getLong("updatedAt") ?: 0L
                    )
                }
                trySend(Result.Ok(WarningFlags.activeApps(rows), fromCache = snap?.metadata?.isFromCache == true))
            }
        awaitClose { reg.remove() }
    }
}
