package com.appautomation.data.repository

import android.util.Log
import com.appautomation.data.model.DailyTask
import com.appautomation.data.model.TaskType
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DailyTaskRepository @Inject constructor(
    private val firestore: FirebaseFirestore
) {
    private val tasksCollection = firestore.collection("daily_tasks")

    /**
     * Get tasks by date as Flow
     */
    fun getTasksByDate(date: String): Flow<List<DailyTask>> = callbackFlow {
        val listener = tasksCollection
            .whereEqualTo("date", date)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                
                val tasks = snapshot?.documents?.map { doc ->
                    DailyTask.fromMap(doc.id, doc.data ?: emptyMap())
                }?.sortedBy { it.createdAt } ?: emptyList()
                
                trySend(tasks)
            }
        
        awaitClose { listener.remove() }
    }

    /** Tasks plus whether the snapshot came from the local cache (offline banner). */
    data class TaskSnapshot(val tasks: List<DailyTask>, val fromCache: Boolean)

    fun observeTasks(date: String): Flow<TaskSnapshot> = callbackFlow {
        // MetadataChanges.INCLUDE: without it the first (cached) snapshot is never followed by a
        // "now from server" event unless the data changes, so the offline banner would stick.
        val listener = tasksCollection
            .whereEqualTo("date", date)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val tasks = snapshot?.documents?.map { doc ->
                    DailyTask.fromMap(doc.id, doc.data ?: emptyMap())
                }?.sortedBy { it.createdAt } ?: emptyList()
                trySend(TaskSnapshot(tasks, snapshot?.metadata?.isFromCache == true))
            }
        awaitClose { listener.remove() }
    }

    /**
     * Get tasks grouped by type for a specific date
     */
    fun getTasksGroupedByType(date: String): Flow<Map<TaskType, List<DailyTask>>> = callbackFlow {
        val listener = tasksCollection
            .whereEqualTo("date", date)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                
                val tasks = snapshot?.documents?.map { doc ->
                    DailyTask.fromMap(doc.id, doc.data ?: emptyMap())
                }?.sortedBy { it.createdAt } ?: emptyList()
                
                val grouped = tasks.groupBy { it.taskType }
                trySend(grouped)
            }
        
        awaitClose { listener.remove() }
    }

    /**
     * The day's tasks from this phone's Firestore cache only: no server read, so no quota. Empty when nothing is
     * cached yet (the Today screen and a run fill the cache).
     */
    suspend fun cachedTasks(date: String): List<DailyTask> = try {
        tasksCollection.whereEqualTo("date", date).get(Source.CACHE).await()
            .documents.map { doc -> DailyTask.fromMap(doc.id, doc.data ?: emptyMap()) }
            .sortedBy { it.createdAt }
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Log.w("DailyTaskRepo", "cached tasks unavailable", e); emptyList()
    }

    // Write operations (add, update, delete) are disabled in the Android app.
    // Admin CRUD is handled via a separate web interface.


    // getAllTasks is not exposed in the Android app; admin uses web interface.

}
