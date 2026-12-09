package com.appautomation.presentation.ui.components.night

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.appautomation.presentation.ui.theme.AppTheme

data class NavItem(val route: String, val label: String, val icon: ImageVector, val badge: Int = 0)

/**
 * Bottom navigation in Mode Malam (spec rombak §7): the panel's indicator lamp, not a Material pill —
 * the active tab lights a short amber bar above its icon. Same surface as the screen, one hairline on top.
 */
@Composable
fun NightNavBar(items: List<NavItem>, selected: String?, onSelect: (NavItem) -> Unit) {
    val t = AppTheme.tokens
    Column(Modifier.fillMaxWidth().background(t.background).windowInsetsPadding(WindowInsets.navigationBars)) {
        Divider(color = t.line, thickness = 1.dp)
        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
            items.forEach { item ->
                val active = item.route == selected
                val lamp by animateDpAsState(if (active) 24.dp else 0.dp, spring(dampingRatio = 0.7f, stiffness = 500f), label = "lamp")
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 64.dp)
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(item) })
                        .semantics { if (item.badge > 0) contentDescription = "${item.label}, ${item.badge}" },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.width(lamp).height(3.dp).background(t.cta, RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp)))
                    Box(Modifier.padding(top = 9.dp)) {
                        Icon(item.icon, contentDescription = null, tint = if (active) t.ink else t.muted, modifier = Modifier.size(24.dp))
                        if (item.badge > 0) {
                            Text(
                                if (item.badge > 99) "99+" else item.badge.toString(),
                                style = MaterialTheme.typography.labelSmall, color = t.background,
                                modifier = Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-6).dp)
                                    .background(t.danger, RoundedCornerShape(8.dp)).padding(horizontal = 5.dp)
                            )
                        }
                    }
                    Text(
                        item.label, style = MaterialTheme.typography.labelMedium,
                        color = if (active) t.ink else t.muted, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                    )
                }
            }
        }
    }
}
