package com.example.features.skill_viewer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.core.common.TimeUtils
import com.example.domain.model.Category
import com.example.domain.validation.SkillQualityInspector
import com.example.ui.MainViewModel
import com.example.ui.components.EditorialCard
import com.example.ui.components.ScorePill
import com.example.ui.components.SectionHeader
import com.example.ui.components.SyncStatusBadge
import com.example.ui.theme.BurntBrown
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.SemanticError
import kotlinx.coroutines.launch

@Composable
fun SkillDetailScreen(
    skillId: String,
    viewModel: MainViewModel,
    categories: List<Category>,
    isArabic: Boolean,
    onEdit: () -> Unit,
    onDeleted: () -> Unit
) {
    val skill by viewModel.observeSkill(skillId).collectAsState(initial = null)
    val files by viewModel.observeFiles(skillId).collectAsState(initial = emptyList())
    val versions by viewModel.observeVersions(skillId).collectAsState(initial = emptyList())
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val saveZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null && skill != null) {
            scope.launch {
                val (_, bytes) = viewModel.repository.exportSkillZipBytes(skill!!.id)
                viewModel.exportToUri(uri, bytes, "تم تصدير حزمة ZIP للمهارة.")
            }
        }
    }

    val saveMdLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null && skill != null) {
            viewModel.exportToUri(uri, skill!!.rawMarkdown.toByteArray(Charsets.UTF_8), "تم حفظ ملف SKILL.md.")
        }
    }

    val current = skill
    if (current == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(if (isArabic) "جاري تحميل المهارة..." else "Loading skill...")
        }
        return
    }

    val catName = categories.firstOrNull { it.id == current.categoryId }?.name
        ?: if (isArabic) "غير مصنف" else "Uncategorized"
    val report = remember(current, files, isArabic) {
        SkillQualityInspector.inspect(current, files, isArabic)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Card
        item {
            EditorialCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(current.displayTitle.ifBlank { current.name }, style = MaterialTheme.typography.headlineSmall)
                            Text(current.name, style = CodeTextStyle, color = BurntBrown)
                        }
                        IconButton(onClick = { viewModel.toggleFavorite(current.id, !current.isFavorite) }) {
                            Icon(
                                if (current.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "مفضلة",
                                tint = BurntBrown
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(current.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("$catName • v${current.version} • ${current.author}", style = MaterialTheme.typography.labelSmall)
                        SyncStatusBadge(current.syncStatus, isArabic)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onEdit,
                            modifier = Modifier.weight(1f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BurntBrown)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "تحرير في الاستوديو" else "Edit")
                        }
                        OutlinedButton(
                            onClick = { clipboard.setText(AnnotatedString(current.rawMarkdown)) },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ SKILL.md")
                        }
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = SemanticError)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { saveMdLauncher.launch("SKILL.md") },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text(if (isArabic) "تنزيل SKILL.md" else "Save SKILL.md")
                        }
                        OutlinedButton(
                            onClick = { saveZipLauncher.launch("${current.name}.zip") },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "تصدير ZIP" else "Export ZIP")
                        }
                    }
                }
            }
        }

        // Quality summary
        item {
            SectionHeader(title = if (isArabic) "تقرير الجودة المحلي (${report.overallScore}%)" else "Local Quality (${report.overallScore}%)")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScorePill(if (isArabic) "التنسيق" else "Format", report.formatScore, Modifier.weight(1f))
                ScorePill(if (isArabic) "الوضوح" else "Clarity", report.clarityScore, Modifier.weight(1f))
                ScorePill(if (isArabic) "التنفيذ" else "Exec", report.executabilityScore, Modifier.weight(1f))
            }
        }

        // Visual overview of structured sections
        val c = current.structuredContent
        if (c.mainGoal.isNotBlank() || c.useCases.isNotBlank()) {
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (c.mainGoal.isNotBlank()) {
                            Text(if (isArabic) "الهدف الرئيسي" else "Main Goal", style = MaterialTheme.typography.titleSmall, color = BurntBrown)
                            Text(c.mainGoal, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (c.useCases.isNotBlank()) {
                            Text(if (isArabic) "متى تُستخدم؟" else "When to Use", style = MaterialTheme.typography.titleSmall, color = BurntBrown)
                            Text(c.useCases, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (c.doNotUseWhen.isNotBlank()) {
                            Text(if (isArabic) "لا تُستخدم عند" else "Do Not Use When", style = MaterialTheme.typography.titleSmall, color = SemanticError)
                            Text(c.doNotUseWhen, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (c.steps.isNotEmpty()) {
            item { SectionHeader(title = if (isArabic) "الخطوات التشغيلية (${c.steps.size})" else "Operational Steps (${c.steps.size})") }
            items(c.steps, key = { it.id }) { step ->
                EditorialCard {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(step.name.ifBlank { "خطوة" }, style = MaterialTheme.typography.titleSmall, color = BurntBrown)
                        if (step.task.isNotBlank()) Text(step.task, style = MaterialTheme.typography.bodySmall)
                        if (step.conditionalBranch.isNotBlank()) Text("شرط: ${step.conditionalBranch}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Files
        item { SectionHeader(title = if (isArabic) "ملفات المهارة (${files.size})" else "Skill Files (${files.size})") }
        items(files, key = { it.id }) { file ->
            EditorialCard {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = BurntBrown, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(file.relativePath, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(TimeUtils.formatBytes(file.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Versions
        if (versions.isNotEmpty()) {
            item { SectionHeader(title = if (isArabic) "سجل الإصدارات (${versions.size})" else "Version History (${versions.size})") }
            items(versions.take(8), key = { it.id }) { ver ->
                EditorialCard {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = BurntBrown, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("v${ver.version} — ${ver.changeSummary}", style = MaterialTheme.typography.bodySmall)
                            Text(TimeUtils.formatDateTime(ver.createdAt, isArabic), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(if (isArabic) "حذف المهارة" else "Delete Skill") },
            text = { Text(if (isArabic) "سيتم حذف المهارة وملفاتها المحلية نهائياً. هل أنت متأكد؟" else "This will permanently delete the skill and its local files.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSkill(current.id)
                        showDeleteConfirm = false
                        onDeleted()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SemanticError)
                ) { Text(if (isArabic) "حذف" else "Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text(if (isArabic) "إلغاء" else "Cancel") } }
        )
    }
}
