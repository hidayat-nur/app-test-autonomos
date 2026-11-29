package com.appautomation.presentation.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.appautomation.data.model.TaskType
import com.appautomation.domain.daily.DailyRunPlanner
import com.appautomation.domain.daily.RunStatus
import com.appautomation.presentation.ui.components.label
import com.appautomation.presentation.ui.components.EmptyState
import com.appautomation.presentation.ui.components.SkeletonList
import com.appautomation.presentation.ui.components.StageHeader
import com.appautomation.presentation.ui.components.TaskCard
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme
import com.appautomation.presentation.viewmodel.HistoryViewModel
import com.appautomation.util.DateKeys
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun stageName(taskType: String): String =
    runCatching { TaskType.valueOf(taskType) }.getOrNull()?.let { DailyRunPlanner.stageOf(it)?.label() } ?: taskType

/** What happened on this phone over the last two weeks; problems first with one tap. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(viewModel: HistoryViewModel = hiltViewModel()) {
    val t = AppTheme.tokens
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = t.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = t.background, titleContentColor = t.ink),
                title = {
                    Column {
                        Text("Riwayat", style = MaterialTheme.typography.headlineSmall)
                        Text("14 hari terakhir di HP ini", style = MaterialTheme.typography.bodyMedium, color = t.muted)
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
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
                    FilterChip(selected = !state.onlyProblems, onClick = { viewModel.setOnlyProblems(false) }, label = { Text("Semua") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = t.brandSoft, selectedLabelColor = t.onBrandSoft))
                    FilterChip(selected = state.onlyProblems, onClick = { viewModel.setOnlyProblems(true) }, label = { Text("Hanya bermasalah") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = t.dangerSoft, selectedLabelColor = t.onDangerSoft))
                }
            }
            when {
                state.loading -> item { SkeletonList(rows = 4) }
                state.byDate.isEmpty() && state.failedLogs.isEmpty() -> item {
                    EmptyState(Icons.Default.History, "Belum ada riwayat", "Status task muncul di sini setelah \"Jalankan semua\" atau kerja manual pertama.")
                }
                else -> {
                    state.byDate.forEach { (date, rows) ->
                        item(key = "d_$date") {
                            StageHeader(
                                title = DateKeys.display(date),
                                done = rows.count { it.status == RunStatus.DONE },
                                total = rows.size,
                                failed = rows.count { it.status == RunStatus.FAILED }
                            )
                        }
                        items(rows, key = { it.taskId }) { row ->
                            TaskCard(
                                title = row.appName.ifBlank { row.packageName },
                                subtitle = listOfNotNull("${stageName(row.taskType)} · ${row.packageName}", state.agentByTask[row.taskId]).joinToString("\n"),
                                status = row.status,
                                reason = row.errorMessage
                            )
                        }
                    }
                    if (state.failedLogs.isNotEmpty()) {
                        item(key = "logs") { StageHeader(title = "Test / Rating gagal", done = 0, total = state.failedLogs.size, failed = state.failedLogs.size) }
                        items(state.failedLogs, key = { it.id }) { log ->
                            TaskCard(
                                title = log.appName,
                                subtitle = SimpleDateFormat("d MMM HH:mm", Locale("id", "ID")).format(Date(log.timestamp)),
                                status = RunStatus.FAILED,
                                reason = log.errorMessage
                            )
                        }
                    }
                    item { Spacer(Modifier.height(AppSpace.xxl)) }
                }
            }
        }
    }
}
