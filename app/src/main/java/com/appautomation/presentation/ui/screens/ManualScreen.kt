package com.appautomation.presentation.ui.screens

import com.appautomation.presentation.ui.components.night.SecondaryButton
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appautomation.data.model.AppInfo
import com.appautomation.presentation.ui.components.EmptyState
import com.appautomation.presentation.ui.components.ErrorState
import com.appautomation.presentation.ui.components.RunButton
import com.appautomation.presentation.ui.components.SkeletonList
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.viewmodel.ManualViewModel
import com.appautomation.service.AutomationForegroundService

/** "Manual": search an app from the web list, tap it, test just that one. Daily work = MULAI on Hari ini. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualScreen(onNavigateToRun: () -> Unit, viewModel: ManualViewModel = hiltViewModel()) {
    val t = AppTheme.tokens
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var picked by remember { mutableStateOf<AppInfo?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) viewModel.refresh() }
        lifecycleOwner.lifecycle.addObserver(o)
        onDispose { lifecycleOwner.lifecycle.removeObserver(o) }
    }

    val shown = remember(state.apps, query) {
        if (query.isBlank()) state.apps
        else state.apps.filter { it.appName.contains(query, ignoreCase = true) || it.packageName.contains(query, ignoreCase = true) }
    }

    Scaffold(
        containerColor = t.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.background, titleContentColor = t.ink),
                title = {
                    Column {
                        Text("Manual", style = MaterialTheme.typography.titleLarge)
                        Text("Untuk sesekali: tes 1 app tertentu", style = MaterialTheme.typography.bodyMedium, color = t.muted)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = AppSpace.gutter, vertical = AppSpace.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpace.xs)
        ) {
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text("Cari app…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Hapus pencarian") } },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(AppSpace.sm))
            }
            when {
                state.loading -> item { SkeletonList(rows = 6) }
                state.error != null -> item { ErrorState("Daftar app dari web belum bisa dimuat. Cek internet, lalu coba lagi.", onRetry = { viewModel.subscribeWeb(retry = true) }) }
                state.apps.isEmpty() -> item {
                    EmptyState(Icons.Default.Apps, "Belum ada app dari daftar web", "Di sini hanya app yang sedang dites (ada di admin web) dan sudah terpasang di HP ini.")
                }
                shown.isEmpty() -> item { EmptyState(Icons.Default.Search, "Tidak ketemu", "Tidak ada app yang cocok dengan \"$query\".") }
                else -> items(shown, key = { it.packageName }) { app ->
                    AppRow(app, tested = app.packageName in state.tested, onClick = { picked = app })
                }
            }
            item { Spacer(Modifier.height(AppSpace.xxl)) }
        }
    }

    picked?.let { app ->
        ModalBottomSheet(onDismissRequest = { picked = null }, containerColor = t.surface) {
            Column(Modifier.padding(horizontal = AppSpace.xl).padding(bottom = AppSpace.xxl)) {
                Text(app.appName, style = MaterialTheme.typography.titleLarge, color = t.ink)
                Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = t.muted)
                if (app.packageName in state.tested) {
                    Spacer(Modifier.height(AppSpace.xs))
                    Text("Sudah dites hari ini", style = MaterialTheme.typography.labelLarge, color = t.ok)
                }
                Spacer(Modifier.height(AppSpace.lg))
                RunButton(title = "Test app ini", subtitle = "${state.durationMinutes} mnt · buka & interaksi acak") {
                    when (val r = viewModel.testOne(app)) {
                        ManualViewModel.StartResult.Started -> {
                            picked = null
                            context.startForegroundService(Intent(context, AutomationForegroundService::class.java))
                            onNavigateToRun()
                        }
                        is ManualViewModel.StartResult.Refused -> Toast.makeText(context, r.message, Toast.LENGTH_LONG).show()
                    }
                }
                Spacer(Modifier.height(AppSpace.sm))
                SecondaryButton(onClick = { viewModel.openPlayStore(app.packageName) }, modifier = Modifier.fillMaxWidth().heightIn(min = AppSpace.touch)) {
                    Text("Buka di Play Store")
                }
                Spacer(Modifier.height(AppSpace.md))
                Text("Kerja harian (semua app) cukup lewat MULAI di Hari ini.", style = MaterialTheme.typography.bodySmall, color = t.muted)
            }
        }
    }
}

@Composable
private fun AppRow(app: AppInfo, tested: Boolean, onClick: () -> Unit) {
    val t = AppTheme.tokens
    val icon = remember(app.packageName) { app.icon?.toBitmap()?.asImageBitmap() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = "Pilih ${app.appName}", onClick = onClick)
            .padding(horizontal = AppSpace.sm, vertical = AppSpace.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)))
        else Icon(Icons.Default.Apps, contentDescription = null, tint = t.muted, modifier = Modifier.size(44.dp))
        Spacer(Modifier.width(AppSpace.md))
        Column(Modifier.weight(1f)) {
            Text(app.appName, style = MaterialTheme.typography.titleMedium, color = t.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = t.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (tested) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = t.ok, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(AppSpace.xs))
            Text("dites", style = MaterialTheme.typography.labelLarge, color = t.ok)
        } else {
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = t.muted)
        }
    }
}
