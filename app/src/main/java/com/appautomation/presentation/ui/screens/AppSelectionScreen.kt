package com.appautomation.presentation.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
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
    
    val filteredApps = remember(installedApps, searchQuery) {
        if (searchQuery.isEmpty()) {
            installedApps
        } else {
            installedApps.filter {
                it.appName.contains(searchQuery, ignoreCase = true) ||
                        it.packageName.contains(searchQuery, ignoreCase = true)
            }
        }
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
                            "Buka app & interaksi acak per batch",
                            style = MaterialTheme.typography.bodyMedium,
                            color = t.muted
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSettingsMenu = !showSettingsMenu }) {
                        Icon(Icons.Default.Settings, "Settings")
                    }
                    DropdownMenu(
                        expanded = showSettingsMenu,
                        onDismissRequest = { showSettingsMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Batch size") },
                            onClick = {
                                showBatchSizeDialog = true
                                showSettingsMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Duration") },
                            onClick = {
                                showGlobalDurationDialog = true
                                showSettingsMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Refresh apps") },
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
                            Icon(Icons.Default.Delete, "Uninstall selected apps")
                        }
                        TextButton(onClick = { 
                            viewModel.clearAll()
                            viewModel.resetBatchIndex()
                        }) {
                            Text("Clear")
                        }
                    }
                    IconButton(onClick = { viewModel.selectAll() }) {
                        Icon(Icons.Default.DoneAll, "Select All")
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
                                            "$totalBatches Batches Available",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                    Icon(
                                        if (showBatchList) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        "Expand",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Text(
                                    "${selectedApps.size} apps • $batchSize per batch",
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
                                                                        "Completed",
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
                                                            "Apps ${startIdx + 1}–$endIdx"
                                                        }
                                                        val appsLabel = if (appsInBatch == 1) "1 app" else "$appsInBatch apps"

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
                                                            Toast.makeText(context, "Masih ada proses berjalan. Hentikan dulu di layar Monitor.", Toast.LENGTH_SHORT).show()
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
            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.updateSearchQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                placeholder = { Text("Search apps...") },
                leadingIcon = { Icon(Icons.Default.Search, "Search") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Icon(Icons.Default.Clear, "Clear")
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
                    text = "Sort by: ${sortOption.displayName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                
                IconButton(onClick = { showSortMenu = !showSortMenu }) {
                    Icon(Icons.Default.MoreVert, "Sort options")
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
                                Icon(Icons.Default.Check, "Selected")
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
                                Icon(Icons.Default.Check, "Selected")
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
                                Icon(Icons.Default.Check, "Selected")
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
                                Icon(Icons.Default.Check, "Selected")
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
                    onRetry = { viewModel.refreshInstalledApps() }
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
            title = { Text("Uninstall $appsToUninstall app${if (appsToUninstall > 1) "s" else ""}?") },
            text = { 
                Column {
                    Text("Selected apps will be uninstalled one by one.")
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    // Show list of apps to uninstall
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    ) {
                        Text(
                            "Apps to uninstall:",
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
                                "... and ${appsList.size - 5} more",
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
                            "You can only uninstall apps that you installed. System and pre-installed apps cannot be removed.",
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
                    Icon(Icons.Default.Delete, "Delete", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Uninstall")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUninstallConfirmDialog = false }) {
                    Text("Cancel")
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
                        contentDescription = "Tested today",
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
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isTestedToday) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "Tested today",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "Tested",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                app.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Play Store icon button
        IconButton(
            onClick = { onOpenPlayStore() },
            modifier = Modifier.size(40.dp)
        ) {
            Icon(
                Icons.Default.Shop,
                contentDescription = "Open in Play Store",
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
        title = { Text("Set Duration") },
        text = {
            Column {
                Text("Duration: $duration minutes")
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
                    Text("${Constants.MIN_DURATION_MINUTES} min", style = MaterialTheme.typography.labelMedium)
                    Text("${Constants.MAX_DURATION_MINUTES} min", style = MaterialTheme.typography.labelMedium)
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
                Text("Cancel")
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
        title = { Text("Batch Size Settings") },
        text = {
            Column {
                Text(
                    "Set how many apps to test per batch. Smaller batches = more control.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text("Apps per batch: $batchSize", fontWeight = FontWeight.Bold)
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
                    "Recommended: 15–25 apps for optimal control",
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
                Text("Cancel")
            }
        }
    )
}

