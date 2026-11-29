package com.appautomation.presentation.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.appautomation.presentation.viewmodel.SettingsViewModel
import com.appautomation.presentation.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onPermissionsGranted: () -> Unit,
    /** Set when opened from Today's settings icon: shows a back arrow and the work settings. */
    onBack: (() -> Unit)? = null,
    onNavigateToRun: () -> Unit = {}
) {
    val permissionsState by viewModel.permissionsState.collectAsState()
    val registerProfile by viewModel.registerProfile.collectAsState()
    val isSettings = onBack != null
    val allGranted = permissionsState.accessibilityEnabled && permissionsState.usageStatsGranted && permissionsState.overlayPermissionGranted
    
    // Auto-continue only when the screen was opened to grant something; opened from the
    // Today screen's settings icon (all granted) it stays, so the sign-up profile can be edited.
    val openedIncomplete = remember {
        !(permissionsState.accessibilityEnabled && permissionsState.usageStatsGranted && permissionsState.overlayPermissionGranted)
    }
    LaunchedEffect(permissionsState) {
        if (openedIncomplete &&
            permissionsState.accessibilityEnabled && 
            permissionsState.usageStatsGranted && 
            permissionsState.overlayPermissionGranted) {
            onPermissionsGranted()
        }
    }
    
    // Refresh permissions when screen comes back to focus
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) {
        val job = scope.launch {
            while (isActive) {
                delay(2000) // Check every 2 seconds instead of 1
                viewModel.checkPermissions()
            }
        }
        onDispose {
            job.cancel()
        }
    }
    
    val t = AppTheme.tokens
    Scaffold(
        containerColor = t.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.background, titleContentColor = t.ink, navigationIconContentColor = t.ink),
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Kembali") }
                },
                title = {
                    Column {
                        Text(if (isSettings) "Pengaturan HP" else "Izin", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            if (isSettings) "Berlaku untuk HP ini saja" else "Sekali di tiap HP tester",
                            style = MaterialTheme.typography.bodyMedium,
                            color = t.muted
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isSettings) {
                SectionLabel("Kerja")
                DurationCard(viewModel)
                Spacer(modifier = Modifier.height(16.dp))
                if (allGranted) {
                    MissingAppsCard(viewModel, onNavigateToRun)
                    Spacer(modifier = Modifier.height(24.dp))
                }
                SectionLabel("Izin")
            }
            Text(
                "Izin ini dibutuhkan agar app bisa menekan tombol di Play Store dan app lain.",
                style = MaterialTheme.typography.bodyLarge,
                color = t.muted,
                modifier = Modifier.fillMaxWidth()
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            // Accessibility Service Permission
            PermissionCard(
                title = "Accessibility Service",
                description = "Menekan Install, Update, konfirmasi hapus, dan mengisi form login",
                icon = Icons.Default.Accessibility,
                isGranted = permissionsState.accessibilityEnabled,
                onClick = { viewModel.openAccessibilitySettings() }
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Usage Stats Permission
            PermissionCard(
                title = "Usage Stats",
                description = "Mendeteksi app mana yang sedang di depan",
                icon = Icons.Default.Analytics,
                isGranted = permissionsState.usageStatsGranted,
                onClick = { viewModel.openUsageStatsSettings() }
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Notifications (Android 13+): without it the foreground progress
            // notification — with its Pause/Stop buttons — is silently hidden.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val notificationLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { viewModel.checkPermissions() }
                PermissionCard(
                    title = "Notifikasi",
                    description = "Progres + tombol Jeda/Hentikan saat \"Jalankan semua\" berjalan",
                    icon = Icons.Default.Notifications,
                    isGranted = permissionsState.notificationPermissionGranted,
                    isOptional = true,
                    onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                )

                Spacer(modifier = Modifier.height(16.dp))
            }

            // Overlay Permission (for floating timer)
            PermissionCard(
                title = "Tampil di atas app lain",
                description = "Timer mengambang saat Test, dan membawa app kembali ke depan",
                icon = Icons.Default.BubbleChart,
                isGranted = permissionsState.overlayPermissionGranted,
                onClick = { viewModel.openOverlaySettings() }
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            registerProfile?.let { profile ->
                RegisterProfileCard(profile = profile, onSaveEmail = viewModel::saveRegisterEmail)
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Not a permission, but the pipeline silently fails without it.
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = t.warnSoft, contentColor = t.onWarnSoft)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Akun tester", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Chrome dan Play Store di HP ini harus login dengan akun tester yang sama. Tanpa itu, tombol \"Become a tester\" dan Install tidak muncul.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (allGranted) {
                if (!isSettings) Button(
                    onClick = onPermissionsGranted,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Lanjut")
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            "Aktifkan izin di atas dulu",
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isGranted: Boolean,
    onClick: () -> Unit,
    isOptional: Boolean = false
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (isGranted) {
            CardDefaults.cardColors(
                containerColor = AppTheme.tokens.okSoft,
                contentColor = AppTheme.tokens.onOkSoft
            )
        } else {
            CardDefaults.cardColors(containerColor = AppTheme.tokens.surface)
        },
        border = androidx.compose.foundation.BorderStroke(1.dp, if (isGranted) AppTheme.tokens.ok else AppTheme.tokens.border)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = if (isGranted) 
                        AppTheme.tokens.onOkSoft 
                    else 
                        MaterialTheme.colorScheme.onSurface
                )
                
                Spacer(modifier = Modifier.width(16.dp))
                
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isGranted) 
                                AppTheme.tokens.onOkSoft 
                            else 
                                MaterialTheme.colorScheme.onSurface
                        )
                        if (isOptional) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "(opsional)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        description,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isGranted) 
                            AppTheme.tokens.onOkSoft 
                        else 
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                if (isGranted) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "Aktif",
                        tint = AppTheme.tokens.onOkSoft,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            
            if (!isGranted) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Buka pengaturan")
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelLarge, color = AppTheme.tokens.muted,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    )
}

/** Minutes per app for every Test (MULAI and Manual). A stepper: no dialog, no typing. */
@Composable
private fun DurationCard(viewModel: SettingsViewModel) {
    val t = AppTheme.tokens
    val minutes by viewModel.durationMinutes.collectAsState()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = t.surface, contentColor = t.ink),
        border = androidx.compose.foundation.BorderStroke(1.dp, t.border)
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(32.dp), tint = t.ink)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text("Lama test per app", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Dipakai MULAI dan Manual", style = MaterialTheme.typography.bodySmall, color = t.muted)
            }
            IconButton(
                onClick = { viewModel.setDurationMinutes(minutes - 1) },
                enabled = minutes > SettingsViewModel.MIN_DURATION
            ) { Icon(Icons.Default.Remove, contentDescription = "Kurangi 1 menit") }
            Text("$minutes mnt", style = MaterialTheme.typography.titleMedium, modifier = Modifier.widthIn(min = 56.dp), textAlign = TextAlign.Center)
            IconButton(
                onClick = { viewModel.setDurationMinutes(minutes + 1) },
                enabled = minutes < SettingsViewModel.MAX_DURATION
            ) { Icon(Icons.Default.Add, contentDescription = "Tambah 1 menit") }
        }
    }
}

/** Active web apps missing on this phone, with "Pasang semua" (moved here from the old Test tab). */
@Composable
private fun MissingAppsCard(viewModel: SettingsViewModel, onNavigateToRun: () -> Unit) {
    val t = AppTheme.tokens
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val missing by viewModel.missing.collectAsState()
    var confirm by remember { mutableStateOf(false) }

    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) viewModel.refreshMissing()
        }
        lifecycleOwner.lifecycle.addObserver(o)
        onDispose { lifecycleOwner.lifecycle.removeObserver(o) }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = t.surface, contentColor = t.ink),
        border = androidx.compose.foundation.BorderStroke(1.dp, t.border)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(32.dp), tint = t.ink)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("App web di HP ini", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val line = when (val m = missing) {
                        SettingsViewModel.Missing.Loading -> "Memeriksa daftar web…"
                        SettingsViewModel.Missing.Unavailable -> "Daftar web belum termuat. Cek internet."
                        is SettingsViewModel.Missing.Ready ->
                            if (m.apps.isEmpty()) "Semua app web sudah terpasang" else "${m.apps.size} app belum terpasang"
                    }
                    val ok = (missing as? SettingsViewModel.Missing.Ready)?.apps?.isEmpty() == true
                    Text(line, style = MaterialTheme.typography.bodySmall, color = if (ok) t.ok else t.muted)
                }
            }
            when (val m = missing) {
                SettingsViewModel.Missing.Unavailable -> {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { viewModel.refreshMissing() }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Coba lagi") }
                }
                is SettingsViewModel.Missing.Ready -> if (m.apps.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { confirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = t.cta, contentColor = t.onCta),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text("Pasang semua (${m.apps.size})") }
                }
                else -> Unit
            }
        }
    }

    val count = (missing as? SettingsViewModel.Missing.Ready)?.apps?.size ?: 0
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Pasang $count app?") },
            text = { Text("App dari daftar web dipasang satu per satu lewat Play Store (gabung tes dulu bila perlu). Butuh kuota dan ruang penyimpanan. HP jangan disentuh selama berjalan.") },
            confirmButton = {
                Button(onClick = {
                    confirm = false
                    scope.launch {
                        when (val r = viewModel.installMissing()) {
                            com.appautomation.service.daily.DailyRunManager.StartResult.Started -> {
                                context.startForegroundService(android.content.Intent(context, com.appautomation.service.AutomationForegroundService::class.java))
                                onNavigateToRun()
                            }
                            com.appautomation.service.daily.DailyRunManager.StartResult.Busy ->
                                android.widget.Toast.makeText(context, "Masih ada proses berjalan", android.widget.Toast.LENGTH_SHORT).show()
                            com.appautomation.service.daily.DailyRunManager.StartResult.NothingToDo -> {
                                android.widget.Toast.makeText(context, "Semua app web sudah terpasang", android.widget.Toast.LENGTH_SHORT).show()
                                viewModel.refreshMissing()
                            }
                            is com.appautomation.service.daily.DailyRunManager.StartResult.Error ->
                                android.widget.Toast.makeText(context, r.message, android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("Pasang semua") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Batal") } }
        )
    }
}

/**
 * The identity the AI uses when an app without credentials asks for an account (fase 2).
 * Generated per phone; the operator may add an email so email sign-ups work too.
 */
@Composable
private fun RegisterProfileCard(profile: com.appautomation.domain.agent.RegisterProfile, onSaveEmail: (String) -> Unit) {
    val t = AppTheme.tokens
    val context = androidx.compose.ui.platform.LocalContext.current
    var email by remember(profile.email) { mutableStateOf(profile.email.orEmpty()) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = t.surface, contentColor = t.ink),
        border = androidx.compose.foundation.BorderStroke(1.dp, t.border)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(32.dp), tint = t.ink)
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Daftar akun otomatis", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Dipakai AI bila app tanpa login minta daftar. Urutan: Google, lalu email. Mentok → Perlu manual.",
                        style = MaterialTheme.typography.bodySmall, color = t.muted
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            ProfileRow("Nama", profile.name)
            ProfileRow("Username", profile.username)
            ProfileRow("Sandi", profile.password) {
                // Sensitive clip: hidden from the clipboard preview/history on Android 13+.
                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                val clip = android.content.ClipData.newPlainText("Sandi", profile.password)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    clip.description.extras = android.os.PersistableBundle().apply { putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true) }
                }
                cm.setPrimaryClip(clip)
                android.widget.Toast.makeText(context, "Sandi disalin", android.widget.Toast.LENGTH_SHORT).show()
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email untuk daftar (opsional)") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { onSaveEmail(email) },
                enabled = email.trim() != profile.email.orEmpty() && (email.isBlank() || email.contains('@')),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Simpan email") }
        }
    }
}

@Composable
private fun ProfileRow(label: String, value: String, onCopy: (() -> Unit)? = null) {
    val t = AppTheme.tokens
    Row(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = t.muted, modifier = Modifier.width(88.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge, color = t.ink, modifier = Modifier.weight(1f))
        if (onCopy != null) TextButton(onClick = onCopy) { Text("Salin") }
    }
}
