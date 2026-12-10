package com.appautomation.data.repository

import android.os.SystemClock
import android.util.Log
import com.appautomation.domain.daily.ActiveList
import com.appautomation.domain.daily.ServerMemo
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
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

    private val memo = ServerMemo<ActivePackages.Ok>(SystemClock::elapsedRealtime)
    private val _lastServer = MutableStateFlow<ActivePackages.Ok?>(null)
    /** The newest list the server gave this process (never a cache answer); null until [fresh] succeeded once. */
    val lastServer: StateFlow<ActivePackages.Ok?> = _lastServer.asStateFlow()

    /**
     * The server's list of active web apps (rules in [ActiveList]): reused 10 min; a silent server gives a server
     * answer under 6 h old, else null. What gets tested must never come from the cache, which can be weeks old.
     */
    suspend fun fresh(retry: Boolean = false): ActivePackages.Ok? = memo.get(retry) {
        ActiveList.firstFromServer(observeActivePackages()) { it is ActivePackages.Ok && !it.fromCache } as? ActivePackages.Ok
    }.also { _lastServer.value = memo.last }   // memo.last is @Volatile: safe to read outside its lock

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
