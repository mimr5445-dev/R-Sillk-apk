package com.example.features.import_export

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.Category
import com.example.domain.model.ImportConflictStrategy
import com.example.domain.model.ImportItemStatus
import com.example.domain.model.Skill
import com.example.ui.MainViewModel
import com.example.ui.components.EditorialCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BurntBrown
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.SemanticError
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import kotlinx.coroutines.launch

@Composable
fun ImportExportScreen(
    viewModel: MainViewModel,
    skills: List<Skill>,
    categories: List<Category>,
    isArabic: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preview by viewModel.importPreview.collectAsState()
    val warnings by viewModel.importWarnings.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()

    var tab by remember { mutableStateOf(0) } // 0 = Import, 1 = Export
    var pasteText by remember { mutableStateOf("") }
    var showPasteDialog by remember { mutableStateOf(false) }
    var strategy by remember { mutableStateOf(ImportConflictStrategy.ADD_ONLY) }
    var targetCategoryId by remember { mutableStateOf<String?>(null) }
    var confirmReplace by remember { mutableStateOf(false) }
    var selectedExportIds by remember { mutableStateOf(setOf<String>()) }

    val openMdLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val text = context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                if (!text.isNullOrBlank()) viewModel.previewMarkdownImport(text)
            }
        }
    }
    val openZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.previewZipImport(uri)
    }
    val openFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.previewFolderImport(uri)
    }
    val saveLibraryZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = viewModel.repository.exportFullLibraryZipBytes()
                viewModel.exportToUri(uri, bytes, "تم تصدير نسخة المكتبة الكاملة (R-Sillk ZIP).")
            }
        }
    }
    val saveSelectedZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null && selectedExportIds.isNotEmpty()) {
            scope.launch {
                val bytes = viewModel.repository.exportMultipleSkillsZipBytes(selectedExportIds.toList())
                viewModel.exportToUri(uri, bytes, "تم تصدير ${selectedExportIds.size} مهارة بصيغة ZIP.")
            }
        }
    }
    val saveFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val ids = if (selectedExportIds.isNotEmpty()) selectedExportIds.toList() else skills.map { it.id }
            viewModel.exportFolderToSaf(uri, ids)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = tab == 0,
                onClick = { tab = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                modifier = Modifier.testTag("tab_import")
            ) { Text(if (isArabic) "مركز الاستيراد" else "Import Center") }
            SegmentedButton(
                selected = tab == 1,
                onClick = { tab = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                modifier = Modifier.testTag("tab_export")
            ) { Text(if (isArabic) "مركز التصدير" else "Export Center") }
        }
        if (isBusy) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = BurntBrown)
        }

        if (tab == 0) {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SectionHeader(
                        title = if (isArabic) "اختر مصدر الاستيراد" else "Select Import Source",
                        subtitle = if (isArabic)
                            "حماية تلقائية ضد Zip Slip وحدود الحجم والعمق — لا يُنفذ أي برنامج نصي مستورد."
                        else
                            "Protected against Zip Slip, size & depth limits. Scripts are never executed."
                    )
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showPasteDialog = true },
                            modifier = Modifier.weight(1f).height(52.dp).testTag("import_paste_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isArabic) "لصق Markdown" else "Paste MD")
                        }
                        OutlinedButton(
                            onClick = { openMdLauncher.launch(arrayOf("text/*", "application/octet-stream")) },
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("SKILL.md")
                        }
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { openZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                            modifier = Modifier.weight(1f).height(52.dp).testTag("import_zip_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isArabic) "أرشيف ZIP" else "ZIP Archive")
                        }
                        OutlinedButton(
                            onClick = { openFolderLauncher.launch(null) },
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isArabic) "مجلد كامل" else "Folder")
                        }
                    }
                }

                if (warnings.isNotEmpty()) {
                    item {
                        EditorialCard {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = SemanticError)
                                    Text(if (isArabic) "تم حظر مسارات غير آمنة (${warnings.size})" else "Blocked unsafe paths (${warnings.size})", color = SemanticError, style = MaterialTheme.typography.titleSmall)
                                }
                                Text(warnings.joinToString("\n"), style = CodeTextStyle)
                            }
                        }
                    }
                }

                if (preview.isNotEmpty()) {
                    val newCnt = preview.count { it.status == ImportItemStatus.NEW }
                    val existCnt = preview.count { it.status == ImportItemStatus.IDENTICAL_EXISTING }
                    val updCnt = preview.count { it.status == ImportItemStatus.UPDATE_AVAILABLE }
                    val confCnt = preview.count { it.status == ImportItemStatus.CONFLICT_LOCAL_MODIFIED }
                    val unsupCnt = preview.count { it.status == ImportItemStatus.UNSUPPORTED }

                    item {
                        EditorialCard {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(if (isArabic) "ملخص المعاينة قبل التنفيذ" else "Preview Summary", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (isArabic) "جديد: $newCnt  •  مطابق موجود: $existCnt  •  تحديث: $updCnt  •  تعارض: $confCnt  •  غير مدعوم: $unsupCnt"
                                    else "New: $newCnt • Identical: $existCnt • Update: $updCnt • Conflict: $confCnt • Unsupported: $unsupCnt",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(if (isArabic) "استراتيجية منع التكرار والتعارض:" else "Deduplication & Conflict Strategy:", style = MaterialTheme.typography.titleSmall)
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ImportConflictStrategy.entries.forEach { st ->
                                        val label = when (st) {
                                            ImportConflictStrategy.ADD_ONLY -> if (isArabic) "إضافة الجديد فقط" else "Add new only"
                                            ImportConflictStrategy.ADD_AND_UPDATE -> if (isArabic) "إضافة وتحديث" else "Add & update"
                                            ImportConflictStrategy.REPLACE_LIBRARY -> if (isArabic) "استبدال المكتبة" else "Replace library"
                                            ImportConflictStrategy.KEEP_AS_COPY -> if (isArabic) "نسخة مستقلة" else "Keep as copy"
                                        }
                                        FilterChip(
                                            selected = strategy == st,
                                            onClick = { strategy = st },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                                Text(if (isArabic) "القسم المستهدف (اختياري):" else "Target category:", style = MaterialTheme.typography.labelMedium)
                                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = targetCategoryId == null, onClick = { targetCategoryId = null }, label = { Text(if (isArabic) "تلقائي" else "Auto") })
                                    categories.forEach { c ->
                                        FilterChip(selected = targetCategoryId == c.id, onClick = { targetCategoryId = c.id }, label = { Text(c.name) })
                                    }
                                }
                            }
                        }
                    }

                    items(preview, key = { it.tempId }) { item ->
                        val badgeColor = when (item.status) {
                            ImportItemStatus.NEW -> SemanticSuccess
                            ImportItemStatus.UPDATE_AVAILABLE -> BurntBrown
                            ImportItemStatus.CONFLICT_LOCAL_MODIFIED -> SemanticError
                            ImportItemStatus.IDENTICAL_EXISTING -> MaterialTheme.colorScheme.onSurfaceVariant
                            ImportItemStatus.UNSUPPORTED -> SemanticWarning
                        }
                        EditorialCard {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = item.selected, onCheckedChange = { viewModel.togglePreviewSelection(item.tempId) })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.displayTitle.ifBlank { item.name }, style = MaterialTheme.typography.titleSmall)
                                    Text("${item.status.name} • ${item.files.size + 1} ملف", style = MaterialTheme.typography.labelSmall, color = badgeColor)
                                    if (!item.errorMessage.isNullOrBlank()) {
                                        Text(item.errorMessage, style = MaterialTheme.typography.labelSmall, color = SemanticError)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { viewModel.clearImportPreview() }, modifier = Modifier.weight(1f).height(48.dp)) {
                                Text(if (isArabic) "إلغاء" else "Clear")
                            }
                            Button(
                                onClick = {
                                    if (strategy == ImportConflictStrategy.REPLACE_LIBRARY) {
                                        confirmReplace = true
                                    } else {
                                        viewModel.commitImport(strategy, targetCategoryId, "استيراد محلي")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("commit_import_button")
                            ) {
                                Text(if (isArabic) "تنفيذ الاستيراد" else "Commit Import")
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    EditorialCard {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(if (isArabic) "تصدير المكتبة كاملة" else "Export Full Library", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (isArabic) "يصدر library.manifest.json وcategories.json ومجلد skills/ كاملاً بصيغة ZIP قابلة للاستيراد لاحقاً."
                                else "Exports library.manifest.json, categories.json, and all skills/ folders as a re-importable ZIP.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { saveLibraryZipLauncher.launch("R-Sillk-Library.zip") },
                                colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_full_library_button")
                            ) {
                                Icon(Icons.Rounded.Archive, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isArabic) "تصدير المكتبة ZIP (${skills.size} مهارة)" else "Export Library ZIP (${skills.size})")
                            }
                            OutlinedButton(
                                onClick = { saveFolderLauncher.launch(null) },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isArabic) "تصدير إلى مجلد مع الحفاظ على الهيكل" else "Export to folder (preserve tree)")
                            }
                        }
                    }
                }

                if (skills.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = if (isArabic) "تصدير مهارات محددة (${selectedExportIds.size})" else "Export Selected (${selectedExportIds.size})",
                            trailing = {
                                TextButton(
                                    enabled = selectedExportIds.isNotEmpty(),
                                    onClick = { saveSelectedZipLauncher.launch("R-Sillk-Selected.zip") }
                                ) {
                                    Text(if (isArabic) "تصدير ZIP" else "Export ZIP")
                                }
                            }
                        )
                    }
                    items(skills, key = { it.id }) { skill ->
                        EditorialCard {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = skill.id in selectedExportIds,
                                    onCheckedChange = { checked ->
                                        selectedExportIds = if (checked) selectedExportIds + skill.id else selectedExportIds - skill.id
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(skill.displayTitle.ifBlank { skill.name }, style = MaterialTheme.typography.titleSmall)
                                    Text("${skill.name} • ${skill.fileCount} ملف", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text(if (isArabic) "لصق محتوى SKILL.md" else "Paste SKILL.md") },
            text = {
                OutlinedTextField(
                    value = pasteText,
                    onValueChange = { pasteText = it },
                    textStyle = CodeTextStyle,
                    minLines = 8,
                    placeholder = { Text("---\nname: my-skill\ndescription: Use when...\n---") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = pasteText.isNotBlank(),
                    onClick = {
                        viewModel.previewMarkdownImport(pasteText)
                        showPasteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntBrown)
                ) { Text(if (isArabic) "تحليل ومعاينة" else "Analyze & Preview") }
            },
            dismissButton = { TextButton(onClick = { showPasteDialog = false }) { Text(if (isArabic) "إلغاء" else "Cancel") } }
        )
    }

    if (confirmReplace) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text(if (isArabic) "تأكيد استبدال المكتبة" else "Confirm Library Replacement") },
            text = {
                Text(
                    if (isArabic) "سيتم أولاً حفظ نسخة احتياطية كاملة تلقائياً داخل التطبيق، ثم استبدال المكتبة الحالية بمحتوى الاستيراد."
                    else "A full backup will be created automatically before replacing your current library."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmReplace = false
                        viewModel.commitImport(ImportConflictStrategy.REPLACE_LIBRARY, targetCategoryId, "استبدال محلي")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SemanticError)
                ) { Text(if (isArabic) "نسخ احتياطي واستبدال" else "Backup & Replace") }
            },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text(if (isArabic) "إلغاء" else "Cancel") } }
        )
    }
}
