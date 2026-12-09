package com.appautomation.data.repository

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import com.appautomation.domain.daily.TesterIdentity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The tester holding this phone (owner, 9 Des): the name lives here, the Google account in [RegisterProfileStore]
 * (the AI already signs in with it), the phone name comes from Android settings. Asked once, changeable in Pengaturan HP.
 */
@Singleton
class TesterIdentityStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val registerProfiles: RegisterProfileStore
) {
    /** [storedEmail]: what is saved even if it fails the stricter check, so the dialog can prefill it. */
    data class Identity(val name: String?, val email: String?, val phone: String, val storedEmail: String? = null) {
        val complete: Boolean get() = name != null && email != null
        /** "Linda · Galaxy A71 · border11", or null until both name and email are set. */
        val label: String? get() = if (name != null && email != null) TesterIdentity.label(name, phone, email) else null
    }

    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val name = MutableStateFlow<String?>(null)
    @Volatile private var phone: String = ""
    @Volatile private var loaded = false

    /** Emits only after the stored values are read, so a first frame never mistakes "not read yet" for "not set". */
    val identity: Flow<Identity> = combine(name, registerProfiles.profile) { n, p ->
        Identity(n, TesterIdentity.validEmail(p?.email), phone, p?.email)
    }.onStart { withContext(Dispatchers.IO) { load() } }

    /** False (nothing saved) when the name or email is not valid. */
    @Synchronized
    fun save(rawName: String, rawEmail: String): Boolean {
        val n = TesterIdentity.clean(rawName) ?: return false
        val e = TesterIdentity.validEmail(rawEmail) ?: return false
        load()
        prefs.edit { putString(K_NAME, n) }
        name.value = n
        registerProfiles.setEmail(e)
        return true
    }

    @Synchronized
    private fun load() {
        if (loaded) return
        val settingsName = runCatching { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
        phone = TesterIdentity.deviceName(settingsName, Build.MANUFACTURER, Build.MODEL)
        registerProfiles.get()
        name.value = TesterIdentity.clean(prefs.getString(K_NAME, null))
        loaded = true
    }

    private companion object {
        const val PREFS = "tester_identity"
        const val K_NAME = "name"
    }
}
