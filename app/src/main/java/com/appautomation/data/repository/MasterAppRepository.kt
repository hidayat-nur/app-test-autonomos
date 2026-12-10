package com.appautomation.data.repository

import android.os.SystemClock
import android.util.Log
import com.appautomation.domain.daily.ActiveList
import com.appautomation.domain.daily.ServerMemo
import com.google.firebase.firestore.AggregateField
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** Packages of the apps the team is testing right now (admin web master_apps, status PUBLISHED). Read-only, live. */
@Singleton
class MasterAppRepository @Inject constructor(private val firestore: FirebaseFirestore) {

    /** One active web app, enough to install it from Play (opt-in link + store page). */
    data class ActiveApp(val packageName: String, val appName: String, val acceptUrl: String, val playStoreUrl: String)

    sealed class ActivePackages {
        /** [stamp] = server fingerprint "count|sum(updatedAt)" taken just before this list was read; null = none (see [fresh]). */
        data class Ok(
            val packages: Set<String>,
            val fromCache: Boolean,
            val apps: List<ActiveApp> = emptyList(),
            val stamp: String? = null
        ) : ActivePackages() {
            /** Offline with nothing cached: Firestore answers "empty, from cache" — that is not a real empty list. */
            val isUnknown: Boolean get() = fromCache && packages.isEmpty()
        }
        data class Error(val message: String) : ActivePackages()
    }

    private val published = firestore.collection("master_apps").whereEqualTo("status", "PUBLISHED")
    private val memo = ServerMemo<ActivePackages.Ok>(SystemClock::elapsedRealtime) { it.stamp }
    private val _lastServer = MutableStateFlow<ActivePackages.Ok?>(null)
    /** The newest list the server gave this process (never a cache answer); null until [fresh] succeeded once. */
    val lastServer: StateFlow<ActivePackages.Ok?> = _lastServer.asStateFlow()

    /**
     * The server's list of active web apps (rules in [ActiveList] / [ServerMemo]): reused 2 min, then re-read only when
     * the server's fingerprint changed (v1.14: 1 read instead of ~220); a silent server gives a server answer under
     * 6 h old, else null. What gets tested must never come from the cache, which can be weeks old.
     */
    suspend fun fresh(retry: Boolean = false): ActivePackages.Ok? = memo.get(retry, stamp = ::serverStamp) { stamp ->
        // The fingerprint was taken BEFORE the list: a change in between makes the next check read again (never the reverse).
        (ActiveList.firstFromServer(observeActivePackages()) { it is ActivePackages.Ok && !it.fromCache } as? ActivePackages.Ok)
            ?.copy(stamp = stamp)
    }.also { _lastServer.value = memo.last }   // memo.last is @Volatile: safe to read outside its lock

    /**
     * Fingerprint of the PUBLISHED masters straight from the server (one aggregation = 1 read); null = no answer.
     * Needs the composite index master_apps (status, updatedAt); without it Firestore refuses and the list is read in full.
     */
    private suspend fun serverStamp(): String? = withTimeoutOrNull(STAMP_TIMEOUT_MS) {
        try {
            val updated = AggregateField.sum("updatedAt")
            val snap = published.aggregate(AggregateField.count(), updated).get(AggregateSource.SERVER).await()
            stampOf(snap.count, snap.get(updated))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("MasterAppRepo", "fingerprint unavailable", e)
            null
        }
    }

    fun observeActivePackages(): Flow<ActivePackages> = callbackFlow {
        val reg = published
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

    private companion object {
        /** Short: a silent server must not add a long wait before the full read that follows. */
        const val STAMP_TIMEOUT_MS = 8_000L

        /** A fractional sum (a non-integer updatedAt somewhere) gives no fingerprint: the list is then always re-read. */
        fun stampOf(count: Long, sum: Any?): String? = when (sum) {
            is Long, is Int -> "$count|${(sum as Number).toLong()}"
            null -> "$count|0"
            is Number -> sum.toDouble().takeIf { it % 1.0 == 0.0 }?.let { "$count|${it.toLong()}" }
            else -> null
        }
    }
}
