package com.appautomation.data.repository

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.appautomation.domain.agent.RegisterProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * This phone's sign-up identity: generated once on first use and kept (app-private prefs, excluded
 * from backup like the rest of the app data). The operator may add an email on the Izin screen.
 */
@Singleton
class RegisterProfileStore @Inject constructor(@ApplicationContext context: Context) {

    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val _profile = MutableStateFlow<RegisterProfile?>(null)
    val profile: StateFlow<RegisterProfile?> = _profile.asStateFlow()

    @Synchronized
    fun get(): RegisterProfile {
        _profile.value?.let { return it }
        val stored = prefs.getString(K_NAME, null)?.let { name ->
            RegisterProfile(name, prefs.getString(K_USER, "")!!, prefs.getString(K_PASS, "")!!, prefs.getString(K_EMAIL, null))
        }
        val p = stored ?: RegisterProfile.generate().also { save(it) }
        _profile.value = p
        return p
    }

    @Synchronized
    fun setEmail(email: String?) {
        val p = get().copy(email = email?.trim()?.takeIf { it.contains('@') })
        save(p)
        _profile.value = p
    }

    private fun save(p: RegisterProfile) {
        prefs.edit {
            putString(K_NAME, p.name); putString(K_USER, p.username); putString(K_PASS, p.password); putString(K_EMAIL, p.email)
        }
    }

    private companion object {
        const val PREFS = "register_profile"
        const val K_NAME = "name"
        const val K_USER = "username"
        const val K_PASS = "password"
        const val K_EMAIL = "email"
    }
}
