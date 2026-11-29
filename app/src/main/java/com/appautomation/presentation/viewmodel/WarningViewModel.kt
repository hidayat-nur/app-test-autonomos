package com.appautomation.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.appautomation.data.repository.MasterWarningRepository
import com.appautomation.domain.daily.WarningFlags
import com.appautomation.service.AppLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class WarningUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val fromCache: Boolean = false,
    val apps: List<WarningFlags.WarningApp> = emptyList(),
    val installed: Set<String> = emptySet()
)

/** "Warning" tab: every active app the owner flagged in the admin web, installed ones marked. */
@HiltViewModel
class WarningViewModel @Inject constructor(
    repository: MasterWarningRepository,
    private val launcher: AppLauncher
) : ViewModel() {

    private val refresh = MutableStateFlow(0)

    private val resubscribe = MutableStateFlow(0)

    // Each retry starts a fresh Firestore listener (one that errored is dead for good).
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<WarningUiState> = combine(resubscribe.flatMapLatest { repository.observe() }, refresh) { result, _ -> result }
        .map { result ->
            when (result) {
                is MasterWarningRepository.Result.Error -> WarningUiState(loading = false, error = result.message)
                is MasterWarningRepository.Result.Ok -> WarningUiState(
                    loading = false,
                    fromCache = result.fromCache,
                    apps = result.apps,
                    installed = result.apps.map { it.packageName }.filter { it.isNotBlank() && launcher.isAppInstalled(it) }.toSet()
                )
            }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WarningUiState())

    /** Re-check "terpasang" when the tab comes back (apps may have been installed meanwhile). */
    fun refreshInstalled() { refresh.value++ }

    fun retry() { resubscribe.value++ }
}
