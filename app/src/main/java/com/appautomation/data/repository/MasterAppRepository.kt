package com.appautomation.data.repository

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Packages of the apps the team is testing right now (admin web master_apps, status PUBLISHED). Read-only, live. */
@Singleton
class MasterAppRepository @Inject constructor(private val firestore: FirebaseFirestore) {

    sealed class ActivePackages {
        data class Ok(val packages: Set<String>, val fromCache: Boolean) : ActivePackages() {
            /** Offline with nothing cached: Firestore answers "empty, from cache" — that is not a real empty list. */
            val isUnknown: Boolean get() = fromCache && packages.isEmpty()
        }
        data class Error(val message: String) : ActivePackages()
    }

    fun observeActivePackages(): Flow<ActivePackages> = callbackFlow {
        val reg = firestore.collection("master_apps").whereEqualTo("status", "PUBLISHED")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                if (err != null) {
                    Log.w("MasterAppRepo", "active apps unavailable", err)
                    trySend(ActivePackages.Error(err.message ?: "Daftar app web tidak bisa dimuat"))
                    close()   // a Firestore listener is dead after an error: end the flow so "Coba lagi" re-subscribes
                    return@addSnapshotListener
                }
                val pkgs = snap?.documents.orEmpty().mapNotNull { it.getString("packageName")?.trim()?.takeIf { p -> p.isNotEmpty() } }.toSet()
                trySend(ActivePackages.Ok(pkgs, fromCache = snap?.metadata?.isFromCache == true))
            }
        awaitClose { reg.remove() }
    }
}
