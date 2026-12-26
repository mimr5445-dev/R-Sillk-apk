package com.example.features.skill_builder

import android.provider.OpenableColumns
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.SafePath
import com.example.core.common.TimeUtils
import com.example.core.markdown.SkillMarkdownCodec
import com.example.domain.model.Category
import com.example.domain.model.IssueSeverity
import com.example.domain.model.OperationalStep
import com.example.domain.model.Skill
import com.example.domain.model.SkillExample
import com.example.domain.model.SkillFile
import com.example.domain.model.SkillStructuredContent
import com.example.domain.model.ToolSpecification
import com.example.domain.validation.SkillQualityInspector
import com.example.ui.MainViewModel
import com.example.ui.components.EditorialCard
import com.example.ui.components.ScorePill
import com.example.ui.theme.BurntBrown
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.SemanticError
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import kotlinx.coroutines.launch
import java.util.UUID

enum class StudioMode { VISUAL, MARKDOWN, FILES }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkillStudioScreen(
    skillId: String?,
    viewModel: MainViewModel,
    categories: List<Category>,
    isArabic: Boolean,
    onSavedAndBack: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf(StudioMode.VISUAL) }
    var expandedSection by remember { mutableIntStateOf(0) }
    var showInspector by remember { mutableStateOf(false) }

    var draft by remember(skillId) {
        mutableStateOf(
            Skill(
                id = skillId ?: UUID.randomUUID().toString(),
                name = "",
                displayTitle = "",
                description = "",
                categoryId = categories.firstOrNull()?.id,
                language = if (isArabic) "ar" else "en",
                version = "1.0.0",
                author = "R-Sillk",
                structuredContent = SkillStructuredContent()
            )
        )
    }
    var markdownText by remember(skillId) { mutableStateOf(SkillMarkdownCodec.buildMarkdown(draft)) }
    var initialized by remember(skillId) { mutableStateOf(skillId == null) }

    LaunchedEffect(skillId) {
        if (skillId != null && !initialized) {
            viewModel.repository.getSkillOnce(skillId)?.let { loaded ->
                draft = loaded
                markdownText = loaded.rawMarkdown.ifBlank { SkillMarkdownCodec.buildMarkdown(loaded) }
            }
            initialized = true
        }
    }

    val attachedFiles by viewModel.observeFiles(draft.id).collectAsState(initial = emptyList())

    // Keep Quality Report computed locally in real time (no network / AI needed)
    val effectiveSkillForInspection = remember(draft, markdownText, mode) {
        if (mode == StudioMode.MARKDOWN) {
            SkillMarkdownCodec.parseIntoSkill(markdownText, draft)
        } else {
            draft.copy(rawMarkdown = SkillMarkdownCodec.buildMarkdown(draft))
        }
    }
    val qualityReport = remember(effectiveSkillForInspection, attachedFiles, isArabic) {
        SkillQualityInspector.inspect(effectiveSkillForInspection, attachedFiles, isArabic)
    }

    // Dialog states for File Explorer
    var showNewFileDialog by remember { mutableStateOf(false) }
    var editingFilePath by remember { mutableStateOf<String?>(null) }
    var editingFileContent by remember { mutableStateOf("") }
    var renamingFilePath by remember { mutableStateOf<String?>(null) }

    val attachPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val displayName = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
                } ?: "attachment_${System.currentTimeMillis()}"
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    val folder = when (displayName.substringAfterLast('.', "").lowercase()) {
                        "py", "sh", "js", "ts", "kt" -> "scripts"
                        "md", "txt", "pdf", "json", "yaml", "yml" -> "references"
                        else -> "assets"
                    }
                    viewModel.addOrUpdateAttachment(draft.id, "$folder/$displayName", bytes)
                }
            }
        }
    }

    fun switchMode(newMode: StudioMode) {
        if (mode == newMode) return
        if (mode == StudioMode.VISUAL && newMode == StudioMode.MARKDOWN) {
            markdownText = SkillMarkdownCodec.buildMarkdown(draft)
        } else if (mode == StudioMode.MARKDOWN && newMode == StudioMode.VISUAL) {
            draft = SkillMarkdownCodec.parseIntoSkill(markdownText, draft)
        }
        mode = newMode
    }

    fun performSave() {
        val toSave = if (mode == StudioMode.MARKDOWN) {
            SkillMarkdownCodec.parseIntoSkill(markdownText, draft)
        } else {
            val md = SkillMarkdownCodec.buildMarkdown(draft)
            draft.copy(rawMarkdown = md)
        }
        val slug = if (toSave.name.isBlank()) SafePath.slugify(toSave.displayTitle.ifBlank { "new-skill" }) else toSave.name.trim()
        val finalDraft = toSave.copy(
            name = slug,
            displayTitle = toSave.displayTitle.ifBlank { slug }
        )
        draft = finalDraft
        markdownText = finalDraft.rawMarkdown.ifBlank { SkillMarkdownCodec.buildMarkdown(finalDraft) }
        viewModel.saveSkill(finalDraft, snapshot = true, summary = "حفظ من استوديو المهارات")
        onSavedAndBack(finalDraft.id)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Mode switcher + Quality Inspector badge + Save bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = mode == StudioMode.VISUAL,
                        onClick = { switchMode(StudioMode.VISUAL) },
                        shape = SegmentedButtonDefaults.itemShape(0, 3),
                        icon = { Icon(Icons.Rounded.ViewAgenda, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("studio_mode_visual")
                    ) { Text(if (isArabic) "مرئي" else "Visual") }
                    SegmentedButton(
                        selected = mode == StudioMode.MARKDOWN,
                        onClick = { switchMode(StudioMode.MARKDOWN) },
                        shape = SegmentedButtonDefaults.itemShape(1, 3),
                        icon = { Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("studio_mode_markdown")
                    ) { Text("Markdown") }
                    SegmentedButton(
                        selected = mode == StudioMode.FILES,
                        onClick = { switchMode(StudioMode.FILES) },
                        shape = SegmentedButtonDefaults.itemShape(2, 3),
                        icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("studio_mode_files")
                    ) { Text(if (isArabic) "الملفات" else "Files") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showInspector = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_quality_inspector_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.FactCheck,
                            contentDescription = null,
                            tint = when {
                                qualityReport.overallScore >= 80 -> SemanticSuccess
                                qualityReport.overallScore >= 55 -> SemanticWarning
                                else -> SemanticError
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "الجودة: ${qualityReport.overallScore}%" else "Quality: ${qualityReport.overallScore}%")
                    }
                    Button(
                        onClick = { performSave() },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_skill_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "حفظ المهارة" else "Save Skill")
                    }
                }
            }
        }

        when (mode) {
            StudioMode.VISUAL -> VisualBuilderBody(
                draft = draft,
                categories = categories,
                attachedFiles = attachedFiles,
                expandedSection = expandedSection,
                isArabic = isArabic,
                onToggleSection = { idx -> expandedSection = if (expandedSection == idx) -1 else idx },
                onUpdate = { draft = it },
                onSwitchToFiles = { switchMode(StudioMode.FILES) }
            )
            StudioMode.MARKDOWN -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isArabic) "المحتوى الفعلي لملف SKILL.md (تحويل ثنائي الاتجاه)" else "Live SKILL.md (bidirectional sync)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = { clipboard.setText(AnnotatedString(markdownText)) }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "نسخ" else "Copy")
                        }
                    }
                    OutlinedTextField(
                        value = markdownText,
                        onValueChange = { markdownText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("markdown_editor_input"),
                        textStyle = CodeTextStyle,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
            StudioMode.FILES -> FileExplorerBody(
                files = attachedFiles,
                isArabic = isArabic,
                onCreateNewFile = { showNewFileDialog = true },
                onPickExternalFile = { attachPicker.launch(arrayOf("*/*")) },
                onOpenFile = { file ->
                    scope.launch {
                        val bytes = viewModel.repository.readSkillFileContent(draft.id, file.relativePath)
                        editingFilePath = file.relativePath
                        editingFileContent = if (bytes != null) String(bytes, Charsets.UTF_8) else ""
                    }
                },
                onRenameFile = { file -> renamingFilePath = file.relativePath },
                onDeleteFile = { file -> viewModel.deleteAttachment(draft.id, file.relativePath) }
            )
        }
    }

    // Quality Inspector Bottom Sheet
    if (showInspector) {
        ModalBottomSheet(onDismissRequest = { showInspector = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Skill Quality Inspector (${qualityReport.overallScore}%)",
                    style = MaterialTheme.typography.headlineSmall
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScorePill(if (isArabic) "التنسيق" else "Format", qualityReport.formatScore, Modifier.weight(1f))
                    ScorePill(if (isArabic) "الوضوح" else "Clarity", qualityReport.clarityScore, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScorePill(if (isArabic) "التنفيذ" else "Execution", qualityReport.executabilityScore, Modifier.weight(1f))
                    ScorePill(if (isArabic) "المراجع" else "References", qualityReport.referencesScore, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScorePill(if (isArabic) "النقل" else "Portability", qualityReport.portabilityScore, Modifier.weight(1f))
                    ScorePill(if (isArabic) "التحقق" else "Verification", qualityReport.verificationScore, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(4.dp))
                if (qualityReport.issues.isEmpty()) {
                    Text(
                        if (isArabic) "ممتاز! لم تُرصد أي أخطاء أو تحذيرات." else "Excellent! No issues detected.",
                        color = SemanticSuccess,
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(qualityReport.issues) { _, issue ->
                            val color = when (issue.severity) {
                                IssueSeverity.ERROR -> SemanticError
                                IssueSeverity.WARNING -> SemanticWarning
                                IssueSeverity.RECOMMENDATION -> BurntBrown
                            }
                            EditorialCard {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(issue.title, style = MaterialTheme.typography.titleSmall, color = color)
                                    Text(issue.description, style = MaterialTheme.typography.bodySmall)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(issue.locationLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        TextButton(onClick = {
                                            showInspector = false
                                            if (issue.sectionIndex >= 0) {
                                                switchMode(StudioMode.VISUAL)
                                                expandedSection = issue.sectionIndex
                                            } else {
                                                switchMode(StudioMode.MARKDOWN)
                                            }
                                        }) {
                                            Text(if (isArabic) "انتقال للموضع" else "Jump")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // New file dialog
    if (showNewFileDialog) {
        var relPath by remember { mutableStateOf("references/guide.md") }
        var body by remember { mutableStateOf("# Reference Guide\n") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text(if (isArabic) "إضافة ملف داخل المهارة" else "Add File to Skill") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = relPath,
                        onValueChange = { relPath = it },
                        label = { Text("references/ | scripts/ | assets/ | examples/") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text(if (isArabic) "المحتوى" else "Content") },
                        textStyle = CodeTextStyle,
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addOrUpdateAttachment(draft.id, relPath.trim(), body.toByteArray(Charsets.UTF_8))
                        showNewFileDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntBrown)
                ) { Text(if (isArabic) "إضافة" else "Add") }
            },
            dismissButton = { TextButton(onClick = { showNewFileDialog = false }) { Text(if (isArabic) "إلغاء" else "Cancel") } }
        )
    }

    // Edit file dialog
    if (editingFilePath != null) {
        val path = editingFilePath!!
        AlertDialog(
            onDismissRequest = { editingFilePath = null },
            title = { Text(path, style = MaterialTheme.typography.titleSmall) },
            text = {
                OutlinedTextField(
                    value = editingFileContent,
                    onValueChange = { editingFileContent = it },
                    textStyle = CodeTextStyle,
                    minLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addOrUpdateAttachment(draft.id, path, editingFileContent.toByteArray(Charsets.UTF_8))
                        editingFilePath = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntBrown)
                ) { Text(if (isArabic) "حفظ" else "Save") }
            },
            dismissButton = { TextButton(onClick = { editingFilePath = null }) { Text(if (isArabic) "إغلاق" else "Close") } }
        )
    }

    // Rename / Move dialog
    if (renamingFilePath != null) {
        val old = renamingFilePath!!
        var newPath by remember(old) { mutableStateOf(old) }
        AlertDialog(
            onDismissRequest = { renamingFilePath = null },
            title = { Text(if (isArabic) "إعادة تسمية / نقل الملف" else "Rename / Move File") },
            text = {
                OutlinedTextField(
                    value = newPath,
                    onValueChange = { newPath = it },
                    label = { Text(if (isArabic) "المسار النسبي الجديد" else "New relative path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameAttachment(draft.id, old, newPath.trim())
                        renamingFilePath = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntBrown)
                ) { Text(if (isArabic) "نقل" else "Move") }
            },
            dismissButton = { TextButton(onClick = { renamingFilePath = null }) { Text(if (isArabic) "إلغاء" else "Cancel") } }
        )
    }
}

@Composable
private fun VisualBuilderBody(
    draft: Skill,
    categories: List<Category>,
    attachedFiles: List<SkillFile>,
    expandedSection: Int,
    isArabic: Boolean,
    onToggleSection: (Int) -> Unit,
    onUpdate: (Skill) -> Unit,
    onSwitchToFiles: () -> Unit
) {
    val c = draft.structuredContent
    val nameError = if (draft.name.isNotBlank() && !SafePath.isValidSkillName(draft.name)) {
        if (isArabic) "أحرف صغيرة وأرقام وشرطات فقط (1-64 حرفاً)" else "Lowercase a-z, digits, single hyphens only (max 64)"
    } else null
    val descError = if (draft.description.length > 1024) {
        if (isArabic) "تجاوز الحد الأقصى 1024 حرفاً" else "Max 1024 characters"
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section 1: Identity
        item {
            StudioSectionCard(0, if (isArabic) "هوية المهارة" else "Identity", "name, description, category, version, license", expandedSection == 0, { onToggleSection(0) }) {
                GuidedTextField(
                    label = "اسم المهارة (name)",
                    value = draft.name,
                    onValueChange = { onUpdate(draft.copy(name = it.lowercase())) },
                    whatToWrite = "معرّف قياسي فريد بأحرف إنجليزية صغيرة وأرقام وشرطات فقط.",
                    whyNeeded = "يستخدمه الوكيل ونظام الملفات ومستودع GitHub كاسم مجلد وهوية ثابتة للمهارة.",
                    example = "android-compose-architect",
                    placeholder = "my-skill-name",
                    extendedHelp = "وفق معيار agentskills.io يجب ألا يزيد عن 64 حرفاً وألا يبدأ أو ينتهي بشرطة.",
                    required = true,
                    singleLine = true,
                    validationError = nameError,
                    modifier = Modifier.testTag("skill_name_input")
                )
                GuidedTextField(
                    label = "العنوان الظاهر للمستخدم",
                    value = draft.displayTitle,
                    onValueChange = { onUpdate(draft.copy(displayTitle = it, structuredContent = c.copy(displayTitle = it))) },
                    whatToWrite = "عنوان واضح وسهل القراءة يظهر داخل بطاقات المكتبة.",
                    whyNeeded = "يساعدك على تصفح مهاراتك بسرعة بالعربية أو الإنجليزية.",
                    example = "معمارية تطبيقات Android بـ Compose",
                    placeholder = "العنوان الظاهر",
                    extendedHelp = "يُحفظ داخل metadata.title في YAML ولا يفسد اسم المجلد القياسي.",
                    singleLine = true
                )
                GuidedTextField(
                    label = "وصف المهارة (description)",
                    value = draft.description,
                    onValueChange = { onUpdate(draft.copy(description = it)) },
                    whatToWrite = "اشرح ما تفعله المهارة ومتى يجب على الوكيل استخدامها تحديداً.",
                    whyNeeded = "هو أهم حقل يقرأه الوكيل في مرحلة الاكتشاف (Progressive Disclosure).",
                    example = "Use when building complex Android applications with Kotlin, Jetpack Compose, and Room.",
                    placeholder = "Use when...",
                    extendedHelp = "الحد الأقصى 1024 حرفاً. تجنب تكرار اسم المهارة وحده.",
                    required = true,
                    validationError = descError,
                    modifier = Modifier.testTag("skill_description_input")
                )
                Text("التصنيف الرئيسي", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = draft.categoryId == cat.id,
                            onClick = { onUpdate(draft.copy(categoryId = cat.id)) },
                            label = { Text(cat.name) }
                        )
                    }
                }
                GuidedTextField(
                    label = "التصنيف الفرعي", value = c.subCategory,
                    onValueChange = { onUpdate(draft.copy(subCategory = it, structuredContent = c.copy(subCategory = it))) },
                    whatToWrite = "تخصص دقيق داخل القسم الرئيسي.", whyNeeded = "يرفع دقة التنظيم والبحث.",
                    example = "Jetpack Compose / UI", placeholder = "اختياري", extendedHelp = "", singleLine = true
                )
                GuidedTextField(
                    label = "الكلمات المفتاحية (مفصولة بفاصلة)", value = draft.tags.joinToString(", "),
                    onValueChange = { raw ->
                        val tags = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        onUpdate(draft.copy(tags = tags, structuredContent = c.copy(keywords = tags)))
                    },
                    whatToWrite = "وسوم تساعد على التصفية السريعة.", whyNeeded = "تسرّع البحث في المكتبة الكبيرة.",
                    example = "android, kotlin, room, offline-first", placeholder = "tag1, tag2", extendedHelp = "", singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft.version,
                        onValueChange = { onUpdate(draft.copy(version = it)) },
                        label = { Text("الإصدار") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draft.author,
                        onValueChange = { onUpdate(draft.copy(author = it)) },
                        label = { Text("المؤلف") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft.license,
                        onValueChange = { onUpdate(draft.copy(license = it)) },
                        label = { Text("الترخيص (MIT/Apache)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draft.language,
                        onValueChange = { onUpdate(draft.copy(language = it)) },
                        label = { Text("اللغة (ar/en)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                GuidedTextField(
                    label = "التوافق (compatibility)", value = draft.compatibility,
                    onValueChange = { onUpdate(draft.copy(compatibility = it)) },
                    whatToWrite = "متطلبات البيئة أو الأدوات اللازمة (حتى 500 حرف).",
                    whyNeeded = "يمكّن الوكيل من معرفة ما إذا كان بإمكانه تنفيذ المهارة.",
                    example = "Requires Kotlin toolchain and Gradle CLI access.",
                    placeholder = "اختياري", extendedHelp = "اتركه فارغاً إن لم تكن هناك متطلبات خاصة."
                )
            }
        }

        // Section 2: When to Use
        item {
            StudioSectionCard(1, if (isArabic) "متى تستخدم المهارة؟" else "When to Use", "حالات التفعيل والاستبعاد والمتطلبات", expandedSection == 1, { onToggleSection(1) }) {
                GuidedTextField("حالات الاستخدام", c.useCases, { onUpdate(draft.copy(structuredContent = c.copy(useCases = it))) },
                    "حدد المواقف العملية التي تستدعي المهارة.", "يمنع التخمين غير الدقيق.", "طلب بناء تطبيق Android جديد أو إعادة هيكلة شاشة Compose.", "Use cases...", "")
                GuidedTextField("العبارات أو الطلبات المحفّزة", c.triggerPhrases, { onUpdate(draft.copy(structuredContent = c.copy(triggerPhrases = it))) },
                    "أمثلة على صياغات المستخدم.", "يحسن اكتشاف المهارة.", "build Android app, أنشئ شاشة Compose", "Trigger phrases...", "")
                GuidedTextField("شروط التفعيل", c.activationConditions, { onUpdate(draft.copy(structuredContent = c.copy(activationConditions = it))) },
                    "الشروط الواجب توفرها قبل البدء.", "يضمن جاهزية السياق.", "وجود مشروع Kotlin/Gradle قابل للتعديل.", "Conditions...", "")
                GuidedTextField("لا تستخدم المهارة عند", c.doNotUseWhen, { onUpdate(draft.copy(structuredContent = c.copy(doNotUseWhen = it))) },
                    "الحالات المستثناة صراحةً.", "يمنع التفعيل الخاطئ للمهارة.", "لا تُستخدم عند طلب تعديل صورة فقط أو كتابة مقال تسويقي.", "Exclusions...", "")
                GuidedTextField("المهارات المرتبطة", c.relatedSkills, { onUpdate(draft.copy(structuredContent = c.copy(relatedSkills = it))) },
                    "أسماء مهارات مكملة.", "يدعم التنسيق بين المهارات.", "room-database-design, security-audit", "Related skills...", "", singleLine = true)
                GuidedTextField("المتطلبات السابقة", c.prerequisites, { onUpdate(draft.copy(structuredContent = c.copy(prerequisites = it))) },
                    "ما يجب أن يكون جاهزاً مسبقاً.", "يقلل الأخطاء أثناء التنفيذ.", "JDK 17+ وبيئة بناء متاحة.", "Prerequisites...", "")
            }
        }

        // Section 3: Purpose & Knowledge
        item {
            StudioSectionCard(2, if (isArabic) "الهدف والمعرفة" else "Purpose & Knowledge", "الهدف، النتائج، المصادر، ومنع الاختراع", expandedSection == 2, { onToggleSection(2) }) {
                GuidedTextField("الهدف الرئيسي", c.mainGoal, { onUpdate(draft.copy(structuredContent = c.copy(mainGoal = it))) },
                    "لخّص النتيجة الرئيسية المطلوبة.", "يوجه كل خطوات التنفيذ.", "Produce a working Android implementation with verified compilation and functional data persistence.", "Main goal...", "")
                GuidedTextField("النتائج المطلوبة", c.desiredOutcomes, { onUpdate(draft.copy(structuredContent = c.copy(desiredOutcomes = it))) },
                    "ما الذي يجب أن يكون متوفراً عند النهاية؟", "يجعل النجاح قابلاً للقياس.", "ملفات Kotlin كاملة + اجتياز البناء + اختبارات.", "Outcomes...", "")
                GuidedTextField("المجال المعرفي", c.knowledgeDomain, { onUpdate(draft.copy(structuredContent = c.copy(knowledgeDomain = it))) },
                    "نطاق التخصص التقني أو الإبداعي.", "يضبط مستوى الخبرة المتوقع.", "Android Jetpack Compose, M3, Room", "Domain...", "")
                GuidedTextField("الافتراضات المسموح بها", c.allowedAssumptions, { onUpdate(draft.copy(structuredContent = c.copy(allowedAssumptions = it))) },
                    "ما يجوز للوكيل افتراضه عند غياب تفصيل.", "يمنع التوقف المتكرر غير الضروري.", "استخدام Material 3 ما لم يُطلب غير ذلك.", "Allowed assumptions...", "")
                GuidedTextField("معلومات يجب التحقق منها", c.mustVerifyInfo, { onUpdate(draft.copy(structuredContent = c.copy(mustVerifyInfo = it))) },
                    "حقائق يجب فحصها قبل الاعتماد عليها.", "يمنع الأخطاء الناتجة عن معلومات قديمة.", "إصدارات Gradle وKotlin الفعلية في المشروع.", "Must verify...", "")
                GuidedTextField("مصادر المعرفة المعتمدة", c.approvedSources, { onUpdate(draft.copy(structuredContent = c.copy(approvedSources = it))) },
                    "المراجع الرسمية الموثوقة.", "يضمن دقة التوصيات.", "developer.android.com, agentskills.io", "Approved sources...", "")
                GuidedTextField("ما لا يجوز للوكيل اختراعه", c.mustNotInvent, { onUpdate(draft.copy(structuredContent = c.copy(mustNotInvent = it))) },
                    "خطوط حمراء ضد الهلوسة.", "يحمي موثوقية المهارة.", "مكتبات غير موجودة، مفاتيح API، أو نتائج اختبارات لم تُشغّل.", "Must not invent...", "")
            }
        }

        // Section 4: Operational Instructions (reorderable, branchable steps)
        item {
            StudioSectionCard(3, if (isArabic) "التعليمات التشغيلية" else "Operational Instructions", "${c.steps.size} خطوة قابلة للترتيب والتفرع الشرطي", expandedSection == 3, { onToggleSection(3) }) {
                c.steps.forEachIndexed { idx, step ->
                    EditorialCard(modifier = Modifier.padding(vertical = 6.dp)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("خطوة ${idx + 1}", style = MaterialTheme.typography.titleSmall, color = BurntBrown)
                                Row {
                                    IconButton(enabled = idx > 0, onClick = {
                                        val m = c.steps.toMutableList()
                                        val item = m.removeAt(idx)
                                        m.add(idx - 1, item)
                                        onUpdate(draft.copy(structuredContent = c.copy(steps = m)))
                                    }) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "رفع") }
                                    IconButton(enabled = idx < c.steps.lastIndex, onClick = {
                                        val m = c.steps.toMutableList()
                                        val item = m.removeAt(idx)
                                        m.add(idx + 1, item)
                                        onUpdate(draft.copy(structuredContent = c.copy(steps = m)))
                                    }) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "خفض") }
                                    IconButton(onClick = {
                                        val m = c.steps.toMutableList().apply { removeAt(idx) }
                                        onUpdate(draft.copy(structuredContent = c.copy(steps = m)))
                                    }) { Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = SemanticError) }
                                }
                            }
                            fun patchStep(fn: (OperationalStep) -> OperationalStep) {
                                val m = c.steps.toMutableList()
                                m[idx] = fn(step)
                                onUpdate(draft.copy(structuredContent = c.copy(steps = m)))
                            }
                            OutlinedTextField(step.name, { v -> patchStep { it.copy(name = v) } }, label = { Text("اسم الخطوة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(step.task, { v -> patchStep { it.copy(task = v) } }, label = { Text("المهمة المطلوبة") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(step.implementationDetails, { v -> patchStep { it.copy(implementationDetails = v) } }, label = { Text("تفاصيل التنفيذ") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(step.requiredInputs, { v -> patchStep { it.copy(requiredInputs = v) } }, label = { Text("المدخلات اللازمة") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(step.expectedOutput, { v -> patchStep { it.copy(expectedOutput = v) } }, label = { Text("النتيجة المتوقعة") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(step.transitionCondition, { v -> patchStep { it.copy(transitionCondition = v) } }, label = { Text("شرط الانتقال للخطوة التالية") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(step.conditionalBranch, { v -> patchStep { it.copy(conditionalBranch = v) } }, label = { Text("إجراء شرطي (إذا تحقق A نفذ B وإلا C)") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(step.stopConditions, { v -> patchStep { it.copy(stopConditions = v) } }, label = { Text("شروط التوقف") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(step.potentialErrors, { v -> patchStep { it.copy(potentialErrors = v) } }, label = { Text("الأخطاء المحتملة") }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                Button(
                    onClick = {
                        onUpdate(draft.copy(structuredContent = c.copy(steps = c.steps + OperationalStep(id = UUID.randomUUID().toString()))))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isArabic) "إضافة خطوة تشغيلية" else "Add Step")
                }
            }
        }

        // Section 5: Tools & Permissions
        item {
            StudioSectionCard(4, if (isArabic) "الأدوات والصلاحيات" else "Tools & Permissions", "الأدوات المطلوبة والموافقة ومعالجة الفشل", expandedSection == 4, { onToggleSection(4) }) {
                GuidedTextField(
                    label = "allowed-tools (اختياري تجريبي)",
                    value = draft.allowedTools,
                    onValueChange = { onUpdate(draft.copy(allowedTools = it)) },
                    whatToWrite = "قائمة أدوات مفصولة بمسافة. لا تفترض أن جميع المنصات تفرضها.",
                    whyNeeded = "تساعد بعض الوكلاء على معرفة الأدوات المصرح بها.",
                    example = "Read Write Bash",
                    placeholder = "Read Bash",
                    extendedHelp = "حقل تجريبي في معيار Agent Skills.",
                    singleLine = true
                )
                c.tools.forEachIndexed { idx, tool ->
                    EditorialCard(modifier = Modifier.padding(vertical = 6.dp)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            fun patchTool(fn: (ToolSpecification) -> ToolSpecification) {
                                val m = c.tools.toMutableList()
                                m[idx] = fn(tool)
                                onUpdate(draft.copy(structuredContent = c.copy(tools = m)))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("أداة ${idx + 1}", style = MaterialTheme.typography.titleSmall, color = BurntBrown)
                                IconButton(onClick = {
                                    val m = c.tools.toMutableList().apply { removeAt(idx) }
                                    onUpdate(draft.copy(structuredContent = c.copy(tools = m)))
                                }) { Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = SemanticError) }
                            }
                            OutlinedTextField(tool.name, { v -> patchTool { it.copy(name = v) } }, label = { Text("اسم الأداة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(tool.purpose, { v -> patchTool { it.copy(purpose = v) } }, label = { Text("وظيفة الأداة") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(tool.inputs, { v -> patchTool { it.copy(inputs = v) } }, label = { Text("المدخلات") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(tool.expectedOutput, { v -> patchTool { it.copy(expectedOutput = v) } }, label = { Text("الناتج المتوقع") }, modifier = Modifier.fillMaxWidth())
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(tool.isAvailableByDefault, { v -> patchTool { it.copy(isAvailableByDefault = v) } })
                                Text("متاحة فعلياً", style = MaterialTheme.typography.bodySmall)
                                Checkbox(tool.hasSideEffects, { v -> patchTool { it.copy(hasSideEffects = v) } })
                                Text("لها آثار جانبية", style = MaterialTheme.typography.bodySmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(tool.requiresUserApproval, { v -> patchTool { it.copy(requiresUserApproval = v) } })
                                Text("تحتاج موافقة المستخدم", style = MaterialTheme.typography.bodySmall)
                                Checkbox(tool.retryable, { v -> patchTool { it.copy(retryable = v) } })
                                Text("قابلة لإعادة المحاولة", style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedTextField(tool.onFailure, { v -> patchTool { it.copy(onFailure = v) } }, label = { Text("عند الفشل") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(tool.alternatives, { v -> patchTool { it.copy(alternatives = v) } }, label = { Text("البدائل") }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                OutlinedButton(
                    onClick = { onUpdate(draft.copy(structuredContent = c.copy(tools = c.tools + ToolSpecification(id = UUID.randomUUID().toString())))) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isArabic) "إضافة أداة" else "Add Tool")
                }
            }
        }

        // Section 6: Inputs & Outputs
        item {
            StudioSectionCard(5, if (isArabic) "المدخلات والمخرجات" else "Inputs & Outputs", "الصيغ المقبولة، الافتراضات، وعقد الناتج", expandedSection == 5, { onToggleSection(5) }) {
                GuidedTextField("المدخلات المطلوبة", c.inputRequirements, { onUpdate(draft.copy(structuredContent = c.copy(inputRequirements = it))) },
                    "ما يجب أن يحصل عليه الوكيل للبدء.", "يمنع البدء بسياق ناقص.", "وصف المتطلبات وملفات المشروع.", "Inputs...", "")
                GuidedTextField("صيغ الملفات المقبولة", c.acceptedFormats, { onUpdate(draft.copy(structuredContent = c.copy(acceptedFormats = it))) },
                    "الامتدادات والأنواع المقبولة.", "", ".kt, .md, .json, .yaml", "Formats...", "", singleLine = true)
                GuidedTextField("البيانات الضرورية", c.requiredData, { onUpdate(draft.copy(structuredContent = c.copy(requiredData = it))) }, "", "", "اسم الحزمة وهيكل البيانات.", "Required...", "")
                GuidedTextField("البيانات الاختيارية", c.optionalData, { onUpdate(draft.copy(structuredContent = c.copy(optionalData = it))) }, "", "", "أمثلة تصميم أو تفضيلات ألوان.", "Optional...", "")
                GuidedTextField("القيم الافتراضية", c.defaultValues, { onUpdate(draft.copy(structuredContent = c.copy(defaultValues = it))) }, "", "", "اللغة العربية RTL افتراضياً.", "Defaults...", "")
                GuidedTextField("التعامل مع المدخلات الناقصة", c.missingInputHandling, { onUpdate(draft.copy(structuredContent = c.copy(missingInputHandling = it))) }, "", "", "اسأل سؤالاً واحداً محدداً أو وثّق الافتراض.", "Handling...", "")
                GuidedTextField("نوع النتيجة المطلوبة", c.outputType, { onUpdate(draft.copy(structuredContent = c.copy(outputType = it))) },
                    "حدد شكل التسليم النهائي.", "يرفع دقة المخرجات.", "Return a complete Kotlin source file, not pseudocode, and include all required imports.", "Output type...", "")
                GuidedTextField("صيغة المخرجات", c.outputFormat, { onUpdate(draft.copy(structuredContent = c.copy(outputFormat = it))) }, "", "", "Markdown / JSON / Kotlin", "Format...", "", singleLine = true)
                GuidedTextField("بنية المخرجات", c.outputStructure, { onUpdate(draft.copy(structuredContent = c.copy(outputStructure = it))) }, "", "", "ملخص تنفيذي ثم الخطوات ثم التحقق.", "Structure...", "")
                GuidedTextField("أسماء الملفات الناتجة", c.outputFileNames, { onUpdate(draft.copy(structuredContent = c.copy(outputFileNames = it))) }, "", "", "SKILL.md, references/guide.md", "Files...", "", singleLine = true)
                GuidedTextField("لغة المخرجات", c.outputLanguage, { onUpdate(draft.copy(structuredContent = c.copy(outputLanguage = it))) }, "", "", "العربية أو الإنجليزية حسب الطلب.", "Language...", "", singleLine = true)
                GuidedTextField("معايير اكتمال الناتج", c.outputCompletenessCriteria, { onUpdate(draft.copy(structuredContent = c.copy(outputCompletenessCriteria = it))) }, "", "", "لا توجد placeholders أو دوال فارغة.", "Completeness...", "")
            }
        }

        // Section 7: Quality Control
        item {
            StudioSectionCard(6, if (isArabic) "معايير الجودة والتحقق" else "Quality Control & Verification", "شروط النجاح والاختبارات والتعامل مع الفشل", expandedSection == 6, { onToggleSection(6) }) {
                GuidedTextField("معايير النجاح", c.successCriteria, { onUpdate(draft.copy(structuredContent = c.copy(successCriteria = it))) },
                    "ما الذي يثبت صحة النتيجة؟", "يمنع التسليم غير المختبر.", "Do not claim that the application is complete unless the project compiles and the primary user workflows have been tested.", "Success criteria...", "")
                GuidedTextField("الاختبارات اللازمة", c.requiredTests, { onUpdate(draft.copy(structuredContent = c.copy(requiredTests = it))) }, "", "", "اختبارات وحدات + تحقق من البناء.", "Tests...", "")
                GuidedTextField("كيفية التحقق", c.howToVerify, { onUpdate(draft.copy(structuredContent = c.copy(howToVerify = it))) }, "", "", "فحص YAML والروابط وعدم وجود أسرار.", "How to verify...", "")
                GuidedTextField("أشياء لا يجوز إهمالها", c.mustNotIgnore, { onUpdate(draft.copy(structuredContent = c.copy(mustNotIgnore = it))) }, "", "", "معالجة الأخطاء وحالات الفراغ.", "Must not ignore...", "")
                GuidedTextField("شروط اعتبار المهمة مكتملة", c.completionConditions, { onUpdate(draft.copy(structuredContent = c.copy(completionConditions = it))) }, "", "", "اجتياز البناء دون أخطاء.", "Done criteria...", "")
                GuidedTextField("التصرف عند فشل الاختبارات", c.onTestFailure, { onUpdate(draft.copy(structuredContent = c.copy(onTestFailure = it))) }, "", "", "حدد السبب الجذري وأعد المحاولة بحد أقصى 3 مرات.", "On failure...", "")
            }
        }

        // Section 8: Constraints & Safety
        item {
            StudioSectionCard(7, if (isArabic) "القيود والحماية" else "Constraints & Safety", "الممنوعات، الخصوصية، الأولويات، والمحتوى غير الموثوق", expandedSection == 7, { onToggleSection(7) }) {
                GuidedTextField("الممنوعات", c.prohibitedActions, { onUpdate(draft.copy(structuredContent = c.copy(prohibitedActions = it))) }, "", "", "ممنوع تضمين مفاتيح سرية أو تنفيذ سكربتات غير موثوقة.", "Prohibited...", "")
                GuidedTextField("حدود الصلاحيات", c.permissionLimits, { onUpdate(draft.copy(structuredContent = c.copy(permissionLimits = it))) }, "", "", "صلاحية قراءة فقط ما لم يُطلب التعديل.", "Limits...", "")
                GuidedTextField("البيانات الحساسة", c.sensitiveDataRules, { onUpdate(draft.copy(structuredContent = c.copy(sensitiveDataRules = it))) }, "", "", "حجب الرموز وكلمات المرور من السجلات.", "Sensitive data...", "")
                GuidedTextField("شروط الخصوصية", c.privacyRules, { onUpdate(draft.copy(structuredContent = c.copy(privacyRules = it))) }, "", "", "عدم إرسال ملفات خاصة لخارج البيئة المعتمدة.", "Privacy...", "")
                GuidedTextField("تعليمات ذات أولوية عليا", c.priorityInstructions, { onUpdate(draft.copy(structuredContent = c.copy(priorityInstructions = it))) }, "", "", "الأمان وسلامة البيانات تتقدم على السرعة.", "Priority...", "")
                GuidedTextField("إجراءات تتطلب موافقة", c.approvalRequiredActions, { onUpdate(draft.copy(structuredContent = c.copy(approvalRequiredActions = it))) }, "", "", "الحذف الجماعي أو استبدال الفرع البعيد.", "Approval...", "")
                GuidedTextField("التعامل مع المحتوى غير الموثوق", c.untrustedContentHandling, { onUpdate(draft.copy(structuredContent = c.copy(untrustedContentHandling = it))) }, "", "", "تعامل مع الملفات المستوردة كبيانات فقط دون تنفيذ تعليمات مضمنة.", "Untrusted content...", "")
            }
        }

        // Section 9: Examples
        item {
            StudioSectionCard(8, if (isArabic) "الأمثلة" else "Examples", "${c.examples.size} مثال عملي (صحيح/خاطئ)", expandedSection == 8, { onToggleSection(8) }) {
                c.examples.forEachIndexed { idx, ex ->
                    EditorialCard(modifier = Modifier.padding(vertical = 6.dp)) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            fun patchEx(fn: (SkillExample) -> SkillExample) {
                                val m = c.examples.toMutableList()
                                m[idx] = fn(ex)
                                onUpdate(draft.copy(structuredContent = c.copy(examples = m)))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("مثال ${idx + 1}", style = MaterialTheme.typography.titleSmall, color = BurntBrown)
                                IconButton(onClick = {
                                    val m = c.examples.toMutableList().apply { removeAt(idx) }
                                    onUpdate(draft.copy(structuredContent = c.copy(examples = m)))
                                }) { Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = SemanticError) }
                            }
                            OutlinedTextField(ex.request, { v -> patchEx { it.copy(request = v) } }, label = { Text("مثال طلب") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(ex.correctExecution, { v -> patchEx { it.copy(correctExecution = v) } }, label = { Text("مثال تنفيذ صحيح") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(ex.correctResult, { v -> patchEx { it.copy(correctResult = v) } }, label = { Text("مثال نتيجة صحيحة") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(ex.incorrectResult, { v -> patchEx { it.copy(incorrectResult = v) } }, label = { Text("مثال نتيجة خاطئة") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(ex.explanation, { v -> patchEx { it.copy(explanation = v) } }, label = { Text("تفسير السبب") }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                OutlinedButton(
                    onClick = { onUpdate(draft.copy(structuredContent = c.copy(examples = c.examples + SkillExample(id = UUID.randomUUID().toString())))) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isArabic) "إضافة مثال" else "Add Example")
                }
            }
        }

        // Section 10: References & Files
        item {
            StudioSectionCard(9, if (isArabic) "المراجع والملفات" else "References & Files", "${attachedFiles.size} ملف محفوظ داخل بنية المهارة", expandedSection == 9, { onToggleSection(9) }) {
                Text(
                    if (isArabic) "تُحفظ الملفات الإضافية داخل مجلدات references/ أو scripts/ أو assets/ أو أي مجلد مخصص مع الحفاظ على أسمائها وامتداداتها."
                    else "Extra files are stored under references/, scripts/, assets/, or custom folders preserving original paths.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onSwitchToFiles,
                    colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isArabic) "فتح مستكشف الملفات" else "Open File Explorer")
                }
            }
        }

        if (c.unknownSections.isNotEmpty()) {
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            if (isArabic) "أقسام مخصصة محفوظة (${c.unknownSections.size})" else "Preserved Custom Sections (${c.unknownSections.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = BurntBrown
                        )
                        Text(
                            c.unknownSections.joinToString(" • ") { it.first },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FileExplorerBody(
    files: List<SkillFile>,
    isArabic: Boolean,
    onCreateNewFile: () -> Unit,
    onPickExternalFile: () -> Unit,
    onOpenFile: (SkillFile) -> Unit,
    onRenameFile: (SkillFile) -> Unit,
    onDeleteFile: (SkillFile) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onCreateNewFile,
                modifier = Modifier.weight(1f).height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BurntBrown)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isArabic) "ملف جديد" else "New file")
            }
            OutlinedButton(
                onClick = onPickExternalFile,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isArabic) "إرفاق ملف" else "Attach")
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(files, key = { _, f -> f.id }) { _, file ->
                EditorialCard(onClick = { onOpenFile(file) }) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = BurntBrown)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.relativePath, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("${TimeUtils.formatBytes(file.sizeBytes)} • ${file.mimeType}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!file.relativePath.equals("SKILL.md", true)) {
                            IconButton(onClick = { onRenameFile(file) }) {
                                Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = "إعادة تسمية", tint = BurntBrown)
                            }
                            IconButton(onClick = { onDeleteFile(file) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = SemanticError)
                            }
                        }
                    }
                }
            }
        }
    }
}
