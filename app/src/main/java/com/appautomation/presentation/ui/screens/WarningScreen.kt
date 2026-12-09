package com.appautomation.presentation.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appautomation.domain.daily.WarningFlags
import com.appautomation.presentation.ui.components.EmptyState
import com.appautomation.presentation.ui.components.ErrorState
import com.appautomation.presentation.ui.components.OfflineBanner
import com.appautomation.presentation.ui.components.SkeletonList
import com.appautomation.presentation.ui.theme.AppRadius
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.viewmodel.WarningViewModel
import com.appautomation.util.UrlOpener

/** "App gagal" tab: every active app the owner flagged with a Warning in the admin web, so the team knows which apps failed before. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarningScreen(viewModel: WarningViewModel) {
    val t = AppTheme.tokens
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Apps may get installed while the tab is in the background: re-check "Terpasang" on return.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) viewModel.refreshInstalled() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = t.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.background, titleContentColor = t.ink),
                title = {
                    Column {
                        Text("App gagal", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (state.loading) "App yang pernah gagal di test" else "App yang pernah gagal di test · ${state.apps.size} app",
                            style = MaterialTheme.typography.bodyMedium, color = t.muted
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = AppSpace.gutter, vertical = AppSpace.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
        ) {
            when {
                state.loading -> item { SkeletonList(rows = 5) }
                state.error != null -> item { ErrorState(state.error!!, onRetry = { viewModel.retry() }) }
                state.apps.isEmpty() -> item {
                    EmptyState(Icons.Default.CheckCircle, "Tidak ada app gagal", "App yang diberi Warning di admin web akan muncul di sini.")
                }
                else -> {
                    if (state.fromCache) item { OfflineBanner() }
                    items(state.apps, key = { it.id }) { app ->
                        WarningAppCard(app, installed = app.packageName in state.installed)
                    }
                    item { Spacer(Modifier.height(AppSpace.xxl)) }
                }
            }
        }
    }
}

/** One flagged app: warn strip, name, package, the owner's note, installed on this phone or not. Tap = Play Store. */
@Composable
private fun WarningAppCard(app: WarningFlags.WarningApp, installed: Boolean) {
    val t = AppTheme.tokens
    val context = LocalContext.current
    // A shift-board row like TaskCard: no card, warn strip, hairline below.
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (app.packageName.isNotBlank()) Modifier.clickable(onClickLabel = "Buka di Play Store") { UrlOpener.openPlayStore(context, app.packageName) }
                    else Modifier
                )
                .height(IntrinsicSize.Min)
        ) {
            Box(Modifier.padding(vertical = AppSpace.md).width(3.dp).fillMaxHeight().background(t.warn, RoundedCornerShape(2.dp)))
            Column(Modifier.weight(1f).padding(start = AppSpace.md, top = AppSpace.md, bottom = AppSpace.md)) {
                Text(app.appName, style = MaterialTheme.typography.titleMedium, color = t.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (app.packageName.isNotBlank()) {
                    Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = t.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = AppSpace.sm)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(AppRadius.control))
                            .background(t.warnSoft)
                            .padding(horizontal = AppSpace.sm, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = t.onWarnSoft, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(AppSpace.xs))
                        Text(app.note, style = MaterialTheme.typography.labelLarge, color = t.onWarnSoft)
                    }
                    Spacer(Modifier.weight(1f))
                    if (installed) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = t.ok, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(AppSpace.xs))
                        Text("Terpasang", style = MaterialTheme.typography.labelLarge, color = t.ok)
                    } else {
                        Text("Belum terpasang", style = MaterialTheme.typography.labelLarge, color = t.muted)
                    }
                }
            }
        }
        Divider(color = t.line, thickness = 1.dp)
    }
}
