package com.example.features.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.core.common.TimeUtils
import com.example.domain.model.SyncLogEntry
import com.example.domain.model.SyncOperation
import com.example.ui.components.EditorialCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BurntBrown
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.SemanticError
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

@Composable
fun SyncLogScreen(
    operations: List<SyncOperation>,
    logs: List<SyncLogEntry>,
    isArabic: Boolean,
    onClearLogs: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (operations.isNotEmpty()) {
            item {
                SectionHeader(title = if (isArabic) "طابور العمليات الخلفية (${operations.size})" else "Offline Queue (${operations.size})")
            }
            items(operations, key = { it.id }) { op ->
                EditorialCard {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, tint = BurntBrown)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${op.operationType} • ${op.status}", style = MaterialTheme.typography.titleSmall)
                            Text("إعادة محاولة: ${op.retryCount} • ${op.errorMessage.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = if (isArabic) "سجل العمليات والتدقيق (${logs.size})" else "Audit Log (${logs.size})",
                trailing = {
                    if (logs.isNotEmpty()) {
                        TextButton(onClick = onClearLogs) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "مسح" else "Clear")
                        }
                    }
                }
            )
        }

        if (logs.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.History,
                    title = if (isArabic) "السجل فارغ حالياً" else "No activity recorded yet",
                    description = if (isArabic) "ستظهر هنا عمليات الاستيراد والسحب والدفع والـ Commits الناتجة دون تسجيل أي رموز سرية."
                    else "Import, pull, push, and commit records appear here without logging secrets."
                )
            }
        } else {
            items(logs, key = { it.id }) { entry ->
                val color = when {
                    entry.status.contains("SUCCEEDED") -> SemanticSuccess
                    entry.status.contains("FAIL") -> SemanticError
                    else -> SemanticWarning
                }
                EditorialCard {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(entry.operation, style = MaterialTheme.typography.titleSmall)
                            Text(entry.status, style = MaterialTheme.typography.labelSmall, color = color)
                        }
                        Text("${entry.repoName} • ${entry.skillName} • ${entry.affectedFiles}", style = MaterialTheme.typography.bodySmall)
                        if (!entry.commitSha.isNullOrBlank()) {
                            Text("Commit: ${entry.commitSha.take(10)}", style = CodeTextStyle, color = BurntBrown)
                        }
                        if (entry.details.isNotBlank()) {
                            Text(entry.details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(TimeUtils.formatDateTime(entry.timestamp, isArabic), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
