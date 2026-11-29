package com.appautomation.presentation.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import com.appautomation.presentation.ui.components.ErrorState
import com.appautomation.presentation.ui.components.EmptyState
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import com.appautomation.data.model.AppInfo
import com.appautomation.data.model.AppSortOption
import com.appautomation.presentation.viewmodel.AppSelectionViewModel
import com.appautomation.service.AutomationForegroundService
import com.appautomation.util.Constants
import com.appautomation.presentation.ui.theme.AppTheme
import androidx.compose.material.icons.filled.List
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSelectionScreen(
    viewModel: AppSelectionViewModel = hiltViewModel(),
    onNavigateToMonitoring: () -> Unit
) {
    val context = LocalContext.current
    val t = AppTheme.tokens
    val installedApps by viewModel.installedApps.collectAsState()
    val selectedApps by viewModel.selectedApps.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val globalDuration by viewModel.globalDurationMinutes.collectAsState()
    val batchSize by viewModel.batchSize.collectAsState()
    val currentBatchIndex by viewModel.currentBatchIndex.collectAsState()
    val testedAppsToday by viewModel.testedAppsToday.collectAsState()
    val sortOption by viewModel.sortOption.collectAsState()
    val webList by viewModel.webList.collectAsState()
    val notInstalled by viewModel.notInstalled.collectAsState()
    var showInstallAllConfirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun startTestAll() {
        when (viewModel.startAllRemaining()) {
            AppSelectionViewModel.StartResult.STARTED -> {
                context.startForegroundService(Intent(context, AutomationForegroundService::class.java))
                onNavigateToMonitoring()
            }
            AppSelectionViewModel.StartResult.BUSY ->
                Toast.makeText(context, "Masih ada proses berjalan. Hentikan dulu di layar Progres.", Toast.LENGTH_SHORT).show()
            AppSelectionViewModel.StartResult.EMPTY ->
                Toast.makeText(context, "Semua app sudah dites hari ini", Toast.LENGTH_SHORT).show()
        }
    }
    
    var showGlobalDurationDialog by remember { mutableStateOf(false) }
    var showBatchSizeDialog by remember { mutableStateOf(false) }
    var showBatchList by remember { mutableStateOf(false) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var showUninstallConfirmDialog by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var refreshTrigger by remember { mutableStateOf(0) }
    
    // Refresh apps list periodically when screen is active
    LaunchedEffect(refreshTrigger) {
        if (refreshTrigger > 0) {
            kotlinx.coroutines.delay(2000) // Wait for uninstall to complete
            viewModel.refreshInstalledApps()
        }
    }
    
    val filteredApps = remember(installedApps, searchQuery, testedAppsToday) {
        val matching = if (searchQuery.isEmpty()) {
            installedApps
        } else {
            installedApps.filter {
                it.appName.contains(searchQuery, ignoreCase = true) ||
                        it.packageName.contains(searchQuery, ignoreCase = true)
            }
        }
        // Not yet tested today on top, so what is left is what you see first.
        com.appautomation.domain.daily.DailyTestPlan.untestedFirst(matching, { it.packageName }, testedAppsToday)
    }
    val summary = remember(installedApps, testedAppsToday, globalDuration) {
        viewModel.daySummary(installedApps, testedAppsToday, globalDuration)
    }
    
    Scaffold(
        containerColor = t.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.background, titleContentColor = t.ink, actionIconContentColor = t.ink),
                title = {
                    Column {
                        Text("Test", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Interaksi acak tiap app",
                            style = MaterialTheme.typography.bodyMedium,
                            color = t.muted,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSettingsMenu = !showSettingsMenu }) {
                        Icon(Icons.Default.Settings, "Pengaturan")
                    }
                    DropdownMenu(
                        expanded = showSettingsMenu,
                        onDismissRequest = { showSettingsMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Jumlah per batch") },
                            onClick = {
                                showBatchSizeDialog = true
                                showSettingsMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Durasi") },
                            onClick = {
                                showGlobalDurationDialog = true
                                showSettingsMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Muat ulang daftar") },
                            leadingIcon = { Icon(Icons.Default.Refresh, null) },
                            onClick = {
                                viewModel.refreshInstalledApps()
                                showSettingsMenu = false
                            }
                        )
                    }
                    if (selectedApps.isNotEmpty()) {
                        // Uninstall button
                        IconButton(onClick = { showUninstallConfirmDialog = true }) {
                            Icon(Icons.Default.Delete, "Hapus app yang dipilih")
                        }
                        TextButton(onClick = { 
                            viewModel.clearAll()
                            viewModel.resetBatchIndex()
                        }) {
                            Text("Kosongkan")
                        }
                    }
                    IconButton(onClick = { viewModel.selectAll() }) {
                        Icon(Icons.Default.DoneAll, "Pilih semua")
                    }
                }
            )
        },
        bottomBar = {
            if (selectedApps.isNotEmpty()) {
                Surface(
                    color = t.surface,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        // Duration setting moved to top-right Settings menu
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        // Batch list header
                        val totalBatches = viewModel.getTotalBatches()
                        
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = t.brandSoft,
                                contentColor = t.onBrandSoft
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showBatchList = !showBatchList },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Layers,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            "$totalBatches batch siap",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    Icon(
                                        if (showBatchList) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        "Buka",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Text(
                                    "${selectedApps.size} app dipilih · $batchSize per batch",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        
                        // Batch list (expandable)
                        if (showBatchList) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Card(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    for (batchIndex in 0 until totalBatches) {
                                        val batchNum = batchIndex + 1
                                        val startIdx = batchIndex * batchSize
                                        val endIdx = minOf(startIdx + batchSize, selectedApps.size)
                                        val appsInBatch = endIdx - startIdx
                                        val isCurrentBatch = batchIndex == currentBatchIndex
                                        val isTested = testedAppsToday.isNotEmpty() && 
                                            selectedApps.keys.drop(startIdx).take(appsInBatch).all { testedAppsToday.contains(it) }
                                        
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Text(
                                                                "Batch $batchNum",
                                                                fontWeight = if (isCurrentBatch) FontWeight.Bold else FontWeight.Normal,
                                                                color = if (isCurrentBatch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                            )
                                                            if (isTested) {
                                                                Spacer(modifier = Modifier.width(8.dp))
                                                                Surface(
                                                                    shape = MaterialTheme.shapes.small,
                                                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                                                    tonalElevation = 2.dp,
                                                                    modifier = Modifier.padding(start = 4.dp)
                                                                ) {
                                                                    Text(
                                                                        "Selesai",
                                                                        style = MaterialTheme.typography.labelMedium,
                                                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                    )
                                                                }
                                                            }
                                                        }

                                                        // More human-friendly batch range and pluralization
                                                        val rangeText = if (appsInBatch <= 1) {
                                                            "App ${startIdx + 1}"
                                                        } else {
                                                            "App ${startIdx + 1}–$endIdx"
                                                        }
                                                        val appsLabel = if (appsInBatch == 1) "1 app" else "$appsInBatch app"

                                                        Text(
                                                            appsLabel,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                            
                                            Button(
                                                onClick = {
                                                    // Set batch index and start
                                                    viewModel.setBatchIndex(batchIndex)
                                                    when (viewModel.startAutomation()) {
                                                        AppSelectionViewModel.StartResult.STARTED -> {
                                                            val intent = Intent(context, AutomationForegroundService::class.java)
                                                            context.startForegroundService(intent)
                                                            onNavigateToMonitoring()
                                                        }
                                                        AppSelectionViewModel.StartResult.BUSY ->
                                                            Toast.makeText(context, "Masih ada proses berjalan. Hentikan dulu di layar Progres.", Toast.LENGTH_SHORT).show()
                                                        AppSelectionViewModel.StartResult.EMPTY -> Unit
                                                    }
                                                },
                                                modifier = Modifier.height(36.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp)
                                            ) {
                                                Text(if (isTested) "Test lagi" else "Test", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                        
                                        if (batchIndex < totalBatches - 1) {
                                            Divider(
                                                modifier = Modifier.padding(vertical = 4.dp),
                                                color = MaterialTheme.colorScheme.outlineVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (webList is AppSelectionViewModel.WebList.Ready && summary.total > 0) {
                TestDayCard(summary = summary, durationMinutes = globalDuration, onTestAll = { startTestAll() })
            }
            if (webList is AppSelectionViewModel.WebList.Ready && notInstalled.isNotEmpty()) {
                NotInstalledCard(count = notInstalled.size, onInstallAll = { showInstallAllConfirm = true })
            }
            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.updateSearchQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                placeholder = { Text("Cari app…") },
                leadingIcon = { Icon(Icons.Default.Search, "Cari") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Icon(Icons.Default.Clear, "Kosongkan")
                        }
                    }
                },
                singleLine = true
            )
            
            // Sort options
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Urutkan: ${sortOption.displayName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                IconButton(onClick = { showSortMenu = !showSortMenu }) {
                    Icon(Icons.Default.MoreVert, "Pilihan urutan")
                }
                
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Name (A-Z)") },
                        onClick = {
                            viewModel.setSortOption(AppSortOption.NAME_ASC)
                            showSortMenu = false
                        },
                        leadingIcon = {
                            if (sortOption == AppSortOption.NAME_ASC) {
                                Icon(Icons.Default.Check, "Dipilih")
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Name (Z-A)") },
                        onClick = {
                            viewModel.setSortOption(AppSortOption.NAME_DESC)
                            showSortMenu = false
                        },
                        leadingIcon = {
                            if (sortOption == AppSortOption.NAME_DESC) {
                                Icon(Icons.Default.Check, "Dipilih")
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Newest installed") },
                        onClick = {
                            viewModel.setSortOption(AppSortOption.INSTALL_NEWEST)
                            showSortMenu = false
                        },
                        leadingIcon = {
                            if (sortOption == AppSortOption.INSTALL_NEWEST) {
                                Icon(Icons.Default.Check, "Dipilih")
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Oldest installed") },
                        onClick = {
                            viewModel.setSortOption(AppSortOption.INSTALL_OLDEST)
                            showSortMenu = false
                        },
                        leadingIcon = {
                            if (sortOption == AppSortOption.INSTALL_OLDEST) {
                                Icon(Icons.Default.Check, "Dipilih")
                            }
                        }
                    )
                }
            }
            
            Divider(modifier = Modifier.padding(horizontal = 16.dp))
            
            if (isLoading || webList is AppSelectionViewModel.WebList.Loading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (webList is AppSelectionViewModel.WebList.Error) {
                ErrorState(
                    "Daftar app dari web belum bisa dimuat. Cek internet, lalu coba lagi.",
                    modifier = Modifier.padding(16.dp),
                    onRetry = { viewModel.subscribeWebList() }
                )
            } else if (filteredApps.isEmpty()) {
                EmptyState(
                    icon = Icons.Default.Apps,
                    title = if (searchQuery.isEmpty()) "Belum ada app dari daftar web" else "Tidak ketemu",
                    body = if (searchQuery.isEmpty()) "Tab ini hanya menampilkan app yang sedang dites (ada di admin web) dan sudah terpasang di HP ini."
                           else "Tidak ada app web terpasang yang cocok dengan \"$searchQuery\".",
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        AppSelectionItem(
                            app = app,
                            isSelected = selectedApps.containsKey(app.packageName),
                            isTestedToday = testedAppsToday.contains(app.packageName),
                            onSelectionChanged = { isSelected ->
                                viewModel.toggleAppSelection(app, isSelected)
                            },
                            onOpenPlayStore = {
                                viewModel.openAppInPlayStore(app.packageName)
                            }
                        )
                    }
                }
            }
        }
    }
    
    if (showInstallAllConfirm) {
        AlertDialog(
            onDismissRequest = { showInstallAllConfirm = false },
            title = { Text("Pasang ${notInstalled.size} app?") },
            text = { Text("App dari daftar web dipasang satu per satu lewat Play Store (gabung tes dulu bila perlu). Butuh kuota dan ruang penyimpanan. HP jangan disentuh selama berjalan.") },
            confirmButton = {
                Button(onClick = {
                    showInstallAllConfirm = false
                    scope.launch {
                        when (val r = viewModel.installMissing()) {
                            com.appautomation.service.daily.DailyRunManager.StartResult.Started -> {
                                context.startForegroundService(Intent(context, AutomationForegroundService::class.java))
                                onNavigateToMonitoring()
                            }
                            com.appautomation.service.daily.DailyRunManager.StartResult.Busy ->
                                Toast.makeText(context, "Masih ada proses berjalan", Toast.LENGTH_SHORT).show()
                            com.appautomation.service.daily.DailyRunManager.StartResult.NothingToDo ->
                                Toast.makeText(context, "Semua app web sudah terpasang", Toast.LENGTH_SHORT).show()
                            is com.appautomation.service.daily.DailyRunManager.StartResult.Error ->
                                Toast.makeText(context, r.message, Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("Pasang semua") }
            },
            dismissButton = { TextButton(onClick = { showInstallAllConfirm = false }) { Text("Batal") } }
        )
    }

    // Global duration dialog
    if (showGlobalDurationDialog) {
        DurationPickerDialog(
            currentDuration = globalDuration,
            onDismiss = { showGlobalDurationDialog = false },
            onConfirm = { newDuration ->
                viewModel.updateGlobalDuration(newDuration)
                showGlobalDurationDialog = false
            }
        )
    }
    
    // Batch size dialog
    if (showBatchSizeDialog) {
        BatchSizePickerDialog(
            currentBatchSize = batchSize,
            onDismiss = { showBatchSizeDialog = false },
            onConfirm = { newSize ->
                viewModel.updateBatchSize(newSize)
                showBatchSizeDialog = false
            }
        )
    }

    // Uninstall confirmation dialog
    if (showUninstallConfirmDialog) {
        val appsToUninstall = selectedApps.size
        val appsList = selectedApps.values.toList()
        
        AlertDialog(
            onDismissRequest = { showUninstallConfirmDialog = false },
            icon = { Icon(Icons.Default.Delete, contentDescription = null) },
            title = { Text("Hapus $appsToUninstall app?") },
            text = { 
                Column {
                    Text("App yang dipilih akan dihapus satu per satu.")
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    // Show list of apps to uninstall
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    ) {
                        Text(
                            "App yang akan dihapus:",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        appsList.take(5).forEach { app ->
                            Text(
                                "• ${app.appName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (appsList.size > 5) {
                            Text(
                                "… dan ${appsList.size - 5} lainnya",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontStyle = FontStyle.Italic
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Hanya app yang dipasang sendiri yang bisa dihapus.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUninstallConfirmDialog = false
                        // Uninstall apps one by one
                        viewModel.uninstallAllSelected()
                        // Trigger refresh after uninstall
                        refreshTrigger++
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(Icons.Default.Delete, "Hapus", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUninstallConfirmDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
fun AppSelectionItem(
    app: AppInfo,
    isSelected: Boolean,
    isTestedToday: Boolean,
    onSelectionChanged: (Boolean) -> Unit,
    onOpenPlayStore: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelectionChanged(!isSelected) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = isSelected,
            onCheckedChange = onSelectionChanged
        )
        
        Spacer(modifier = Modifier.width(12.dp))
        
        Box {
            // Convert the drawable to an ImageBitmap ONCE per app, not on every
            // recomposition (toBitmap() is expensive and was a scroll-jank source).
            val iconBitmap = remember(app.packageName) {
                app.icon?.toBitmap()?.asImageBitmap()
            }
            iconBitmap?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp)
                )
            }
            
            // Show checkmark badge if tested today
            if (isTestedToday) {
                Surface(
                    modifier = Modifier
                        .size(20.dp)
                        .align(Alignment.BottomEnd),
                    shape = MaterialTheme.shapes.small,
                    color = AppTheme.tokens.ok,
                    tonalElevation = 4.dp
                ) {
                    Icon(
                        Icons.Default.Done,
                        contentDescription = "Sudah dites hari ini",
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier
                            .padding(2.dp)
                            .size(16.dp)
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.width(16.dp))
        
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    app.appName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isTestedToday) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "Sudah dites hari ini",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "Sudah dites",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }

        // Play Store icon button
        IconButton(
            onClick = { onOpenPlayStore() },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                Icons.Default.Shop,
                contentDescription = "Buka di Play Store",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun DurationPickerDialog(
    currentDuration: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var duration by remember { mutableStateOf(currentDuration) }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Durasi test per app") },
        text = {
            Column {
                Text("Durasi: $duration menit")
                Slider(
                    value = duration.toFloat(),
                    onValueChange = { duration = it.toInt() },
                    valueRange = Constants.MIN_DURATION_MINUTES.toFloat()..Constants.MAX_DURATION_MINUTES.toFloat(),
                    steps = Constants.MAX_DURATION_MINUTES - Constants.MIN_DURATION_MINUTES - 1
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${Constants.MIN_DURATION_MINUTES} mnt", style = MaterialTheme.typography.labelMedium)
                    Text("${Constants.MAX_DURATION_MINUTES} mnt", style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(duration) }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun BatchSizePickerDialog(
    currentBatchSize: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var batchSize by remember { mutableStateOf(currentBatchSize) }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Jumlah app per batch") },
        text = {
            Column {
                Text(
                    "Berapa app dites dalam satu batch. Batch kecil lebih mudah diawasi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text("App per batch: $batchSize", fontWeight = FontWeight.Bold)
                Slider(
                    value = batchSize.toFloat(),
                    onValueChange = { batchSize = it.toInt() },
                    valueRange = Constants.MIN_BATCH_SIZE.toFloat()..Constants.MAX_BATCH_SIZE.toFloat(),
                    steps = Constants.MAX_BATCH_SIZE - Constants.MIN_BATCH_SIZE - 1
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${Constants.MIN_BATCH_SIZE}", style = MaterialTheme.typography.labelMedium)
                    Text("${Constants.MAX_BATCH_SIZE}", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Disarankan 15–25 app per batch",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(batchSize) }) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}



/** "123 / 200 sudah dites hari ini" + one button that tests every app left (owner: nothing may be missed). */
@Composable
private fun TestDayCard(summary: AppSelectionViewModel.DaySummary, durationMinutes: Int, onTestAll: () -> Unit) {
    val t = AppTheme.tokens
    val left = summary.remaining.size
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${summary.tested}", style = MaterialTheme.typography.displaySmall, color = if (left == 0) t.ok else t.ink)
            Text(" / ${summary.total}", style = MaterialTheme.typography.titleLarge, color = t.muted, modifier = Modifier.padding(bottom = 4.dp))
            Spacer(Modifier.width(8.dp))
            Text("sudah dites hari ini", style = MaterialTheme.typography.bodyLarge, color = t.muted, modifier = Modifier.padding(bottom = 6.dp))
        }
        Spacer(Modifier.height(8.dp))
        if (left == 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = t.ok, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Semua app sudah dites hari ini", style = MaterialTheme.typography.titleMedium, color = t.ink)
            }
        } else {
            com.appautomation.presentation.ui.components.RunButton(
                title = "Test semua yang belum ($left)",
                subtitle = "± ${summary.estimate} · $durationMinutes mnt per app",
                onClick = onTestAll
            )
        }
    }
}

/** Active web apps that are missing on this phone: show them and offer to install them all. */
@Composable
private fun NotInstalledCard(count: Int, onInstallAll: () -> Unit) {
    val t = AppTheme.tokens
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .background(t.warnSoft, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Download, contentDescription = null, tint = t.onWarnSoft, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("$count app web belum terpasang di HP ini", style = MaterialTheme.typography.bodyMedium, color = t.onWarnSoft, modifier = Modifier.weight(1f))
        TextButton(onClick = onInstallAll) { Text("Pasang semua", color = t.onWarnSoft) }
    }
}
