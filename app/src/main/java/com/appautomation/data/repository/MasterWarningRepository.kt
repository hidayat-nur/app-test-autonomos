package com.appautomation.data.repository

import android.util.Log
import com.appautomation.domain.daily.WarningFlags
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Apps the owner flagged "pernah gagal" in the admin web (master_apps.warning). Read-only, live.
 * Any read error yields an empty map: the markers are a hint, never a reason to break the screen.
 */
@Singleton
class MasterWarningRepository @Inject constructor(private val firestore: FirebaseFirestore) {

    /** packageName -> owner's note ("gagal", "gagal1", …). */
    fun observe(): Flow<Map<String, String>> = callbackFlow {
        val reg = firestore.collection("master_apps").whereEqualTo("warning", true)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("MasterWarningRepo", "warnings unavailable", err)
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val rows = snap?.documents.orEmpty().map { d ->
                    WarningFlags.MasterRow(
                        packageName = d.getString("packageName").orEmpty(),
                        warning = d.getBoolean("warning") == true,
                        note = d.getString("warningNote").orEmpty(),
                        status = d.getString("status").orEmpty()
                    )
                }
                trySend(WarningFlags.fromMasterApps(rows))
            }
        awaitClose { reg.remove() }
    }
}
