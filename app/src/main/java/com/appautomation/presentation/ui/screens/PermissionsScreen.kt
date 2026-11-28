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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionsScreen(
    viewModel: SettingsViewModel = hiltViewModel(),
    onPermissionsGranted: () -> Unit
) {
    val permissionsState by viewModel.permissionsState.collectAsState()
    
    // Auto-navigate when all permissions granted
    LaunchedEffect(permissionsState) {
        if (permissionsState.accessibilityEnabled && 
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
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "BorderTech",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            "Setup",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
            Icon(
                Icons.Default.Settings,
                contentDescription = null,
                modifier = Modifier.size(80.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Text(
                "Welcome to BorderTech",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                "Grant the following permissions to enable automatic app launching and monitoring.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            
            Spacer(modifier = Modifier.height(32.dp))
            
            // Accessibility Service Permission
            PermissionCard(
                title = "Accessibility Service",
                description = "Required to control and interact with other apps automatically",
                icon = Icons.Default.Accessibility,
                isGranted = permissionsState.accessibilityEnabled,
                onClick = { viewModel.openAccessibilitySettings() }
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Usage Stats Permission
            PermissionCard(
                title = "Usage Stats Access",
                description = "Required to detect which app is currently running",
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
                    title = "Notifications",
                    description = "Shows progress and Pause/Stop while automation runs",
                    icon = Icons.Default.Notifications,
                    isGranted = permissionsState.notificationPermissionGranted,
                    isOptional = true,
                    onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                )

                Spacer(modifier = Modifier.height(16.dp))
            }

            // Overlay Permission (for floating timer)
            PermissionCard(
                title = "Display over other apps",
                description = "Required to show floating timer during testing",
                icon = Icons.Default.BubbleChart,
                isGranted = permissionsState.overlayPermissionGranted,
                onClick = { viewModel.openOverlaySettings() }
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            if (permissionsState.accessibilityEnabled && 
                permissionsState.usageStatsGranted && 
                permissionsState.overlayPermissionGranted) {
                Button(
                    onClick = onPermissionsGranted,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Continue")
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
                            "Please grant required permissions above",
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
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        } else {
            CardDefaults.cardColors()
        }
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
                        MaterialTheme.colorScheme.onPrimaryContainer 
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
                                MaterialTheme.colorScheme.onPrimaryContainer 
                            else 
                                MaterialTheme.colorScheme.onSurface
                        )
                        if (isOptional) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "(Optional)",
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
                            MaterialTheme.colorScheme.onPrimaryContainer 
                        else 
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                if (isGranted) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "Granted",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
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
                    Text("Open Settings")
                }
            }
        }
    }
}
