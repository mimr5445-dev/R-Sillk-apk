package com.example.features.github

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.model.Category
import com.example.domain.model.GitHubRepository
import com.example.domain.model.ImportConflictStrategy
import com.example.domain.model.PushMode
import com.example.domain.model.RepositoryRole
import com.example.domain.model.Skill
import com.example.domain.model.SyncConflict
import com.example.ui.MainViewModel
import com.example.ui.components.EditorialCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BurntBrown
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.SemanticError
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning
import java.util.UUID

@Composable
fun GitHubSyncScreen(
    viewModel: MainViewModel,
    repositories: List<GitHubRepository>,
    skills: List<Skill>,
    categories: List<Category>,
    conflicts: List<SyncConflict>,
    isArabic: Boolean
) {
    val isBusy by viewModel.isBusy.collectAsState()
    val discovery by viewModel.discoveryState.collectAsState()
    val preview by viewModel.importPreview.collectAsState()

    var editingRepo by remember { mutableStateOf<GitHubRepository?>(null) }
    var showAddRepo by remember { mutableStateOf(false) }
    var pullTargetRepo by remember { mutableStateOf<GitHubRepository?>(null) }
    var showPushDialog by remember { mutableStateOf(false) }
    var pullStrategy by remember { mutableStateOf(ImportConflictStrategy.ADD_ONLY) }
    var pullCategoryId by remember { mutableStateOf<String?>(null) }
    var inspectingConflict by remember { mutableStateOf<SyncConflict?>(null) }

    val skillRepos = repositories.filter { it.role != RepositoryRole.APP_RELEASE_ONLY }
    val appRepo = repositories.firstOrNull { it.role == RepositoryRole.APP_RELEASE_ONLY }
    val unresolvedConflicts = conflicts.filter { !it.resolved }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isBusy) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = BurntBrown) }
        }

        // Security & separation notice
        item {
            EditorialCard {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = BurntBrown)
                    Text(
                        text = if (isArabic)
                            "تُحفظ رموز Fine-grained PAT مشفّرة داخل Android Keystore ولا تُعرض بعد الحفظ. مستودع R-sillk-apk معزول عن سحب/دفع المهارات."
                        else
                            "Fine-grained PAT tokens are encrypted in Android Keystore and never displayed again. R-sillk-apk is strictly isolated from skills sync.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Actions Header
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { showAddRepo = true },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("add_repo_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isArabic) "إضافة مستودع" else "Add Repo")
                }
                OutlinedButton(
                    onClick = { showPushDialog = true },
                    enabled = skills.isNotEmpty() && skillRepos.any { it.owner.isNotBlank() },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("push_skills_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isArabic) "Push Skills" else "Push Skills")
                }
            }
        }

        // Active Conflicts Section
        if (unresolvedConflicts.isNotEmpty()) {
            item { SectionHeader(title = if (isArabic) "تعارضات المزامنة (${unresolvedConflicts.size})" else "Sync Conflicts (${unresolvedConflicts.size})") }
            items(unresolvedConflicts, key = { it.id }) { conflict ->
                EditorialCard(onClick = { inspectingConflict = conflict }) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = SemanticError)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(conflict.skillName, style = MaterialTheme.typography.titleSmall, color = SemanticError)
                            Text(conflict.remotePath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { inspectingConflict = conflict }) {
                            Text(if (isArabic) "حل" else "Resolve")
                        }
                    }
                }
            }
        }

        // Skill Library Repositories
        item {
            SectionHeader(title = if (isArabic) "مستودعات المهارات (R-sillk وخارجية)" else "Skills Repositories")
        }
        items(skillRepos, key = { it.id }) { repo ->
            EditorialCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(repo.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (repo.owner.isBlank()) "غير مضبوط • ${repo.repoName}"
                                else "${repo.owner}/${repo.repoName} • ${repo.branch} • ${repo.skillsPath.ifBlank { "auto" }}",
                                style = CodeTextStyle,
                                color = BurntBrown
                            )
                        }
                        IconButton(onClick = { editingRepo = repo }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "تعديل", tint = BurntBrown)
                        }
                        if (repo.role != RepositoryRole.LIBRARY_PRIMARY) {
                            IconButton(onClick = { viewModel.deleteRepository(repo.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = SemanticError)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            Icons.Rounded.Key,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (repo.hasToken) SemanticSuccess else SemanticWarning
                        )
                        Text(
                            text = if (repo.hasToken) {
                                if (isArabic) "رمز وصول مشفّر محفوظ" else "Encrypted token stored"
                            } else {
                                if (isArabic) "بدون رمز وصول (قراءة العام فقط)" else "No token (public read only)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (repo.hasToken) SemanticSuccess else SemanticWarning
                        )
                        if (repo.hasToken) {
                            TextButton(onClick = { viewModel.removeToken(repo.id) }) {
                                Text(if (isArabic) "إزالة الرمز" else "Remove", color = SemanticError)
                            }
                        }
                    }
                    if (repo.lastSyncMessage.isNotBlank()) {
                        Text(repo.lastSyncMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            enabled = repo.owner.isNotBlank(),
                            onClick = { viewModel.testConnection(repo) },
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "اختبار" else "Test")
                        }
                        Button(
                            enabled = repo.owner.isNotBlank(),
                            onClick = {
                                pullTargetRepo = repo
                                viewModel.discoverAndPreviewPull(repo)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("pull_skills_button")
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pull Skills")
                        }
                    }
                }
            }
        }

        // Pull Discovery Preview Panel
        if (pullTargetRepo != null && (discovery != null || preview.isNotEmpty())) {
            val target = pullTargetRepo!!
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (isArabic) "نتائج الاكتشاف من ${target.repoName}" else "Discovery Results", style = MaterialTheme.typography.titleMedium)
                        discovery?.let { d ->
                            if (d.wasTruncatedFallbackUsed) {
                                Text(
                                    if (isArabic) "تم تفعيل المسح التدرّجي للمجلدات لأن شجرة GitHub كانت مبتورة (truncated)."
                                    else "Incremental subtree scan used because GitHub tree was truncated.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SemanticWarning
                                )
                            }
                            if (d.candidateRoots.isNotEmpty()) {
                                Text("مسارات مهارات مكتشفة: ${d.candidateRoots.joinToString(", ")}", style = CodeTextStyle)
                            }
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ImportConflictStrategy.entries.forEach { st ->
                                val lbl = when (st) {
                                    ImportConflictStrategy.ADD_ONLY -> "جديد فقط"
                                    ImportConflictStrategy.ADD_AND_UPDATE -> "إضافة وتحديث"
                                    ImportConflictStrategy.REPLACE_LIBRARY -> "استبدال"
                                    ImportConflictStrategy.KEEP_AS_COPY -> "نسخة مستقلة"
                                }
                                FilterChip(selected = pullStrategy == st, onClick = { pullStrategy = st }, label = { Text(lbl) })
                            }
                        }
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = pullCategoryId == null, onClick = { pullCategoryId = null }, label = { Text("تلقائي") })
                            categories.forEach { c ->
                                FilterChip(selected = pullCategoryId == c.id, onClick = { pullCategoryId = c.id }, label = { Text(c.name) })
                            }
                        }
                        preview.forEach { item ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = item.selected, onCheckedChange = { viewModel.togglePreviewSelection(item.tempId) })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.displayTitle.ifBlank { item.name }, style = MaterialTheme.typography.titleSmall)
                                    Text("${item.sourcePath} • ${item.status.name} • ${item.files.size + 1} ملف", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { viewModel.clearImportPreview(); pullTargetRepo = null }, modifier = Modifier.weight(1f).height(48.dp)) {
                                Text(if (isArabic) "إلغاء" else "Cancel")
                            }
                            Button(
                                onClick = {
                                    viewModel.commitPull(target, pullStrategy, pullCategoryId)
                                    pullTargetRepo = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text(if (isArabic) "تأكيد السحب" else "Commit Pull") }
                        }
                    }
                }
            }
        }

        // Isolated App Repo Reference Card
        if (appRepo != null) {
            item {
                SectionHeader(title = if (isArabic) "مستودع التطبيق المعزول (للتحديثات فقط)" else "Isolated App Repository")
                EditorialCard {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(appRepo.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (appRepo.owner.isBlank()) "R-sillk-apk (غير مضبوط)" else "${appRepo.owner}/${appRepo.repoName}",
                                style = CodeTextStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (isArabic) "ممنوع استخدام هذا المستودع لاستيراد أو دفع المهارات."
                                else "Disabled for skills import/push by architectural rule.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SemanticWarning
                            )
                        }
                        IconButton(onClick = { editingRepo = appRepo }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "تعديل", tint = BurntBrown)
                        }
                    }
                }
            }
        }
    }

    if (showAddRepo || editingRepo != null) {
        RepoEditorDialog(
            initial = editingRepo,
            isArabic = isArabic,
            onDismiss = { showAddRepo = false; editingRepo = null },
            onSave = { repo, token ->
                viewModel.saveRepository(repo, token)
                showAddRepo = false
                editingRepo = null
            }
        )
    }

    if (showPushDialog) {
        PushSkillsDialog(
            skills = skills,
            repos = skillRepos.filter { it.owner.isNotBlank() },
            isArabic = isArabic,
            onDismiss = { showPushDialog = false },
            onConfirm = { selectedRepos, selectedSkills, mode, fileName ->
                viewModel.pushToRepositories(selectedRepos, selectedSkills, mode, fileName)
                showPushDialog = false
            }
        )
    }

    if (inspectingConflict != null) {
        val c = inspectingConflict!!
        AlertDialog(
            onDismissRequest = { inspectingConflict = null },
            title = { Text("حل تعارض: ${c.skillName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("المحلي (localHash: ${c.localHash.take(8)}):", style = MaterialTheme.typography.labelMedium, color = BurntBrown)
                    Text(c.localMarkdown.take(300), style = CodeTextStyle)
                    Text("البعيد (remoteHash: ${c.remoteHash.take(8)}):", style = MaterialTheme.typography.labelMedium, color = SemanticError)
                    Text(c.remoteMarkdown.take(300), style = CodeTextStyle)
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.resolveConflict(c.id, useRemote = true); inspectingConflict = null },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntBrown)
                ) { Text("اعتماد البعيد") }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.resolveConflict(c.id, useRemote = false); inspectingConflict = null }) {
                    Text("الاحتفاظ بالمحلي")
                }
            }
        )
    }
}

@Composable
private fun RepoEditorDialog(
    initial: GitHubRepository?,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onSave: (GitHubRepository, String?) -> Unit
) {
    val isAppRepo = initial?.role == RepositoryRole.APP_RELEASE_ONLY
    var displayName by remember { mutableStateOf(initial?.displayName.orEmpty()) }
    var owner by remember { mutableStateOf(initial?.owner.orEmpty()) }
    var repoName by remember { mutableStateOf(initial?.repoName.orEmpty()) }
    var branch by remember { mutableStateOf(initial?.branch ?: "main") }
    var skillsPath by remember { mutableStateOf(initial?.skillsPath ?: "skills") }
    var pushPath by remember { mutableStateOf(initial?.pushPath ?: "skills") }
    var token by remember { mutableStateOf("") } // Never prefill saved token!

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "إضافة مستودع GitHub" else "تعديل إعدادات المستودع") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(displayName, { displayName = it }, label = { Text("الاسم التعريفي") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(owner, { owner = it }, label = { Text("اسم المالك (Owner)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(repoName, { repoName = it }, label = { Text("اسم المستودع (Repo)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(branch, { branch = it }, label = { Text("الفرع (Branch)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (!isAppRepo) {
                    OutlinedTextField(skillsPath, { skillsPath = it }, label = { Text("مسار قراءة المهارات") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(pushPath, { pushPath = it }, label = { Text("مسار دفع المهارات الجديدة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text(if (initial?.hasToken == true) "تحديث Fine-grained PAT (اختياري)" else "Fine-grained PAT") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    if (isArabic) "أقل صلاحيات مطلوبة: Metadata: Read وContents: Read (أو Read & Write للدفع)."
                    else "Least privilege: Metadata Read + Contents Read (or Read & Write for push).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                enabled = owner.isNotBlank() && repoName.isNotBlank(),
                onClick = {
                    val repo = (initial ?: GitHubRepository(
                        id = "repo-${UUID.randomUUID().toString().take(8)}",
                        displayName = displayName.ifBlank { repoName.trim() },
                        owner = owner.trim(),
                        repoName = repoName.trim(),
                        url = "https://github.com/${owner.trim()}/${repoName.trim()}",
                        role = RepositoryRole.LIBRARY_EXTERNAL
                    )).copy(
                        displayName = displayName.ifBlank { repoName.trim() },
                        owner = owner.trim(),
                        repoName = repoName.trim(),
                        url = "https://github.com/${owner.trim()}/${repoName.trim()}",
                        branch = branch.trim().ifBlank { "main" },
                        skillsPath = if (isAppRepo) "" else skillsPath.trim('/'),
                        pushPath = if (isAppRepo) "" else pushPath.trim('/')
                    )
                    onSave(repo, token.takeIf { it.isNotBlank() })
                },
                colors = ButtonDefaults.buttonColors(containerColor = BurntBrown)
            ) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
private fun PushSkillsDialog(
    skills: List<Skill>,
    repos: List<GitHubRepository>,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (List<GitHubRepository>, List<String>, PushMode, String) -> Unit
) {
    var selectedRepoIds by remember { mutableStateOf(repos.firstOrNull()?.let { setOf(it.id) } ?: emptySet()) }
    var selectedSkillIds by remember { mutableStateOf(skills.firstOrNull()?.let { setOf(it.id) } ?: emptySet()) }
    var mode by remember { mutableStateOf(PushMode.UNPACKED_FOLDER) }
    var singleFile by remember { mutableStateOf("SKILL.md") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isArabic) "دفع المهارات إلى GitHub" else "Push Skills to GitHub") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("طريقة الدفع:", style = MaterialTheme.typography.titleSmall)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(mode == PushMode.UNPACKED_FOLDER, { mode = PushMode.UNPACKED_FOLDER }, label = { Text("مجلد مفكوك") })
                    FilterChip(mode == PushMode.ZIP_ARCHIVE, { mode = PushMode.ZIP_ARCHIVE }, label = { Text("أرشيف ZIP") })
                    FilterChip(mode == PushMode.SINGLE_FILE, { mode = PushMode.SINGLE_FILE }, label = { Text("ملف محدد") })
                }
                if (mode == PushMode.SINGLE_FILE) {
                    OutlinedTextField(singleFile, { singleFile = it }, label = { Text("المسار داخل المهارة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Text("المستودعات الوجهة (${selectedRepoIds.size}):", style = MaterialTheme.typography.titleSmall)
                repos.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = r.id in selectedRepoIds,
                            onCheckedChange = { c -> selectedRepoIds = if (c) selectedRepoIds + r.id else selectedRepoIds - r.id }
                        )
                        Text("${r.repoName} → ${r.pushPath}/", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("المهارات (${selectedSkillIds.size}):", style = MaterialTheme.typography.titleSmall)
                skills.take(6).forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = s.id in selectedSkillIds,
                            onCheckedChange = { c -> selectedSkillIds = if (c) selectedSkillIds + s.id else selectedSkillIds - s.id }
                        )
                        Text(s.name, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedRepoIds.isNotEmpty() && selectedSkillIds.isNotEmpty(),
                onClick = {
                    val chosenRepos = repos.filter { it.id in selectedRepoIds }
                    onConfirm(chosenRepos, selectedSkillIds.toList(), mode, singleFile)
                },
                colors = ButtonDefaults.buttonColors(containerColor = BurntBrown)
            ) { Text(if (isArabic) "دفع الآن" else "Push Now") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
