package com.appautomation.data.repository

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** This install's id for the AI proxy's per-phone quota: a random UUID made once, kept in app-private prefs. */
@Singleton
class DeviceIdStore @Inject constructor(@ApplicationContext private val context: Context) {

    @Volatile private var cached: String? = null

    @Synchronized
    fun get(): String {
        cached?.let { return it }
        val prefs = context.getSharedPreferences("device", Context.MODE_PRIVATE)
        val id = prefs.getString("id", null) ?: UUID.randomUUID().toString().also { prefs.edit { putString("id", it) } }
        cached = id
        return id
    }
}
