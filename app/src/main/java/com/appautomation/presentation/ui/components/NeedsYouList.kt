package com.appautomation.presentation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.appautomation.domain.daily.NeedsYouItem
import com.appautomation.presentation.ui.theme.AppRadius
import com.appautomation.presentation.ui.theme.AppSpace
import com.appautomation.presentation.ui.theme.AppTheme

private const val COLLAPSED_ROWS = 5

/**
 * "Yang perlu kamu" (Fase 3 P1): after a run, the tasks the tester has to finish by hand, so they no
 * longer scroll every card for the red/amber ones. One frame, one surface; rows reuse the task card's
 * 4 dp strip (amber = yours to finish, red = failed, muted = information only).
 */
@Composable
fun NeedsYouList(
    items: List<NeedsYouItem>,
    testsFailed: Int,
    onOpen: (NeedsYouItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val t = AppTheme.tokens
    val shape = RoundedCornerShape(AppRadius.card)
    var showAll by rememberSaveable { mutableStateOf(false) }
    val visible = if (showAll) items else items.take(COLLAPSED_ROWS)
    Column(
        modifier
            .fillMaxWidth()
            .background(t.surface, shape)
            .border(1.dp, t.border, shape)
            .padding(vertical = AppSpace.sm)
    ) {
        Text(
            "Yang perlu kamu",
            style = MaterialTheme.typography.titleMedium,
            color = t.ink,
            modifier = Modifier.padding(horizontal = AppSpace.lg, vertical = AppSpace.sm).semantics { heading() }
        )
        visible.forEachIndexed { i, item ->
            if (i > 0) Divider(color = t.border, modifier = Modifier.padding(start = AppSpace.lg))
            NeedsYouRow(item, stripOf(item.group), onOpen = { onOpen(item) })
        }
        if (items.size > COLLAPSED_ROWS) {
            TextButton(
                onClick = { showAll = !showAll },
                modifier = Modifier.padding(horizontal = AppSpace.sm).heightIn(min = AppSpace.touch)
            ) { Text(if (showAll) "Tampilkan lebih sedikit" else "Tampilkan ${items.size - COLLAPSED_ROWS} lainnya") }
        }
        if (testsFailed > 0) {
            if (visible.isNotEmpty()) Divider(color = t.border, modifier = Modifier.padding(start = AppSpace.lg))
            Row(Modifier.padding(horizontal = AppSpace.lg, vertical = AppSpace.md), verticalAlignment = Alignment.CenterVertically) {
                Strip(t.warn)
                Spacer(Modifier.width(AppSpace.md))
                Text(
                    "Test: $testsFailed app belum lulus · diulang saat MULAI berikutnya",
                    style = MaterialTheme.typography.bodyMedium, color = t.ink
                )
            }
        }
    }
}

@Composable
private fun NeedsYouRow(item: NeedsYouItem, strip: Color, onOpen: () -> Unit) {
    val t = AppTheme.tokens
    Row(
        Modifier.fillMaxWidth().padding(start = AppSpace.lg, end = AppSpace.sm, top = AppSpace.sm, bottom = AppSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Strip(strip)
        Spacer(Modifier.width(AppSpace.md))
        // One sentence per row for TalkBack: "Platinum. Login belum diverifikasi."
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(item.appName, style = MaterialTheme.typography.titleSmall, color = t.ink)
            Text(item.reason, style = MaterialTheme.typography.bodyMedium, color = t.muted)
        }
        TextButton(
            onClick = onOpen,
            modifier = Modifier.heightIn(min = AppSpace.touch).semantics { contentDescription = "Buka ${item.appName}" }
        ) { Text("Buka") }
    }
}

@Composable
private fun Strip(color: Color) {
    Box(Modifier.width(4.dp).height(32.dp).background(color, RoundedCornerShape(2.dp)))
}

@Composable
private fun stripOf(group: NeedsYouItem.Group): Color {
    val t = AppTheme.tokens
    return when (group) {
        NeedsYouItem.Group.MANUAL -> t.warn
        NeedsYouItem.Group.RETRY -> t.danger
        NeedsYouItem.Group.NOT_TODAY, NeedsYouItem.Group.NEEDS_ACCOUNT -> t.muted
    }
}
