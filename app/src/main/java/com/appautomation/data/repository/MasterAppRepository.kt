package com.appautomation.data.repository

import android.util.Log
import com.appautomation.domain.daily.ActiveList
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Packages of the apps the team is testing right now (admin web master_apps, status PUBLISHED). Read-only, live. */
@Singleton
class MasterAppRepository @Inject constructor(private val firestore: FirebaseFirestore) {

    /** One active web app, enough to install it from Play (opt-in link + store page). */
    data class ActiveApp(val packageName: String, val appName: String, val acceptUrl: String, val playStoreUrl: String)

    sealed class ActivePackages {
        data class Ok(val packages: Set<String>, val fromCache: Boolean, val apps: List<ActiveApp> = emptyList()) : ActivePackages() {
            /** Offline with nothing cached: Firestore answers "empty, from cache" — that is not a real empty list. */
            val isUnknown: Boolean get() = fromCache && packages.isEmpty()
        }
        data class Error(val message: String) : ActivePackages()
    }

    private val fetch = Mutex()
    @Volatile private var fetchedAt = 0L
    private val _lastServer = MutableStateFlow<ActivePackages.Ok?>(null)
    /** The newest list the server gave this process (never a cache answer); null until [fresh] succeeded once. */
    val lastServer: StateFlow<ActivePackages.Ok?> = _lastServer.asStateFlow()

    /**
     * The server's list of active web apps, reused for [ActiveList.MAX_AGE_MS]; null when the server does not answer
     * in time. What gets tested must never come from the cache, which can be weeks old (v1.13.1).
     */
    suspend fun fresh(): ActivePackages.Ok? = fetch.withLock {
        _lastServer.value?.takeIf { ActiveList.isFresh(System.currentTimeMillis(), fetchedAt) }?.let { return it }
        val answer = ActiveList.firstFromServer(observeActivePackages()) { it is ActivePackages.Ok && !it.fromCache }
            as? ActivePackages.Ok ?: return null
        fetchedAt = System.currentTimeMillis()
        _lastServer.value = answer
        answer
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
                val apps = snap?.documents.orEmpty().mapNotNull { d ->
                    val pkg = d.getString("packageName")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    ActiveApp(
                        packageName = pkg,
                        appName = d.getString("appName")?.trim()?.takeIf { it.isNotEmpty() } ?: pkg,
                        acceptUrl = d.getString("acceptUrl").orEmpty(),
                        playStoreUrl = d.getString("playStoreUrl").orEmpty()
                    )
                }.distinctBy { it.packageName }
                trySend(ActivePackages.Ok(apps.map { it.packageName }.toSet(), fromCache = snap?.metadata?.isFromCache == true, apps = apps))
            }
        awaitClose { reg.remove() }
    }
}
