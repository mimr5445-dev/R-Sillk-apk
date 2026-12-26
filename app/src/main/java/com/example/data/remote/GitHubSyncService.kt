package com.example.data.remote

import android.util.Base64
import com.example.core.common.SafePath
import com.example.core.common.SecretScanner
import com.example.core.network.GitHubApi
import com.example.core.network.GitHubClientFactory
import com.example.domain.model.AppRelease
import com.example.domain.model.GitHubRepository
import com.example.domain.model.LibraryManifest
import com.example.domain.model.LibraryManifestEntry
import com.example.domain.model.RepositoryRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class TreeBlobEntry(
    val path: String,
    val sha: String,
    val size: Long
)

data class DiscoveryResult(
    val commitSha: String,
    val manifest: LibraryManifest?,
    val candidateRoots: List<String>,
    val skillDirectories: List<String>,
    val allEntries: List<TreeBlobEntry>,
    val wasTruncatedFallbackUsed: Boolean
)

data class ConnectionTestResult(
    val ok: Boolean,
    val message: String,
    val defaultBranch: String = "main",
    val isPrivate: Boolean = false
)

data class PulledSkillBundle(
    val remotePath: String,
    val categoryHint: String,
    val skillMarkdown: String,
    val extraFiles: List<Pair<String, ByteArray>>,
    val commitSha: String
)

data class AtomicPushResult(
    val commitSha: String,
    val uploadedPaths: List<String>
)

/**
 * Full real GitHub integration supporting:
 * - Strict separation between R-sillk (skills library) and R-sillk-apk (app updates only)
 * - Truncated Git tree fallback via incremental subtree fetching
 * - library.manifest.json parsing & skills/-only isolation
 * - Atomic multi-file commits via Git Trees, Blobs, Commits, and Refs
 */
class GitHubSyncService(
    private val api: GitHubApi = GitHubClientFactory.api
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val knownSkillRoots = listOf(
        "skills",
        ".agent/skills",
        ".agents/skills",
        ".claude/skills",
        ".github/skills"
    )
    private val ignoredPrefixes = listOf(
        "docs/",
        ".github/workflows/",
        "app/src/",
        "gradle/"
    )

    suspend fun testConnection(repo: GitHubRepository, token: String?): ConnectionTestResult =
        withContext(Dispatchers.IO) {
            val auth = GitHubClientFactory.bearerOrNull(token)
            runCatching {
                val res = api.getRepository(auth, repo.owner.trim(), repo.repoName.trim())
                if (!res.isSuccessful) {
                    val safeMsg = when (res.code()) {
                        401 -> "رمز الوصول غير صالح أو منتهي الصلاحية (401)."
                        403 -> "تم رفض الوصول أو تم تجاوز حد الطلبات (403)."
                        404 -> "المستودع غير موجود أو يتطلب صلاحية قراءة (404)."
                        else -> "تعذر الاتصال بـ GitHub (HTTP ${res.code()})."
                    }
                    return@runCatching ConnectionTestResult(false, safeMsg)
                }
                val json = JSONObject(res.body()?.string().orEmpty())
                ConnectionTestResult(
                    ok = true,
                    message = "تم الاتصال بنجاح بالمستودع ${json.optString("full_name")}",
                    defaultBranch = json.optString("default_branch", "main"),
                    isPrivate = json.optBoolean("private", false)
                )
            }.getOrElse { e ->
                ConnectionTestResult(false, SecretScanner.redact(e.message ?: "فشل الاتصال بالشبكة."))
            }
        }

    suspend fun discoverSkills(
        repo: GitHubRepository,
        token: String?
    ): DiscoveryResult = withContext(Dispatchers.IO) {
        if (repo.role == RepositoryRole.APP_RELEASE_ONLY) {
            throw IllegalStateException("ممنوع استخدام مستودع التطبيق (${repo.repoName}) لاستيراد المهارات.")
        }
        val auth = GitHubClientFactory.bearerOrNull(token)
        val owner = repo.owner.trim()
        val name = repo.repoName.trim()
        val branch = repo.branch.trim().ifBlank { "main" }

        val refRes = api.getRef(auth, owner, name, branch)
        if (!refRes.isSuccessful) {
            throw IllegalStateException("تعذر قراءة الفرع $branch (HTTP ${refRes.code()}).")
        }
        val commitSha = JSONObject(refRes.body()?.string().orEmpty())
            .getJSONObject("object").getString("sha")

        val commitRes = api.getCommit(auth, owner, name, commitSha)
        if (!commitRes.isSuccessful) {
            throw IllegalStateException("تعذر قراءة بيانات Commit (HTTP ${commitRes.code()}).")
        }
        val rootTreeSha = JSONObject(commitRes.body()?.string().orEmpty())
            .getJSONObject("tree").getString("sha")

        // First try recursive tree
        val treeRes = api.getTree(auth, owner, name, rootTreeSha, recursive = "1")
        if (!treeRes.isSuccessful) {
            throw IllegalStateException("تعذر قراءة شجرة المستودع (HTTP ${treeRes.code()}).")
        }
        val treeJson = JSONObject(treeRes.body()?.string().orEmpty())
        val truncated = treeJson.optBoolean("truncated", false)
        val entries = mutableListOf<TreeBlobEntry>()

        if (!truncated) {
            val arr = treeJson.optJSONArray("tree") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                if (item.optString("type") == "blob") {
                    entries.add(
                        TreeBlobEntry(
                            path = item.getString("path"),
                            sha = item.getString("sha"),
                            size = item.optLong("size", 0L)
                        )
                    )
                }
            }
        } else {
            // Incremental non-truncated subtree walk
            walkTreeRecursively(auth, owner, name, rootTreeSha, "", 0, entries)
        }

        // Check for library.manifest.json
        val manifestEntry = entries.firstOrNull { it.path.equals("library.manifest.json", ignoreCase = true) }
        val manifest = manifestEntry?.let { entry ->
            runCatching {
                val bytes = fetchBlobBytes(auth, owner, name, entry.sha)
                parseLibraryManifest(String(bytes, Charsets.UTF_8))
            }.getOrNull()
        }

        val skillDirs = if (manifest != null && manifest.skills.isNotEmpty()) {
            // Strictly trust manifest skills inside skills/ only (exclude docs/guides/app files)
            manifest.skills.mapNotNull { entry ->
                val clean = SafePath.sanitizeRelativePath(entry.path) ?: return@mapNotNull null
                if (clean.startsWith("skills/") || clean == "skills") clean else null
            }.distinct()
        } else {
            entries.asSequence()
                .filter { it.path.endsWith("/SKILL.md", ignoreCase = true) || it.path.equals("SKILL.md", ignoreCase = true) }
                .filter { entry -> ignoredPrefixes.none { entry.path.startsWith(it, ignoreCase = true) } }
                .filter { entry ->
                    // Never treat repository root AGENT_GUIDE / README etc. as skill
                    !entry.path.contains("AGENT_GUIDE", ignoreCase = true) &&
                        !entry.path.contains("CONTRIBUTING", ignoreCase = true)
                }
                .map { entry ->
                    if (entry.path.equals("SKILL.md", ignoreCase = true)) ""
                    else entry.path.substringBeforeLast('/')
                }
                .distinct()
                .sorted()
                .toList()
        }

        val candidateRoots = mutableSetOf<String>()
        knownSkillRoots.forEach { root ->
            if (entries.any { it.path.startsWith("$root/") }) candidateRoots.add(root)
        }
        skillDirs.forEach { dir ->
            val matchedKnown = knownSkillRoots.firstOrNull { dir == it || dir.startsWith("$it/") }
            if (matchedKnown != null) {
                candidateRoots.add(matchedKnown)
            } else if (dir.contains('/')) {
                candidateRoots.add(dir.substringBeforeLast('/'))
            }
        }

        DiscoveryResult(
            commitSha = commitSha,
            manifest = manifest,
            candidateRoots = candidateRoots.toList().sorted(),
            skillDirectories = skillDirs,
            allEntries = entries,
            wasTruncatedFallbackUsed = truncated
        )
    }

    suspend fun pullSkillBundle(
        repo: GitHubRepository,
        token: String?,
        discovery: DiscoveryResult,
        skillDir: String
    ): PulledSkillBundle = withContext(Dispatchers.IO) {
        if (repo.role == RepositoryRole.APP_RELEASE_ONLY) {
            throw IllegalStateException("ممنوع استيراد المهارات من مستودع التطبيق.")
        }
        val auth = GitHubClientFactory.bearerOrNull(token)
        val owner = repo.owner.trim()
        val name = repo.repoName.trim()
        val prefix = if (skillDir.isBlank()) "" else "${skillDir.trim('/')}/"

        val matching = discovery.allEntries.filter { entry ->
            if (prefix.isEmpty()) !entry.path.contains('/') else entry.path.startsWith(prefix)
        }
        val skillMdEntry = matching.firstOrNull { entry ->
            val rel = entry.path.removePrefix(prefix)
            rel.equals("SKILL.md", ignoreCase = true)
        } ?: throw IllegalStateException("لم يُعثر على ملف SKILL.md داخل $skillDir")

        val skillMdBytes = fetchBlobBytes(auth, owner, name, skillMdEntry.sha)
        val extraFiles = mutableListOf<Pair<String, ByteArray>>()
        for (entry in matching) {
            val rel = entry.path.removePrefix(prefix)
            if (rel.equals("SKILL.md", ignoreCase = true)) continue
            val clean = SafePath.sanitizeRelativePath(rel) ?: continue
            // Safety cap per file
            if (entry.size > 10L * 1024L * 1024L) continue
            val bytes = fetchBlobBytes(auth, owner, name, entry.sha)
            extraFiles.add(clean to bytes)
        }

        val categoryHint = discovery.manifest?.skills
            ?.firstOrNull { it.path.trim('/') == skillDir.trim('/') }
            ?.category.orEmpty()
            .ifBlank {
                val parts = skillDir.trim('/').split('/')
                if (parts.size >= 3 && parts[0] == "skills") parts[1] else ""
            }

        PulledSkillBundle(
            remotePath = skillDir.trim('/'),
            categoryHint = categoryHint,
            skillMarkdown = String(skillMdBytes, Charsets.UTF_8),
            extraFiles = extraFiles,
            commitSha = discovery.commitSha
        )
    }

    /**
     * Pushes a list of (repoRelativePath -> bytes) in ONE atomic Git commit using Git Database APIs.
     */
    suspend fun pushFilesAtomically(
        repo: GitHubRepository,
        token: String?,
        filesToWrite: List<Pair<String, ByteArray>>,
        commitMessage: String,
        expectedParentCommit: String? = null
    ): AtomicPushResult = withContext(Dispatchers.IO) {
        if (repo.role == RepositoryRole.APP_RELEASE_ONLY) {
            throw IllegalStateException("ممنوع دفع المهارات إلى مستودع التطبيق (${repo.repoName}).")
        }
        val auth = GitHubClientFactory.bearerOrNull(token)
            ?: throw IllegalStateException("يتطلب الدفع إلى GitHub رمز وصول (Fine-grained PAT) بصلاحية Contents: Read and write.")
        val owner = repo.owner.trim()
        val name = repo.repoName.trim()
        val branch = repo.branch.trim().ifBlank { "main" }

        val refRes = api.getRef(auth, owner, name, branch)
        if (!refRes.isSuccessful) {
            throw IllegalStateException("تعذر قراءة فرع الوجهة $branch (HTTP ${refRes.code()}).")
        }
        val headCommitSha = JSONObject(refRes.body()?.string().orEmpty())
            .getJSONObject("object").getString("sha")

        if (expectedParentCommit != null && expectedParentCommit != headCommitSha) {
            throw IllegalStateException("تم تحديث الفرع البعيد بـ Commit جديد (${headCommitSha.take(7)}). نفّذ السحب والمقارنة أولاً لتفادي التعارض.")
        }

        val headCommitRes = api.getCommit(auth, owner, name, headCommitSha)
        if (!headCommitRes.isSuccessful) {
            throw IllegalStateException("تعذر قراءة شجرة Commit الحالي (HTTP ${headCommitRes.code()}).")
        }
        val baseTreeSha = JSONObject(headCommitRes.body()?.string().orEmpty())
            .getJSONObject("tree").getString("sha")

        // Create blobs
        val treeItems = JSONArray()
        val uploaded = mutableListOf<String>()
        for ((rawPath, bytes) in filesToWrite) {
            val clean = SafePath.sanitizeRelativePath(rawPath)
                ?: throw SecurityException("مسار غير آمن مرفوض قبل الدفع: $rawPath")
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val blobPayload = JSONObject().apply {
                put("content", b64)
                put("encoding", "base64")
            }
            val blobRes = api.createBlob(auth, owner, name, blobPayload.toString().toRequestBody(jsonMedia))
            if (!blobRes.isSuccessful) {
                throw IllegalStateException("فشل رفع الملف $clean (HTTP ${blobRes.code()}).")
            }
            val blobSha = JSONObject(blobRes.body()?.string().orEmpty()).getString("sha")
            treeItems.put(
                JSONObject().apply {
                    put("path", clean)
                    put("mode", "100644")
                    put("type", "blob")
                    put("sha", blobSha)
                }
            )
            uploaded.add(clean)
        }

        // Create tree
        val treePayload = JSONObject().apply {
            put("base_tree", baseTreeSha)
            put("tree", treeItems)
        }
        val newTreeRes = api.createTree(auth, owner, name, treePayload.toString().toRequestBody(jsonMedia))
        if (!newTreeRes.isSuccessful) {
            throw IllegalStateException("فشل بناء شجرة Commit (HTTP ${newTreeRes.code()}).")
        }
        val newTreeSha = JSONObject(newTreeRes.body()?.string().orEmpty()).getString("sha")

        // Create commit
        val commitPayload = JSONObject().apply {
            put("message", commitMessage)
            put("tree", newTreeSha)
            put("parents", JSONArray().put(headCommitSha))
        }
        val newCommitRes = api.createCommit(auth, owner, name, commitPayload.toString().toRequestBody(jsonMedia))
        if (!newCommitRes.isSuccessful) {
            throw IllegalStateException("فشل إنشاء Commit (HTTP ${newCommitRes.code()}).")
        }
        val newCommitSha = JSONObject(newCommitRes.body()?.string().orEmpty()).getString("sha")

        // Update ref
        val refPayload = JSONObject().apply {
            put("sha", newCommitSha)
            put("force", false)
        }
        val patchRes = api.updateRef(auth, owner, name, branch, refPayload.toString().toRequestBody(jsonMedia))
        if (!patchRes.isSuccessful) {
            throw IllegalStateException("فشل تحديث الفرع $branch (HTTP ${patchRes.code()}).")
        }

        AtomicPushResult(commitSha = newCommitSha, uploadedPaths = uploaded)
    }

    /**
     * Checks latest release EXCLUSIVELY on the APP_RELEASE_ONLY repository (R-sillk-apk).
     */
    suspend fun checkLatestAppRelease(
        appRepo: GitHubRepository,
        token: String?
    ): AppRelease? = withContext(Dispatchers.IO) {
        require(appRepo.role == RepositoryRole.APP_RELEASE_ONLY) {
            "فحص تحديثات التطبيق يتم حصراً عبر مستودع R-sillk-apk."
        }
        val auth = GitHubClientFactory.bearerOrNull(token)
        val res = api.getLatestRelease(auth, appRepo.owner.trim(), appRepo.repoName.trim())
        if (!res.isSuccessful) {
            if (res.code() == 404) return@withContext null
            throw IllegalStateException("تعذر فحص الإصدارات (HTTP ${res.code()}).")
        }
        val json = JSONObject(res.body()?.string().orEmpty())
        val tag = json.optString("tag_name")
        val publishedAt = json.optString("published_at")
        val notes = json.optString("body")
        val assets = json.optJSONArray("assets") ?: JSONArray()

        var updateJsonUrl: String? = null
        var apkAssetName = ""
        var apkUrl = ""
        var apkSize = 0L

        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val aName = a.optString("name")
            val dl = a.optString("browser_download_url")
            when {
                aName.equals("app-update.json", ignoreCase = true) -> updateJsonUrl = dl
                aName.endsWith(".apk", ignoreCase = true) && apkUrl.isEmpty() -> {
                    apkAssetName = aName
                    apkUrl = dl
                    apkSize = a.optLong("size", 0L)
                }
            }
        }

        if (updateJsonUrl != null) {
            val metaRes = api.downloadFile(auth, updateJsonUrl)
            if (metaRes.isSuccessful) {
                val meta = JSONObject(metaRes.body()?.string().orEmpty())
                val expectedAsset = meta.optString("apkAsset", apkAssetName)
                // Match URL for exact asset
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").equals(expectedAsset, true)) {
                        apkUrl = a.optString("browser_download_url")
                        apkSize = meta.optLong("sizeBytes", a.optLong("size", apkSize))
                        apkAssetName = expectedAsset
                        break
                    }
                }
                return@withContext AppRelease(
                    versionCode = meta.optInt("versionCode", 0),
                    versionName = meta.optString("versionName", tag.removePrefix("v")),
                    releaseTag = meta.optString("releaseTag", tag),
                    apkAsset = apkAssetName,
                    downloadUrl = apkUrl,
                    sizeBytes = apkSize,
                    sha256 = meta.optString("sha256", ""),
                    releaseNotes = meta.optString("releaseNotes", notes),
                    publishedAt = publishedAt
                )
            }
        }

        if (apkUrl.isEmpty()) return@withContext null
        AppRelease(
            versionCode = 0,
            versionName = tag.removePrefix("v"),
            releaseTag = tag,
            apkAsset = apkAssetName,
            downloadUrl = apkUrl,
            sizeBytes = apkSize,
            sha256 = "",
            releaseNotes = notes,
            publishedAt = publishedAt
        )
    }

    private suspend fun walkTreeRecursively(
        auth: String?,
        owner: String,
        repo: String,
        treeSha: String,
        prefix: String,
        depth: Int,
        out: MutableList<TreeBlobEntry>
    ) {
        if (depth > 8 || out.size > 4000) return
        val res = api.getTree(auth, owner, repo, treeSha, recursive = null)
        if (!res.isSuccessful) return
        val arr = JSONObject(res.body()?.string().orEmpty()).optJSONArray("tree") ?: return
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            val name = item.optString("path")
            val full = if (prefix.isEmpty()) name else "$prefix/$name"
            val type = item.optString("type")
            val sha = item.optString("sha")
            when (type) {
                "blob" -> out.add(TreeBlobEntry(full, sha, item.optLong("size", 0L)))
                "tree" -> {
                    if (ignoredPrefixes.none { full.startsWith(it.trimEnd('/')) }) {
                        walkTreeRecursively(auth, owner, repo, sha, full, depth + 1, out)
                    }
                }
            }
        }
    }

    private suspend fun fetchBlobBytes(auth: String?, owner: String, repo: String, sha: String): ByteArray {
        val res = api.getBlob(auth, owner, repo, sha)
        if (!res.isSuccessful) throw IllegalStateException("تعذر تحميل الملف من GitHub (HTTP ${res.code()}).")
        val json = JSONObject(res.body()?.string().orEmpty())
        val content = json.optString("content").replace("\n", "").replace("\r", "")
        return Base64.decode(content, Base64.DEFAULT)
    }

    private fun parseLibraryManifest(raw: String): LibraryManifest {
        val o = JSONObject(raw)
        val catsArr = o.optJSONArray("categories") ?: JSONArray()
        val cats = List(catsArr.length()) { i ->
            val el = catsArr.get(i)
            if (el is JSONObject) el.optString("name", el.optString("id")) else el.toString()
        }.filter { it.isNotBlank() }

        val skillsArr = o.optJSONArray("skills") ?: JSONArray()
        val skills = List(skillsArr.length()) { i ->
            val s = skillsArr.getJSONObject(i)
            LibraryManifestEntry(
                id = s.optString("id"),
                name = s.optString("name"),
                category = s.optString("category"),
                path = s.optString("path"),
                entryFile = s.optString("entryFile", "SKILL.md"),
                version = s.optString("version", "1.0.0"),
                sha256 = s.optString("sha256")
            )
        }
        return LibraryManifest(
            schemaVersion = o.optInt("schemaVersion", 1),
            libraryId = o.optString("libraryId", "r-sillk-main"),
            name = o.optString("name", "R-Sillk"),
            libraryVersion = o.optString("libraryVersion", "1.0.0"),
            updatedAt = o.optString("updatedAt"),
            categories = cats,
            skills = skills
        )
    }
}
