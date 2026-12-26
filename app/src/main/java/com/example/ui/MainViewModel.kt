package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RSillkApp
import com.example.core.common.AppLanguage
import com.example.core.preferences.UserSettings
import com.example.data.remote.DiscoveryResult
import com.example.data.remote.UpdateVerificationResult
import com.example.domain.model.AppRelease
import com.example.domain.model.Category
import com.example.domain.model.GitHubRepository
import com.example.domain.model.ImportConflictStrategy
import com.example.domain.model.ImportJob
import com.example.domain.model.ImportPreviewItem
import com.example.domain.model.PushMode
import com.example.domain.model.Skill
import com.example.domain.model.SkillFile
import com.example.domain.model.SkillVersion
import com.example.domain.model.SyncConflict
import com.example.domain.model.SyncLogEntry
import com.example.domain.model.SyncOperation
import com.example.workers.GitHubSyncWorker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class Error(val text: String) : UiEvent
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val repository = (application as RSillkApp).container.repository

    val settings: StateFlow<UserSettings> = repository.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val categories: StateFlow<List<Category>> = repository.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val skills: StateFlow<List<Skill>> = repository.skills
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val repositories: StateFlow<List<GitHubRepository>> = repository.repositories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val syncOperations: StateFlow<List<SyncOperation>> = repository.syncOperations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val conflicts: StateFlow<List<SyncConflict>> = repository.conflicts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val logs: StateFlow<List<SyncLogEntry>> = repository.logs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    // Import / GitHub preview state
    private val _importPreview = MutableStateFlow<List<ImportPreviewItem>>(emptyList())
    val importPreview: StateFlow<List<ImportPreviewItem>> = _importPreview.asStateFlow()

    private val _importWarnings = MutableStateFlow<List<String>>(emptyList())
    val importWarnings: StateFlow<List<String>> = _importWarnings.asStateFlow()

    private val _lastImportJob = MutableStateFlow<ImportJob?>(null)
    val lastImportJob: StateFlow<ImportJob?> = _lastImportJob.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _discoveryState = MutableStateFlow<DiscoveryResult?>(null)
    val discoveryState: StateFlow<DiscoveryResult?> = _discoveryState.asStateFlow()

    private val _latestRelease = MutableStateFlow<AppRelease?>(null)
    val latestRelease: StateFlow<AppRelease?> = _latestRelease.asStateFlow()

    private val _updateProgress = MutableStateFlow(0f)
    val updateProgress: StateFlow<Float> = _updateProgress.asStateFlow()

    private val _verifiedApk = MutableStateFlow<File?>(null)
    val verifiedApk: StateFlow<File?> = _verifiedApk.asStateFlow()

    private val _updateStatusMsg = MutableStateFlow("")
    val updateStatusMsg: StateFlow<String> = _updateStatusMsg.asStateFlow()

    private val _backups = MutableStateFlow<List<File>>(emptyList())
    val backups: StateFlow<List<File>> = _backups.asStateFlow()

    init {
        refreshBackups()
    }

    fun observeSkill(id: String): Flow<Skill?> = repository.observeSkill(id)
    fun observeFiles(skillId: String): Flow<List<SkillFile>> = repository.observeFiles(skillId)
    fun observeVersions(skillId: String): Flow<List<SkillVersion>> = repository.observeVersions(skillId)

    fun setLanguage(lang: AppLanguage) = viewModelScope.launch {
        repository.preferences.setLanguage(lang)
    }

    fun setAutoSync(enabled: Boolean) = viewModelScope.launch {
        repository.preferences.setAutoSync(enabled)
    }

    fun setWifiOnly(enabled: Boolean) = viewModelScope.launch {
        repository.preferences.setWifiOnly(enabled)
    }

    fun saveCategory(category: Category) = viewModelScope.launch {
        repository.saveCategory(category)
        _events.emit(UiEvent.Message("تم حفظ التصنيف."))
    }

    fun deleteCategory(categoryId: String) = viewModelScope.launch {
        repository.deleteCategory(categoryId)
        _events.emit(UiEvent.Message("تم حذف التصنيف."))
    }

    fun reorderCategories(ordered: List<Category>) = viewModelScope.launch {
        repository.reorderCategories(ordered)
    }

    fun toggleFavorite(skillId: String, favorite: Boolean) = viewModelScope.launch {
        repository.toggleFavorite(skillId, favorite)
    }

    fun moveSkillToCategory(skillId: String, categoryId: String?) = viewModelScope.launch {
        repository.moveSkillToCategory(skillId, categoryId)
        _events.emit(UiEvent.Message("تم نقل المهارة."))
    }

    fun deleteSkill(skillId: String) = viewModelScope.launch {
        repository.deleteSkill(skillId)
        _events.emit(UiEvent.Message("تم حذف المهارة."))
    }

    fun saveSkill(skill: Skill, snapshot: Boolean = true, summary: String = "حفظ تعديلات المهارة") {
        viewModelScope.launch {
            runCatching { repository.saveSkill(skill, snapshot, summary) }
                .onSuccess { _events.emit(UiEvent.Message("تم حفظ المهارة بنجاح.")) }
                .onFailure { _events.emit(UiEvent.Error(it.message ?: "تعذر حفظ المهارة.")) }
        }
    }

    fun addOrUpdateAttachment(skillId: String, relPath: String, bytes: ByteArray) = viewModelScope.launch {
        runCatching { repository.writeSkillAttachment(skillId, relPath, bytes) }
            .onSuccess { _events.emit(UiEvent.Message("تم حفظ الملف: $relPath")) }
            .onFailure { _events.emit(UiEvent.Error(it.message ?: "مسار غير صالح.")) }
    }

    fun deleteAttachment(skillId: String, relPath: String) = viewModelScope.launch {
        repository.deleteSkillAttachment(skillId, relPath)
        _events.emit(UiEvent.Message("تم حذف الملف."))
    }

    fun renameAttachment(skillId: String, oldPath: String, newPath: String) = viewModelScope.launch {
        val ok = repository.renameSkillAttachment(skillId, oldPath, newPath)
        _events.emit(if (ok) UiEvent.Message("تم نقل/إعادة تسمية الملف.") else UiEvent.Error("تعذر إعادة تسمية الملف."))
    }

    // ---- Import / Export ----
    fun previewMarkdownImport(markdown: String) = viewModelScope.launch {
        _isBusy.value = true
        runCatching { repository.previewImportFromMarkdown(markdown) }
            .onSuccess { _importPreview.value = it; _importWarnings.value = emptyList() }
            .onFailure { _events.emit(UiEvent.Error(it.message ?: "تعذر تحليل النص.")) }
        _isBusy.value = false
    }

    fun previewZipImport(uri: Uri) = viewModelScope.launch {
        _isBusy.value = true
        runCatching {
            val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalArgumentException("تعذر قراءة ملف ZIP.")
            repository.previewImportFromZipBytes(bytes)
        }.onSuccess { (items, skipped) ->
            _importPreview.value = items
            _importWarnings.value = skipped
            if (skipped.isNotEmpty()) {
                _events.emit(UiEvent.Message("تم تجاهل ${skipped.size} مسار غير آمن."))
            }
        }.onFailure {
            _events.emit(UiEvent.Error(it.message ?: "فشل قراءة أرشيف ZIP."))
        }
        _isBusy.value = false
    }

    fun previewFolderImport(treeUri: Uri) = viewModelScope.launch {
        _isBusy.value = true
        runCatching { repository.previewImportFromFolderUri(treeUri) }
            .onSuccess { (items, skipped) ->
                _importPreview.value = items
                _importWarnings.value = skipped
            }
            .onFailure { _events.emit(UiEvent.Error(it.message ?: "فشل قراءة المجلد.")) }
        _isBusy.value = false
    }

    fun togglePreviewSelection(tempId: String) {
        _importPreview.value = _importPreview.value.map {
            if (it.tempId == tempId) it.copy(selected = !it.selected) else it
        }
    }

    fun clearImportPreview() {
        _importPreview.value = emptyList()
        _importWarnings.value = emptyList()
    }

    fun commitImport(strategy: ImportConflictStrategy, targetCategoryId: String?, sourceLabel: String) =
        viewModelScope.launch {
            _isBusy.value = true
            runCatching { repository.commitImport(_importPreview.value, strategy, targetCategoryId, sourceLabel) }
                .onSuccess { job ->
                    _lastImportJob.value = job
                    _importPreview.value = emptyList()
                    refreshBackups()
                    _events.emit(UiEvent.Message("اكتمل الاستيراد: ${job.newCount} جديد، ${job.updateCount} محدّث، ${job.conflictCount} تعارض."))
                }
                .onFailure { _events.emit(UiEvent.Error(it.message ?: "فشل الاستيراد.")) }
            _isBusy.value = false
        }

    fun exportToUri(uri: Uri, bytes: ByteArray, successMsg: String) = viewModelScope.launch {
        runCatching {
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("تعذر فتح ملف الحفظ.")
        }.onSuccess { _events.emit(UiEvent.Message(successMsg)) }
            .onFailure { _events.emit(UiEvent.Error(it.message ?: "فشل التصدير.")) }
    }

    fun exportFolderToSaf(treeUri: Uri, skillIds: List<String>) = viewModelScope.launch {
        _isBusy.value = true
        runCatching { repository.writeExportToFolder(treeUri, skillIds) }
            .onSuccess { job -> _events.emit(UiEvent.Message("تم تصدير ${job.fileCount} ملف إلى المجلد بنجاح.")) }
            .onFailure { _events.emit(UiEvent.Error(it.message ?: "فشل تصدير المجلد.")) }
        _isBusy.value = false
    }

    // ---- GitHub Sync ----
    fun saveRepository(repo: GitHubRepository, newToken: String?) = viewModelScope.launch {
        runCatching { repository.saveRepository(repo, newToken) }
            .onSuccess { _events.emit(UiEvent.Message("تم حفظ إعدادات المستودع بأمان.")) }
            .onFailure { _events.emit(UiEvent.Error(it.message ?: "تعذر الحفظ.")) }
    }

    fun removeToken(repoId: String) = viewModelScope.launch {
        repository.removeRepositoryToken(repoId)
        _events.emit(UiEvent.Message("تمت إزالة رمز الوصول المشفّر."))
    }

    fun deleteRepository(repoId: String) = viewModelScope.launch {
        repository.deleteRepository(repoId)
        _events.emit(UiEvent.Message("تم حذف المستودع."))
    }

    fun testConnection(repo: GitHubRepository) = viewModelScope.launch {
        _isBusy.value = true
        val res = repository.testRepositoryConnection(repo)
        _events.emit(if (res.ok) UiEvent.Message(res.message) else UiEvent.Error(res.message))
        _isBusy.value = false
    }

    fun discoverAndPreviewPull(repo: GitHubRepository) = viewModelScope.launch {
        _isBusy.value = true
        runCatching {
            val discovery = repository.discoverRemoteSkills(repo)
            _discoveryState.value = discovery
            val preview = repository.buildPullPreview(repo, discovery)
            _importPreview.value = preview
            discovery
        }.onSuccess { d ->
            _events.emit(UiEvent.Message("تم اكتشاف ${d.skillDirectories.size} مهارة في المستودع."))
        }.onFailure {
            _events.emit(UiEvent.Error(it.message ?: "فشل فحص المستودع."))
        }
        _isBusy.value = false
    }

    fun commitPull(repo: GitHubRepository, strategy: ImportConflictStrategy, targetCategoryId: String?) =
        viewModelScope.launch {
            val commitSha = _discoveryState.value?.commitSha.orEmpty()
            _isBusy.value = true
            runCatching { repository.commitPullFromGitHub(repo, _importPreview.value, strategy, targetCategoryId, commitSha) }
                .onSuccess { job ->
                    _lastImportJob.value = job
                    _importPreview.value = emptyList()
                    _events.emit(UiEvent.Message("تم السحب: ${job.newCount} جديد، ${job.updateCount} محدّث، ${job.conflictCount} تعارض."))
                }
                .onFailure { _events.emit(UiEvent.Error(it.message ?: "فشل السحب من GitHub.")) }
            _isBusy.value = false
        }

    fun pushToRepositories(
        repos: List<GitHubRepository>,
        skillIds: List<String>,
        mode: PushMode,
        singleFilePath: String = "SKILL.md"
    ) = viewModelScope.launch {
        _isBusy.value = true
        var successes = 0
        var queued = 0
        for (repo in repos) {
            runCatching {
                repository.pushSkillsToRepo(repo, skillIds, mode, singleFilePath)
            }.onSuccess {
                successes++
            }.onFailure { err ->
                queued++
                _events.emit(UiEvent.Error("${repo.repoName}: ${err.message}"))
            }
        }
        if (queued > 0) {
            GitHubSyncWorker.enqueueImmediate(getApplication(), settings.value.wifiOnlySync)
        }
        if (successes > 0) {
            _events.emit(UiEvent.Message("تم دفع المهارات إلى $successes مستودع بنجاح في Commit ذري."))
        }
        _isBusy.value = false
    }

    fun resolveConflict(conflictId: String, useRemote: Boolean) = viewModelScope.launch {
        repository.resolveConflict(conflictId, useRemote)
        _events.emit(UiEvent.Message("تم حل التعارض بنجاح."))
    }

    fun clearLogs() = viewModelScope.launch {
        repository.clearLogs()
        _events.emit(UiEvent.Message("تم مسح سجل العمليات."))
    }

    // ---- Backups ----
    fun createManualBackup() = viewModelScope.launch {
        runCatching { repository.createManualBackup() }
            .onSuccess { file ->
                refreshBackups()
                _events.emit(UiEvent.Message("تم إنشاء نسخة احتياطية: ${file.name}"))
            }
            .onFailure { _events.emit(UiEvent.Error(it.message ?: "تعذر إنشاء النسخة.")) }
    }

    fun refreshBackups() {
        _backups.value = repository.backupManager.listBackups()
    }

    // ---- App Updates (R-sillk-apk ONLY) ----
    fun checkAppUpdates() = viewModelScope.launch {
        _isBusy.value = true
        _updateStatusMsg.value = "جاري فحص مستودع R-sillk-apk..."
        runCatching { repository.checkAppUpdate() }
            .onSuccess { release ->
                _latestRelease.value = release
                if (release == null) {
                    _updateStatusMsg.value = "لا توجد إصدارات منشورة بعد في مستودع التطبيق."
                } else {
                    val cur = repository.updateManager.currentVersionCode()
                    _updateStatusMsg.value = if (release.versionCode > cur) {
                        "يتوفر تحديث جديد: ${release.versionName}"
                    } else {
                        "أنت تستخدم أحدث إصدار (${repository.updateManager.currentVersionName()})."
                    }
                }
            }
            .onFailure {
                _updateStatusMsg.value = it.message ?: "تعذر فحص التحديثات."
                _events.emit(UiEvent.Error(_updateStatusMsg.value))
            }
        _isBusy.value = false
    }

    fun downloadAndVerifyUpdate(release: AppRelease) = viewModelScope.launch {
        _isBusy.value = true
        _updateProgress.value = 0f
        _verifiedApk.value = null
        _updateStatusMsg.value = "جاري تنزيل التحديث والتحقق من البصمة والتوقيع..."
        val token = repository.tokenStore.getToken("repo-app-updates")
        val result: UpdateVerificationResult = repository.updateManager.downloadAndVerify(
            release = release,
            token = token,
            onProgress = { _updateProgress.value = it }
        )
        _updateStatusMsg.value = result.message
        if (result.valid && result.apkFile != null) {
            _verifiedApk.value = result.apkFile
            _events.emit(UiEvent.Message("التحديث جاهز للتثبيت بعد التحقق الأمني."))
        } else {
            _events.emit(UiEvent.Error(result.message))
        }
        _isBusy.value = false
    }

    fun launchInstaller() {
        val apk = _verifiedApk.value ?: return
        val ok = repository.updateManager.launchSystemInstaller(apk)
        if (!ok) {
            viewModelScope.launch {
                _events.emit(UiEvent.Error("اسمح للتطبيق بتثبيت التحديثات من إعدادات النظام أولاً."))
            }
        }
    }
}
