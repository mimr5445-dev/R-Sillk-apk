package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.core.common.Hashing
import com.example.core.common.SafePath
import com.example.core.common.SecretScanner
import com.example.core.common.TimeUtils
import com.example.core.database.EntityMappers.toDomain
import com.example.core.database.EntityMappers.toEntity
import com.example.core.database.RSillkDao
import com.example.core.files.LibraryBackupManager
import com.example.core.files.SkillFileStore
import com.example.core.files.ZipSecurityEngine
import com.example.core.markdown.SkillMarkdownCodec
import com.example.core.preferences.AppPreferences
import com.example.core.security.KeystoreTokenStore
import com.example.core.yaml.SkillFrontmatterParser
import com.example.data.local.DefaultSeeds
import com.example.data.remote.AppUpdateManager
import com.example.data.remote.AtomicPushResult
import com.example.data.remote.ConnectionTestResult
import com.example.data.remote.DiscoveryResult
import com.example.data.remote.GitHubSyncService
import com.example.domain.model.AppRelease
import com.example.domain.model.Category
import com.example.domain.model.ExportJob
import com.example.domain.model.GitHubRepository
import com.example.domain.model.ImportConflictStrategy
import com.example.domain.model.ImportItemStatus
import com.example.domain.model.ImportJob
import com.example.domain.model.ImportPreviewItem
import com.example.domain.model.PushMode
import com.example.domain.model.RepositoryMapping
import com.example.domain.model.RepositoryRole
import com.example.domain.model.Skill
import com.example.domain.model.SkillFile
import com.example.domain.model.SkillVersion
import com.example.domain.model.SyncConflict
import com.example.domain.model.SyncLogEntry
import com.example.domain.model.SyncOperation
import com.example.domain.model.SyncStatus
import com.example.domain.sync.DeduplicationEngine
import com.example.domain.sync.ThreeWaySyncEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID

class RSillkRepository(
    private val context: Context,
    private val dao: RSillkDao,
    val fileStore: SkillFileStore,
    val tokenStore: KeystoreTokenStore,
    val backupManager: LibraryBackupManager,
    val preferences: AppPreferences,
    val gitHubService: GitHubSyncService,
    val updateManager: AppUpdateManager
) {
    val categories: Flow<List<Category>> = dao.observeCategories().map { list -> list.map { it.toDomain() } }
    val skills: Flow<List<Skill>> = dao.observeSkills().map { list -> list.map { it.toDomain() } }
    val repositories: Flow<List<GitHubRepository>> = dao.observeRepositories().map { list ->
        list.map { it.toDomain().copy(hasToken = tokenStore.hasToken(it.id)) }
    }
    val syncOperations: Flow<List<SyncOperation>> = dao.observeSyncOperations().map { list -> list.map { it.toDomain() } }
    val conflicts: Flow<List<SyncConflict>> = dao.observeConflicts().map { list -> list.map { it.toDomain() } }
    val logs: Flow<List<SyncLogEntry>> = dao.observeLogs().map { list -> list.map { it.toDomain() } }

    fun observeSkill(id: String): Flow<Skill?> = dao.observeSkillById(id).map { it?.toDomain() }
    fun observeFiles(skillId: String): Flow<List<SkillFile>> = dao.observeFilesForSkill(skillId).map { list -> list.map { it.toDomain() } }
    fun observeVersions(skillId: String): Flow<List<SkillVersion>> = dao.observeVersionsForSkill(skillId).map { list -> list.map { it.toDomain() } }
    fun observeMappings(skillId: String): Flow<List<RepositoryMapping>> = dao.observeMappingsForSkill(skillId).map { list -> list.map { it.toDomain() } }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        if (dao.getCategoriesOnce().isEmpty()) {
            dao.upsertCategories(DefaultSeeds.defaultCategories().map { it.toEntity() })
        }
        val existingRepos = dao.getRepositoriesOnce()
        if (existingRepos.isEmpty()) {
            dao.upsertRepositories(DefaultSeeds.defaultRepositories().map { it.toEntity() })
        }
    }

    // ---- Categories ----
    suspend fun saveCategory(category: Category) = withContext(Dispatchers.IO) {
        dao.upsertCategory(category.toEntity())
    }

    suspend fun deleteCategory(categoryId: String) = withContext(Dispatchers.IO) {
        dao.reassignCategory(categoryId, null)
        dao.deleteCategoryById(categoryId)
    }

    suspend fun reorderCategories(ordered: List<Category>) = withContext(Dispatchers.IO) {
        dao.upsertCategories(ordered.mapIndexed { index, cat -> cat.copy(sortOrder = index).toEntity() })
    }

    // ---- Skills & Files ----
    suspend fun getSkillOnce(id: String): Skill? = withContext(Dispatchers.IO) {
        dao.getSkillById(id)?.toDomain()
    }

    suspend fun saveSkill(skill: Skill, createVersionSnapshot: Boolean = false, changeSummary: String = "تعديل"): Skill =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val normalizedMarkdown = skill.rawMarkdown.ifBlank { SkillMarkdownCodec.buildMarkdown(skill) }
            fileStore.writeFile(skill.id, "SKILL.md", normalizedMarkdown.toByteArray(Charsets.UTF_8))

            val metaJson = buildSkillJson(skill)
            fileStore.writeFile(skill.id, "skill.json", metaJson.toByteArray(Charsets.UTF_8))

            val allDiskFiles = fileStore.listAllFiles(skill.id)
            val bundleHash = ThreeWaySyncEngine.computeBundleHash(
                normalizedMarkdown,
                allDiskFiles.filter { !it.first.equals("SKILL.md", true) && !it.first.equals("skill.json", true) }
            )

            val newSyncStatus = when {
                skill.baseHash == null -> SyncStatus.LOCAL_ONLY
                bundleHash != skill.baseHash && skill.remoteHash != null && skill.remoteHash != skill.baseHash -> SyncStatus.CONFLICT
                bundleHash != skill.baseHash -> SyncStatus.LOCAL_MODIFIED
                else -> SyncStatus.SYNCED
            }

            val finalSkill = skill.copy(
                rawMarkdown = normalizedMarkdown,
                contentHash = Hashing.sha256(normalizedMarkdown),
                localHash = bundleHash,
                fileCount = allDiskFiles.size.coerceAtLeast(1),
                syncStatus = newSyncStatus,
                updatedAt = now
            )

            val fileEntities = allDiskFiles.map { (path, bytes) ->
                SkillFile(
                    id = "${finalSkill.id}::$path",
                    skillId = finalSkill.id,
                    relativePath = path,
                    isDirectory = false,
                    sizeBytes = bytes.size.toLong(),
                    mimeType = fileStore.detectMimeType(path),
                    sha256 = Hashing.sha256(bytes),
                    updatedAt = now
                ).toEntity()
            }

            val versionEntity = if (createVersionSnapshot) {
                SkillVersion(
                    id = UUID.randomUUID().toString(),
                    skillId = finalSkill.id,
                    version = finalSkill.version,
                    contentHash = finalSkill.contentHash,
                    rawMarkdown = normalizedMarkdown,
                    changeSummary = changeSummary,
                    createdAt = now
                ).toEntity()
            } else null

            dao.saveSkillWithFiles(finalSkill.toEntity(), fileEntities, versionEntity)
            finalSkill
        }

    suspend fun toggleFavorite(skillId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        dao.setFavorite(skillId, favorite)
    }

    suspend fun moveSkillToCategory(skillId: String, categoryId: String?) = withContext(Dispatchers.IO) {
        val current = dao.getSkillById(skillId)?.toDomain() ?: return@withContext
        saveSkill(current.copy(categoryId = categoryId), createVersionSnapshot = false)
    }

    suspend fun deleteSkill(skillId: String) = withContext(Dispatchers.IO) {
        fileStore.deleteSkillFolder(skillId)
        dao.deleteSkillById(skillId)
    }

    suspend fun readSkillFileContent(skillId: String, relativePath: String): ByteArray? = withContext(Dispatchers.IO) {
        fileStore.readFile(skillId, relativePath)
    }

    suspend fun writeSkillAttachment(skillId: String, relativePath: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val (cleanPath, _) = fileStore.writeFile(skillId, relativePath, bytes)
        val skill = dao.getSkillById(skillId)?.toDomain() ?: return@withContext
        if (cleanPath.equals("SKILL.md", ignoreCase = true)) {
            val parsed = SkillMarkdownCodec.parseIntoSkill(String(bytes, Charsets.UTF_8), skill)
            saveSkill(parsed, createVersionSnapshot = true, changeSummary = "تعديل SKILL.md من مستكشف الملفات")
        } else {
            saveSkill(skill, createVersionSnapshot = false)
        }
    }

    suspend fun deleteSkillAttachment(skillId: String, relativePath: String) = withContext(Dispatchers.IO) {
        if (relativePath.equals("SKILL.md", ignoreCase = true)) return@withContext
        fileStore.deleteFile(skillId, relativePath)
        val skill = dao.getSkillById(skillId)?.toDomain() ?: return@withContext
        saveSkill(skill, createVersionSnapshot = false)
    }

    suspend fun renameSkillAttachment(skillId: String, oldPath: String, newPath: String): Boolean = withContext(Dispatchers.IO) {
        if (oldPath.equals("SKILL.md", ignoreCase = true)) return@withContext false
        val ok = fileStore.renameOrMoveFile(skillId, oldPath, newPath)
        if (ok) {
            dao.getSkillById(skillId)?.toDomain()?.let { saveSkill(it, createVersionSnapshot = false) }
        }
        ok
    }

    // ---- Import Preview & Execution ----
    suspend fun previewImportFromMarkdown(rawMarkdown: String, sourceLabel: String = "لصق Markdown"): List<ImportPreviewItem> =
        withContext(Dispatchers.IO) {
            val existing = dao.getSkillsOnce().map { it.toDomain() }
            buildPreviewItemsFromEntries(
                entries = listOf("SKILL.md" to rawMarkdown.toByteArray(Charsets.UTF_8)),
                existingSkills = existing,
                sourceRoot = sourceLabel
            )
        }

    suspend fun previewImportFromZipBytes(zipBytes: ByteArray): Pair<List<ImportPreviewItem>, List<String>> =
        withContext(Dispatchers.IO) {
            val extracted = ZipSecurityEngine.extractSafely(ByteArrayInputStream(zipBytes))
            val existing = dao.getSkillsOnce().map { it.toDomain() }
            val items = buildPreviewItemsFromEntries(extracted.entries, existing, "ZIP")
            items to extracted.skippedSuspicious
        }

    suspend fun previewImportFromFolderUri(treeUri: Uri): Pair<List<ImportPreviewItem>, List<String>> =
        withContext(Dispatchers.IO) {
            val extracted = ZipSecurityEngine.readDocumentTreeSafely(context, treeUri)
            val existing = dao.getSkillsOnce().map { it.toDomain() }
            val items = buildPreviewItemsFromEntries(extracted.entries, existing, "مجلد محلي")
            items to extracted.skippedSuspicious
        }

    private fun buildPreviewItemsFromEntries(
        entries: List<Pair<String, ByteArray>>,
        existingSkills: List<Skill>,
        sourceRoot: String
    ): List<ImportPreviewItem> {
        // Ignore docs / workflows / app build files when scanning a repository archive
        val ignoredPrefixes = listOf("docs/", ".github/workflows/", "app/src/", "gradle/")
        val manifestEntry = entries.firstOrNull { it.first.equals("library.manifest.json", true) || it.first.endsWith("/library.manifest.json", true) }
        val manifestRootPrefix = manifestEntry?.first?.substringBefore("library.manifest.json", "") ?: ""

        val skillEntriesFromManifest = mutableSetOf<String>()
        val manifestCategoryHints = mutableMapOf<String, String>()
        if (manifestEntry != null) {
            runCatching {
                val obj = JSONObject(String(manifestEntry.second, Charsets.UTF_8))
                val arr = obj.optJSONArray("skills") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val s = arr.getJSONObject(i)
                    val p = (manifestRootPrefix + s.optString("path").trim('/')).trim('/')
                    if (p.contains("skills/")) {
                        skillEntriesFromManifest.add(p)
                        manifestCategoryHints[p] = s.optString("category")
                    }
                }
            }
        }

        val skillMdEntries = entries.filter { (path, _) ->
            val clean = path.trim('/')
            val isSkillMd = clean.equals("SKILL.md", true) || clean.endsWith("/SKILL.md", true)
            if (!isSkillMd) return@filter false
            val dir = if (clean.equals("SKILL.md", true)) "" else clean.substringBeforeLast('/')
            if (skillEntriesFromManifest.isNotEmpty()) {
                dir in skillEntriesFromManifest
            } else {
                ignoredPrefixes.none { clean.startsWith(it, true) } &&
                    !clean.contains("AGENT_GUIDE", true) &&
                    !clean.contains("CONTRIBUTING", true)
            }
        }

        if (skillMdEntries.isEmpty()) {
            // Preserve unknown files instead of dropping silently
            return listOf(
                ImportPreviewItem(
                    tempId = UUID.randomUUID().toString(),
                    name = SafePath.slugify(sourceRoot),
                    displayTitle = sourceRoot,
                    description = "لم يُعثر على ملف SKILL.md قياسي — يمكن استيراده كحزمة غير مصنفة أو تحويله.",
                    categoryHint = "",
                    rawMarkdown = "",
                    files = entries,
                    sourcePath = sourceRoot,
                    status = ImportItemStatus.UNSUPPORTED,
                    errorMessage = "تنسيق غير معروف: لا يوجد ملف SKILL.md",
                    unsupportedFiles = entries.map { it.first }
                )
            )
        }

        return skillMdEntries.map { (mdPath, mdBytes) ->
            val dir = if (mdPath.equals("SKILL.md", true)) "" else mdPath.substringBeforeLast('/')
            val prefix = if (dir.isEmpty()) "" else "$dir/"
            val mdText = String(mdBytes, Charsets.UTF_8)
            val parsed = SkillFrontmatterParser.parse(mdText)
            val extra = entries.filter { (p, _) ->
                if (prefix.isEmpty()) !p.contains('/') && !p.equals("SKILL.md", true)
                else p.startsWith(prefix) && !p.equals(mdPath, true)
            }.map { (p, b) -> p.removePrefix(prefix) to b }

            val skillJsonBytes = extra.firstOrNull { it.first.equals("skill.json", true) }?.second
            val incomingId = skillJsonBytes?.let {
                runCatching { JSONObject(String(it, Charsets.UTF_8)).optString("id") }.getOrNull()
            }
            val categoryHint = manifestCategoryHints[dir].orEmpty().ifBlank {
                skillJsonBytes?.let {
                    runCatching { JSONObject(String(it, Charsets.UTF_8)).optString("category") }.getOrNull().orEmpty()
                }.orEmpty()
            }.ifBlank {
                val parts = dir.split('/')
                if (parts.size >= 3 && parts[parts.size - 3] == "skills") parts[parts.size - 2] else ""
            }

            val folderName = dir.substringAfterLast('/', "").ifBlank { "imported-skill" }
            val safeName = parsed.name.ifBlank { SafePath.slugify(folderName) }
            val bundleHash = ThreeWaySyncEngine.computeBundleHash(
                mdText,
                extra.filter { !it.first.equals("skill.json", true) }
            )
            val dedup = DeduplicationEngine.match(incomingId, safeName, bundleHash, dir.ifBlank { null }, existingSkills)

            ImportPreviewItem(
                tempId = UUID.randomUUID().toString(),
                name = safeName,
                displayTitle = parsed.metadata["title"]?.ifBlank { safeName } ?: safeName,
                description = parsed.description,
                categoryHint = categoryHint,
                rawMarkdown = mdText,
                files = extra,
                sourcePath = dir,
                status = dedup.status,
                matchedSkillId = dedup.matchedSkill?.id,
                errorMessage = parsed.parseError,
                selected = dedup.status != ImportItemStatus.IDENTICAL_EXISTING
            )
        }
    }

    suspend fun commitImport(
        items: List<ImportPreviewItem>,
        strategy: ImportConflictStrategy,
        targetCategoryId: String?,
        sourceLabel: String
    ): ImportJob = withContext(Dispatchers.IO) {
        val selected = items.filter { it.selected }
        var newCount = 0
        var existingCount = 0
        var updateCount = 0
        var conflictCount = 0
        var ignoredCount = 0
        var unsupportedCount = 0

        if (strategy == ImportConflictStrategy.REPLACE_LIBRARY) {
            // Mandatory atomic backup BEFORE replacing library
            val backupBytes = exportFullLibraryZipBytes()
            backupManager.saveBackupZip("before_replace", backupBytes)
            // Clear existing local skill files & DB inside transaction after preparing
            val oldSkills = dao.getSkillsOnce()
            oldSkills.forEach { fileStore.deleteSkillFolder(it.id) }
            dao.clearAllSkills()
        }

        val allCategories = dao.getCategoriesOnce().map { it.toDomain() }

        for (item in selected) {
            if (item.status == ImportItemStatus.UNSUPPORTED) {
                unsupportedCount++
                val fallbackId = UUID.randomUUID().toString()
                val rawMd = SkillFrontmatterParser.serialize(
                    name = SafePath.slugify(item.name),
                    description = "Imported unparsed package from ${item.sourcePath}. Review attached files.",
                    body = "# Purpose\nImported package without standard SKILL.md.\n"
                )
                item.files.forEach { (rel, bytes) ->
                    runCatching { fileStore.writeFile(fallbackId, rel, bytes) }
                }
                val skill = Skill(
                    id = fallbackId,
                    name = SafePath.slugify(item.name),
                    displayTitle = item.displayTitle,
                    description = "Imported unparsed package from ${item.sourcePath}.",
                    categoryId = targetCategoryId,
                    rawMarkdown = rawMd
                )
                saveSkill(skill, createVersionSnapshot = true, changeSummary = "استيراد كحزمة غير مصنفة")
                newCount++
                continue
            }

            val resolvedCategoryId = targetCategoryId ?: allCategories.firstOrNull {
                it.name.contains(item.categoryHint, true) || it.id.contains(item.categoryHint, true)
            }?.id

            when (item.status) {
                ImportItemStatus.IDENTICAL_EXISTING -> {
                    if (strategy == ImportConflictStrategy.REPLACE_LIBRARY) {
                        importSingleSkill(item, UUID.randomUUID().toString(), resolvedCategoryId, null)
                        newCount++
                    } else {
                        existingCount++
                        ignoredCount++
                    }
                }
                ImportItemStatus.NEW -> {
                    importSingleSkill(item, UUID.randomUUID().toString(), resolvedCategoryId, null)
                    newCount++
                }
                ImportItemStatus.UPDATE_AVAILABLE -> {
                    when (strategy) {
                        ImportConflictStrategy.ADD_ONLY -> ignoredCount++
                        ImportConflictStrategy.ADD_AND_UPDATE, ImportConflictStrategy.REPLACE_LIBRARY -> {
                            importSingleSkill(item, item.matchedSkillId ?: UUID.randomUUID().toString(), resolvedCategoryId, null)
                            updateCount++
                        }
                        ImportConflictStrategy.KEEP_AS_COPY -> {
                            importSingleSkill(
                                item.copy(name = SafePath.slugify("${item.name}-copy"), displayTitle = "${item.displayTitle} (نسخة)"),
                                UUID.randomUUID().toString(),
                                resolvedCategoryId,
                                item.matchedSkillId
                            )
                            newCount++
                        }
                    }
                }
                ImportItemStatus.CONFLICT_LOCAL_MODIFIED -> {
                    when (strategy) {
                        ImportConflictStrategy.ADD_ONLY -> {
                            conflictCount++
                            ignoredCount++
                        }
                        ImportConflictStrategy.ADD_AND_UPDATE, ImportConflictStrategy.REPLACE_LIBRARY -> {
                            importSingleSkill(item, item.matchedSkillId ?: UUID.randomUUID().toString(), resolvedCategoryId, null)
                            updateCount++
                        }
                        ImportConflictStrategy.KEEP_AS_COPY -> {
                            importSingleSkill(
                                item.copy(name = SafePath.slugify("${item.name}-alt"), displayTitle = "${item.displayTitle} (فرع بديل)"),
                                UUID.randomUUID().toString(),
                                resolvedCategoryId,
                                item.matchedSkillId
                            )
                            newCount++
                            conflictCount++
                        }
                    }
                }
                ImportItemStatus.UNSUPPORTED -> Unit
            }
        }

        val job = ImportJob(
            id = UUID.randomUUID().toString(),
            sourceLabel = sourceLabel,
            newCount = newCount,
            existingCount = existingCount,
            updateCount = updateCount,
            conflictCount = conflictCount,
            ignoredCount = ignoredCount,
            unsupportedCount = unsupportedCount
        )
        logAction(
            repoName = sourceLabel,
            skillName = "$newCount جديد / $updateCount محدّث",
            affectedFiles = "${selected.size} حزمة",
            operation = "IMPORT (${strategy.name})",
            status = "SUCCEEDED",
            details = "تعارضات: $conflictCount | متجاهل: $ignoredCount"
        )
        job
    }

    private suspend fun importSingleSkill(
        item: ImportPreviewItem,
        skillId: String,
        categoryId: String?,
        parentId: String?
    ) {
        val existing = dao.getSkillById(skillId)?.toDomain()
        val base = existing ?: Skill(
            id = skillId,
            name = SafePath.slugify(item.name),
            displayTitle = item.displayTitle,
            description = item.description,
            categoryId = categoryId,
            parentSkillId = parentId,
            rawMarkdown = item.rawMarkdown
        )
        val parsedSkill = SkillMarkdownCodec.parseIntoSkill(item.rawMarkdown, base).copy(
            id = skillId,
            name = SafePath.slugify(item.name),
            categoryId = categoryId ?: base.categoryId,
            parentSkillId = parentId,
            remotePath = item.sourcePath.takeIf { it.isNotBlank() } ?: base.remotePath
        )
        item.files.forEach { (rel, bytes) ->
            runCatching { fileStore.writeFile(skillId, rel, bytes) }
        }
        saveSkill(parsedSkill, createVersionSnapshot = true, changeSummary = "استيراد من ${item.sourcePath.ifBlank { "مصدر خارجي" }}")
    }

    // ---- Export ----
    suspend fun exportSkillZipBytes(skillId: String): Pair<String, ByteArray> = withContext(Dispatchers.IO) {
        val skill = dao.getSkillById(skillId)?.toDomain()
            ?: throw IllegalArgumentException("المهارة غير موجودة.")
        val files = fileStore.listAllFiles(skillId)
        val prefixed = files.map { (rel, bytes) -> "${skill.name}/$rel" to bytes }
        "${skill.name}.zip" to ZipSecurityEngine.packToZipBytes(prefixed)
    }

    suspend fun exportMultipleSkillsZipBytes(skillIds: List<String>): ByteArray = withContext(Dispatchers.IO) {
        val entries = mutableListOf<Pair<String, ByteArray>>()
        for (id in skillIds) {
            val skill = dao.getSkillById(id)?.toDomain() ?: continue
            fileStore.listAllFiles(id).forEach { (rel, bytes) ->
                entries.add("${skill.name}/$rel" to bytes)
            }
        }
        ZipSecurityEngine.packToZipBytes(entries)
    }

    suspend fun exportFullLibraryZipBytes(): ByteArray = withContext(Dispatchers.IO) {
        val cats = dao.getCategoriesOnce().map { it.toDomain() }
        val allSkills = dao.getSkillsOnce().map { it.toDomain() }
        val entries = mutableListOf<Pair<String, ByteArray>>()

        val catsJson = JSONArray().apply {
            cats.forEach { c ->
                put(JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("parentId", c.parentId ?: JSONObject.NULL)
                    put("description", c.description)
                    put("sortOrder", c.sortOrder)
                })
            }
        }
        entries.add("categories.json" to catsJson.toString(2).toByteArray(Charsets.UTF_8))

        val manifestSkills = JSONArray()
        for (skill in allSkills) {
            val catSlug = SafePath.slugify(cats.firstOrNull { it.id == skill.categoryId }?.id?.removePrefix("cat-") ?: "general")
            val skillPath = "skills/$catSlug/${skill.name}"
            fileStore.listAllFiles(skill.id).forEach { (rel, bytes) ->
                entries.add("$skillPath/$rel" to bytes)
            }
            manifestSkills.put(JSONObject().apply {
                put("id", skill.id)
                put("name", skill.name)
                put("category", catSlug)
                put("path", skillPath)
                put("entryFile", "SKILL.md")
                put("version", skill.version)
                put("sha256", skill.contentHash)
            })
        }

        val manifest = JSONObject().apply {
            put("schemaVersion", 1)
            put("libraryId", "r-sillk-main")
            put("name", "R-Sillk")
            put("libraryVersion", "1.0.0")
            put("updatedAt", TimeUtils.formatIsoUtc(System.currentTimeMillis()))
            put("categories", JSONArray(cats.map { it.name }))
            put("skills", manifestSkills)
        }
        entries.add("library.manifest.json" to manifest.toString(2).toByteArray(Charsets.UTF_8))
        ZipSecurityEngine.packToZipBytes(entries)
    }

    suspend fun writeExportToFolder(treeUri: Uri, skillIds: List<String>): ExportJob = withContext(Dispatchers.IO) {
        val entries = mutableListOf<Pair<String, ByteArray>>()
        for (id in skillIds) {
            val skill = dao.getSkillById(id)?.toDomain() ?: continue
            fileStore.listAllFiles(id).forEach { (rel, bytes) ->
                entries.add("${skill.name}/$rel" to bytes)
            }
        }
        val written = ZipSecurityEngine.writeEntriesToDocumentTree(context, treeUri, entries)
        ExportJob(
            id = UUID.randomUUID().toString(),
            format = "FOLDER",
            targetLabel = "مجلد SAF",
            skillCount = skillIds.size,
            fileCount = written,
            sizeBytes = entries.sumOf { it.second.size.toLong() }
        )
    }

    // ---- GitHub Repositories & Security ----
    suspend fun saveRepository(repo: GitHubRepository, newToken: String? = null) = withContext(Dispatchers.IO) {
        if (!newToken.isNullOrBlank()) {
            tokenStore.saveToken(repo.id, newToken.trim())
        }
        val updated = repo.copy(hasToken = tokenStore.hasToken(repo.id))
        dao.upsertRepository(updated.toEntity())
    }

    suspend fun removeRepositoryToken(repoId: String) = withContext(Dispatchers.IO) {
        tokenStore.deleteToken(repoId)
        val repo = dao.getRepositoryById(repoId)?.toDomain() ?: return@withContext
        dao.upsertRepository(repo.copy(hasToken = false).toEntity())
    }

    suspend fun deleteRepository(repoId: String) = withContext(Dispatchers.IO) {
        if (repoId == "repo-library-primary" || repoId == "repo-app-updates") return@withContext
        tokenStore.deleteToken(repoId)
        dao.deleteRepositoryById(repoId)
    }

    suspend fun testRepositoryConnection(repo: GitHubRepository): ConnectionTestResult =
        withContext(Dispatchers.IO) {
            val token = tokenStore.getToken(repo.id)
            val result = gitHubService.testConnection(repo, token)
            val updated = repo.copy(
                lastCheckedAt = System.currentTimeMillis(),
                lastSyncMessage = result.message,
                branch = if (result.ok && repo.branch.isBlank()) result.defaultBranch else repo.branch,
                hasToken = tokenStore.hasToken(repo.id)
            )
            dao.upsertRepository(updated.toEntity())
            result
        }

    suspend fun discoverRemoteSkills(repo: GitHubRepository): DiscoveryResult = withContext(Dispatchers.IO) {
        val token = tokenStore.getToken(repo.id)
        val result = gitHubService.discoverSkills(repo, token)
        dao.upsertRepository(
            repo.copy(
                lastCheckedAt = System.currentTimeMillis(),
                lastCommitSha = result.commitSha,
                lastSyncMessage = "تم اكتشاف ${result.skillDirectories.size} مهارة",
                hasToken = tokenStore.hasToken(repo.id)
            ).toEntity()
        )
        result
    }

    suspend fun buildPullPreview(repo: GitHubRepository, discovery: DiscoveryResult): List<ImportPreviewItem> =
        withContext(Dispatchers.IO) {
            val token = tokenStore.getToken(repo.id)
            val existing = dao.getSkillsOnce().map { it.toDomain() }
            val result = mutableListOf<ImportPreviewItem>()
            for (dir in discovery.skillDirectories) {
                runCatching {
                    val bundle = gitHubService.pullSkillBundle(repo, token, discovery, dir)
                    val parsed = SkillFrontmatterParser.parse(bundle.skillMarkdown)
                    val folderName = dir.substringAfterLast('/', repo.repoName)
                    val safeName = parsed.name.ifBlank { SafePath.slugify(folderName) }
                    val bundleHash = ThreeWaySyncEngine.computeBundleHash(
                        bundle.skillMarkdown,
                        bundle.extraFiles.filter { !it.first.equals("skill.json", true) }
                    )
                    val dedup = DeduplicationEngine.match(null, safeName, bundleHash, bundle.remotePath, existing)
                    ImportPreviewItem(
                        tempId = UUID.randomUUID().toString(),
                        name = safeName,
                        displayTitle = parsed.metadata["title"]?.ifBlank { safeName } ?: safeName,
                        description = parsed.description,
                        categoryHint = bundle.categoryHint,
                        rawMarkdown = bundle.skillMarkdown,
                        files = bundle.extraFiles,
                        sourcePath = bundle.remotePath,
                        status = dedup.status,
                        matchedSkillId = dedup.matchedSkill?.id,
                        errorMessage = parsed.parseError,
                        selected = dedup.status != ImportItemStatus.IDENTICAL_EXISTING
                    )
                }.onFailure { err ->
                    result.add(
                        ImportPreviewItem(
                            tempId = UUID.randomUUID().toString(),
                            name = SafePath.slugify(dir),
                            displayTitle = dir,
                            description = "",
                            categoryHint = "",
                            rawMarkdown = "",
                            files = emptyList(),
                            sourcePath = dir,
                            status = ImportItemStatus.UNSUPPORTED,
                            errorMessage = SecretScanner.redact(err.message ?: "خطأ في القراءة"),
                            selected = false
                        )
                    )
                }.onSuccess { result.add(it) }
            }
            result
        }

    suspend fun commitPullFromGitHub(
        repo: GitHubRepository,
        items: List<ImportPreviewItem>,
        strategy: ImportConflictStrategy,
        targetCategoryId: String?,
        commitSha: String
    ): ImportJob = withContext(Dispatchers.IO) {
        val job = commitImport(items, strategy, targetCategoryId, repo.displayName)
        // Update sync metadata on pulled skills & detect 3-way conflicts
        val now = System.currentTimeMillis()
        for (item in items.filter { it.selected && it.status != ImportItemStatus.UNSUPPORTED }) {
            val all = dao.getSkillsOnce().map { it.toDomain() }
            val saved = all.firstOrNull { it.name == item.name || it.id == item.matchedSkillId } ?: continue
            val bundleHash = ThreeWaySyncEngine.computeBundleHash(
                item.rawMarkdown,
                item.files.filter { !it.first.equals("skill.json", true) }
            )
            if (item.status == ImportItemStatus.CONFLICT_LOCAL_MODIFIED && strategy == ImportConflictStrategy.ADD_ONLY) {
                dao.upsertConflict(
                    SyncConflict(
                        id = UUID.randomUUID().toString(),
                        skillId = saved.id,
                        skillName = saved.name,
                        repoId = repo.id,
                        remotePath = item.sourcePath,
                        baseHash = saved.baseHash,
                        localHash = saved.localHash,
                        remoteHash = bundleHash,
                        localMarkdown = saved.rawMarkdown,
                        remoteMarkdown = item.rawMarkdown
                    ).toEntity()
                )
                dao.upsertSkill(saved.copy(syncStatus = SyncStatus.CONFLICT, remoteHash = bundleHash).toEntity())
            } else {
                dao.upsertSkill(
                    saved.copy(
                        sourceRepoId = repo.id,
                        remotePath = item.sourcePath,
                        remoteBranch = repo.branch,
                        lastSyncedCommit = commitSha,
                        baseHash = bundleHash,
                        remoteHash = bundleHash,
                        lastSyncedAt = now,
                        syncStatus = SyncStatus.SYNCED
                    ).toEntity()
                )
                dao.upsertMapping(
                    RepositoryMapping(
                        id = "${saved.id}::${repo.id}",
                        skillId = saved.id,
                        repoId = repo.id,
                        remotePath = item.sourcePath,
                        branch = repo.branch,
                        lastSyncedCommit = commitSha,
                        baseHash = bundleHash,
                        remoteHash = bundleHash,
                        lastSyncedAt = now
                    ).toEntity()
                )
            }
        }
        job
    }

    suspend fun pushSkillsToRepo(
        repo: GitHubRepository,
        skillIds: List<String>,
        mode: PushMode,
        singleFilePath: String = "SKILL.md"
    ): AtomicPushResult = withContext(Dispatchers.IO) {
        if (repo.role == RepositoryRole.APP_RELEASE_ONLY) {
            throw IllegalStateException("ممنوع دفع المهارات إلى مستودع التطبيق R-sillk-apk.")
        }
        val token = tokenStore.getToken(repo.id)
        val basePath = repo.pushPath.trim('/').ifBlank { "skills" }
        val filesToWrite = mutableListOf<Pair<String, ByteArray>>()
        val skillNames = mutableListOf<String>()

        for (id in skillIds) {
            val skill = dao.getSkillById(id)?.toDomain() ?: continue
            skillNames.add(skill.name)
            val diskFiles = fileStore.listAllFiles(skill.id)
            when (mode) {
                PushMode.UNPACKED_FOLDER -> {
                    diskFiles.forEach { (rel, bytes) ->
                        filesToWrite.add("$basePath/${skill.name}/$rel" to bytes)
                    }
                }
                PushMode.ZIP_ARCHIVE -> {
                    val zipBytes = ZipSecurityEngine.packToZipBytes(diskFiles.map { (rel, b) -> "${skill.name}/$rel" to b })
                    filesToWrite.add("$basePath/${skill.name}.zip" to zipBytes)
                }
                PushMode.SINGLE_FILE -> {
                    val match = diskFiles.firstOrNull { it.first.equals(singleFilePath, true) }
                        ?: ("SKILL.md" to skill.rawMarkdown.toByteArray(Charsets.UTF_8))
                    filesToWrite.add("$basePath/${skill.name}/${match.first}" to match.second)
                }
            }
        }
        if (filesToWrite.isEmpty()) throw IllegalStateException("لا توجد ملفات للدفع.")

        val commitMsg = "R-Sillk sync: update ${skillNames.joinToString(", ")}"
        val res = runCatching {
            gitHubService.pushFilesAtomically(repo, token, filesToWrite, commitMsg)
        }.onFailure { err ->
            // Enqueue retryable offline op
            dao.upsertSyncOperation(
                SyncOperation(
                    id = UUID.randomUUID().toString(),
                    repoId = repo.id,
                    skillId = skillIds.firstOrNull(),
                    operationType = "PUSH",
                    pushMode = mode.name,
                    targetPath = basePath,
                    status = "QUEUED",
                    errorMessage = SecretScanner.redact(err.message ?: "خطأ شبكة")
                ).toEntity()
            )
            logAction(
                repoName = "${repo.owner}/${repo.repoName}",
                skillName = skillNames.joinToString(", "),
                affectedFiles = "${filesToWrite.size} ملف",
                operation = "PUSH (${mode.name})",
                status = "QUEUED_OFFLINE",
                details = SecretScanner.redact(err.message ?: "")
            )
        }.getOrThrow()

        val now = System.currentTimeMillis()
        for (id in skillIds) {
            val skill = dao.getSkillById(id)?.toDomain() ?: continue
            val targetRemotePath = "$basePath/${skill.name}"
            dao.upsertSkill(
                skill.copy(
                    sourceRepoId = skill.sourceRepoId ?: repo.id,
                    remotePath = skill.remotePath ?: targetRemotePath,
                    remoteBranch = repo.branch,
                    lastSyncedCommit = res.commitSha,
                    baseHash = skill.localHash,
                    remoteHash = skill.localHash,
                    lastSyncedAt = now,
                    syncStatus = SyncStatus.SYNCED
                ).toEntity()
            )
            dao.upsertMapping(
                RepositoryMapping(
                    id = "${skill.id}::${repo.id}",
                    skillId = skill.id,
                    repoId = repo.id,
                    remotePath = targetRemotePath,
                    branch = repo.branch,
                    lastSyncedCommit = res.commitSha,
                    baseHash = skill.localHash,
                    remoteHash = skill.localHash,
                    lastSyncedAt = now
                ).toEntity()
            )
        }
        dao.upsertRepository(
            repo.copy(
                lastCheckedAt = now,
                lastCommitSha = res.commitSha,
                lastSyncMessage = "تم دفع ${skillNames.size} مهارة بنجاح (${res.commitSha.take(7)})",
                hasToken = tokenStore.hasToken(repo.id)
            ).toEntity()
        )
        logAction(
            repoName = "${repo.owner}/${repo.repoName}",
            skillName = skillNames.joinToString(", "),
            affectedFiles = "${res.uploadedPaths.size} ملف",
            operation = "PUSH (${mode.name})",
            status = "SUCCEEDED",
            commitSha = res.commitSha
        )
        res
    }

    suspend fun resolveConflict(conflictId: String, useRemote: Boolean) = withContext(Dispatchers.IO) {
        val conflict = dao.getConflictById(conflictId)?.toDomain() ?: return@withContext
        val skill = dao.getSkillById(conflict.skillId)?.toDomain() ?: return@withContext
        val chosenMd = if (useRemote) conflict.remoteMarkdown else conflict.localMarkdown
        val updated = SkillMarkdownCodec.parseIntoSkill(chosenMd, skill).copy(
            baseHash = if (useRemote) conflict.remoteHash else skill.baseHash,
            remoteHash = conflict.remoteHash,
            syncStatus = if (useRemote) SyncStatus.SYNCED else SyncStatus.LOCAL_MODIFIED
        )
        saveSkill(updated, createVersionSnapshot = true, changeSummary = if (useRemote) "حل تعارض: اعتماد النسخة البعيدة" else "حل تعارض: الاحتفاظ بالمحلية")
        dao.markConflictResolved(conflictId, if (useRemote) "KEEP_REMOTE" else "KEEP_LOCAL")
    }

    // ---- App Updates (R-sillk-apk ONLY) ----
    suspend fun checkAppUpdate(): AppRelease? = withContext(Dispatchers.IO) {
        val appRepo = dao.getRepositoryById("repo-app-updates")?.toDomain()
            ?: return@withContext null
        if (appRepo.owner.isBlank()) {
            throw IllegalStateException("اضبط اسم المالك لمستودع التطبيق R-sillk-apk في الإعدادات أولاً.")
        }
        val token = tokenStore.getToken(appRepo.id)
        val release = gitHubService.checkLatestAppRelease(appRepo, token)
        preferences.setLastUpdateCheck(System.currentTimeMillis(), release?.versionName.orEmpty())
        release
    }

    suspend fun logAction(
        repoName: String,
        skillName: String,
        affectedFiles: String,
        operation: String,
        status: String,
        commitSha: String? = null,
        details: String = ""
    ) = withContext(Dispatchers.IO) {
        dao.insertLog(
            SyncLogEntry(
                id = UUID.randomUUID().toString(),
                timestamp = System.currentTimeMillis(),
                repoName = SecretScanner.redact(repoName),
                skillName = skillName,
                affectedFiles = affectedFiles,
                operation = operation,
                status = status,
                commitSha = commitSha,
                details = SecretScanner.redact(details)
            ).toEntity()
        )
    }

    suspend fun clearLogs() = withContext(Dispatchers.IO) { dao.clearLogs() }

    private fun buildSkillJson(skill: Skill): String {
        val obj = JSONObject().apply {
            put("schemaVersion", 1)
            put("id", skill.id)
            put("name", skill.name)
            put("category", skill.categoryId ?: "")
            put("tags", JSONArray(skill.tags))
            put("version", skill.version)
            put("language", skill.language)
            put("createdAt", TimeUtils.formatIsoUtc(skill.createdAt))
            put("updatedAt", TimeUtils.formatIsoUtc(skill.updatedAt))
            put("entryFile", "SKILL.md")
            put("source", skill.sourceRepoId ?: "local")
        }
        return obj.toString(2)
    }

    suspend fun createManualBackup(): File = withContext(Dispatchers.IO) {
        backupManager.saveBackupZip("manual", exportFullLibraryZipBytes())
    }
}
