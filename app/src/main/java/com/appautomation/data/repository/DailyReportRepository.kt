package com.appautomation.data.repository

import android.util.Log
import com.appautomation.domain.daily.DailyReport
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import javax.inject.Inject
import javax.inject.Singleton

/** Writes this phone's daily report (Fase 3 P3). Fire-and-forget: Firestore queues it offline, a failure is only logged. */
@Singleton
class DailyReportRepository @Inject constructor(private val firestore: FirebaseFirestore) {

    fun write(date: String, deviceId: String, doc: Map<String, Any>) {
        firestore.collection(DailyReport.COLLECTION)
            .document(DailyReport.docId(date, deviceId))
            // Field-level replace: a stale reason never survives, a missing "stages" keeps the stored times.
            .set(doc, SetOptions.mergeFields(doc.keys.toList()))
            .addOnFailureListener { Log.w("DailyReport", "report not written", it) }
    }
}
