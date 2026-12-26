package com.example.domain.model

enum class SyncStatus {
    SYNCED,
    LOCAL_MODIFIED,
    REMOTE_MODIFIED,
    PENDING_NETWORK,
    SYNCING,
    CONFLICT,
    FAILED,
    LOCAL_ONLY
}

enum class RepositoryRole {
    LIBRARY_PRIMARY,
    LIBRARY_EXTERNAL,
    APP_RELEASE_ONLY
}

enum class ImportConflictStrategy {
    ADD_ONLY,
    ADD_AND_UPDATE,
    REPLACE_LIBRARY,
    KEEP_AS_COPY
}

enum class PushMode {
    UNPACKED_FOLDER,
    ZIP_ARCHIVE,
    SINGLE_FILE
}

enum class IssueSeverity {
    ERROR,
    WARNING,
    RECOMMENDATION
}

data class OperationalStep(
    val id: String,
    val name: String = "",
    val task: String = "",
    val implementationDetails: String = "",
    val requiredInputs: String = "",
    val expectedOutput: String = "",
    val transitionCondition: String = "",
    val stopConditions: String = "",
    val potentialErrors: String = "",
    val conditionalBranch: String = ""
)

data class ToolSpecification(
    val id: String,
    val name: String = "",
    val purpose: String = "",
    val inputs: String = "",
    val expectedOutput: String = "",
    val hasSideEffects: Boolean = false,
    val requiresUserApproval: Boolean = false,
    val onFailure: String = "",
    val retryable: Boolean = true,
    val alternatives: String = "",
    val isAvailableByDefault: Boolean = true
)

data class SkillExample(
    val id: String,
    val request: String = "",
    val correctExecution: String = "",
    val correctResult: String = "",
    val incorrectResult: String = "",
    val explanation: String = ""
)

data class SkillStructuredContent(
    // Section 1: Identity extras (name, description, license, compatibility, author, version live on Skill too)
    val displayTitle: String = "",
    val subCategory: String = "",
    val keywords: List<String> = emptyList(),
    // Section 2: When to use
    val useCases: String = "",
    val triggerPhrases: String = "",
    val activationConditions: String = "",
    val doNotUseWhen: String = "",
    val relatedSkills: String = "",
    val prerequisites: String = "",
    // Section 3: Purpose & Knowledge
    val mainGoal: String = "",
    val desiredOutcomes: String = "",
    val knowledgeDomain: String = "",
    val allowedAssumptions: String = "",
    val mustVerifyInfo: String = "",
    val approvedSources: String = "",
    val mustNotInvent: String = "",
    // Section 4: Operational Instructions
    val steps: List<OperationalStep> = emptyList(),
    // Section 5: Tools & Permissions
    val tools: List<ToolSpecification> = emptyList(),
    // Section 6: Inputs & Outputs
    val inputRequirements: String = "",
    val acceptedFormats: String = "",
    val requiredData: String = "",
    val optionalData: String = "",
    val defaultValues: String = "",
    val missingInputHandling: String = "",
    val outputType: String = "",
    val outputFormat: String = "",
    val outputStructure: String = "",
    val outputFileNames: String = "",
    val outputLanguage: String = "",
    val outputCompletenessCriteria: String = "",
    // Section 7: Quality Control & Verification
    val successCriteria: String = "",
    val requiredTests: String = "",
    val howToVerify: String = "",
    val mustNotIgnore: String = "",
    val completionConditions: String = "",
    val onTestFailure: String = "",
    // Section 8: Constraints & Safety
    val prohibitedActions: String = "",
    val permissionLimits: String = "",
    val sensitiveDataRules: String = "",
    val privacyRules: String = "",
    val priorityInstructions: String = "",
    val approvalRequiredActions: String = "",
    val untrustedContentHandling: String = "",
    // Section 9: Examples
    val examples: List<SkillExample> = emptyList(),
    // Preserved unknown or custom Markdown sections (key = heading line, value = raw body)
    val unknownSections: List<Pair<String, String>> = emptyList(),
    // Preserved extra YAML frontmatter keys
    val extraFrontmatter: Map<String, String> = emptyMap()
)

data class Skill(
    val id: String,
    val name: String,
    val displayTitle: String,
    val description: String,
    val categoryId: String?,
    val subCategory: String = "",
    val tags: List<String> = emptyList(),
    val language: String = "ar",
    val version: String = "1.0.0",
    val author: String = "R-Sillk",
    val license: String = "",
    val compatibility: String = "",
    val allowedTools: String = "",
    val rawMarkdown: String = "",
    val structuredContent: SkillStructuredContent = SkillStructuredContent(),
    val isFavorite: Boolean = false,
    val fileCount: Int = 1,
    val contentHash: String = "",
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
    val sourceRepoId: String? = null,
    val remotePath: String? = null,
    val remoteBranch: String? = null,
    val lastSyncedCommit: String? = null,
    val baseHash: String? = null,
    val localHash: String = "",
    val remoteHash: String? = null,
    val lastSyncedAt: Long? = null,
    val parentSkillId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class SkillFile(
    val id: String,
    val skillId: String,
    val relativePath: String,
    val isDirectory: Boolean = false,
    val sizeBytes: Long = 0L,
    val mimeType: String = "text/plain",
    val sha256: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

data class Category(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val description: String = "",
    val sortOrder: Int = 0,
    val iconKey: String = "folder",
    val createdAt: Long = System.currentTimeMillis()
)

data class SkillVersion(
    val id: String,
    val skillId: String,
    val version: String,
    val contentHash: String,
    val rawMarkdown: String,
    val changeSummary: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class LibraryManifestEntry(
    val id: String,
    val name: String,
    val category: String = "",
    val path: String,
    val entryFile: String = "SKILL.md",
    val version: String = "1.0.0",
    val sha256: String = ""
)

data class LibraryManifest(
    val schemaVersion: Int = 1,
    val libraryId: String = "r-sillk-main",
    val name: String = "R-Sillk",
    val libraryVersion: String = "1.0.0",
    val updatedAt: String = "",
    val categories: List<String> = emptyList(),
    val skills: List<LibraryManifestEntry> = emptyList()
)

data class GitHubRepository(
    val id: String,
    val displayName: String,
    val owner: String,
    val repoName: String,
    val url: String,
    val branch: String = "main",
    val skillsPath: String = "skills",
    val pushPath: String = "skills",
    val unknownFoldersPolicy: String = "IGNORE",
    val role: RepositoryRole = RepositoryRole.LIBRARY_EXTERNAL,
    val hasToken: Boolean = false,
    val lastCheckedAt: Long? = null,
    val lastCommitSha: String? = null,
    val lastSyncMessage: String = ""
)

data class RepositoryMapping(
    val id: String,
    val skillId: String,
    val repoId: String,
    val remotePath: String,
    val branch: String,
    val lastSyncedCommit: String? = null,
    val baseHash: String? = null,
    val remoteHash: String? = null,
    val lastSyncedAt: Long? = null
)

data class SyncOperation(
    val id: String,
    val repoId: String,
    val skillId: String?,
    val operationType: String, // PULL, PUSH, SYNC_LIBRARY, PUSH_MULTI
    val pushMode: String = PushMode.UNPACKED_FOLDER.name,
    val targetPath: String = "",
    val status: String = "QUEUED", // QUEUED, RUNNING, SUCCEEDED, FAILED, CANCELLED
    val retryCount: Int = 0,
    val errorMessage: String? = null,
    val commitSha: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class SyncConflict(
    val id: String,
    val skillId: String,
    val skillName: String,
    val repoId: String,
    val remotePath: String,
    val baseHash: String?,
    val localHash: String,
    val remoteHash: String,
    val localMarkdown: String,
    val remoteMarkdown: String,
    val baseMarkdown: String? = null,
    val resolved: Boolean = false,
    val resolution: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class SyncLogEntry(
    val id: String,
    val timestamp: Long = System.currentTimeMillis(),
    val repoName: String,
    val skillName: String,
    val affectedFiles: String,
    val operation: String,
    val status: String,
    val commitSha: String? = null,
    val details: String = ""
)

data class ImportPreviewItem(
    val tempId: String,
    val name: String,
    val displayTitle: String,
    val description: String,
    val categoryHint: String,
    val rawMarkdown: String,
    val files: List<Pair<String, ByteArray>>,
    val sourcePath: String,
    val status: ImportItemStatus,
    val matchedSkillId: String? = null,
    val errorMessage: String? = null,
    val selected: Boolean = true,
    val unsupportedFiles: List<String> = emptyList()
)

enum class ImportItemStatus {
    NEW,
    IDENTICAL_EXISTING,
    UPDATE_AVAILABLE,
    CONFLICT_LOCAL_MODIFIED,
    UNSUPPORTED
}

data class ImportJob(
    val id: String = "",
    val sourceLabel: String = "",
    val newCount: Int = 0,
    val existingCount: Int = 0,
    val updateCount: Int = 0,
    val conflictCount: Int = 0,
    val ignoredCount: Int = 0,
    val unsupportedCount: Int = 0,
    val timestamp: Long = System.currentTimeMillis()
)

data class ExportJob(
    val id: String = "",
    val format: String = "ZIP",
    val targetLabel: String = "",
    val skillCount: Int = 0,
    val fileCount: Int = 0,
    val sizeBytes: Long = 0L,
    val timestamp: Long = System.currentTimeMillis()
)

data class AppRelease(
    val versionCode: Int,
    val versionName: String,
    val releaseTag: String,
    val apkAsset: String,
    val downloadUrl: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String = "",
    val releaseNotes: String = "",
    val publishedAt: String = ""
)

data class QualityIssue(
    val id: String,
    val severity: IssueSeverity,
    val title: String,
    val description: String,
    val sectionIndex: Int, // 0..9 in Visual Builder, or -1 for Markdown/Files
    val locationLabel: String
)

data class SkillQualityReport(
    val overallScore: Int,
    val formatScore: Int,
    val clarityScore: Int,
    val executabilityScore: Int,
    val referencesScore: Int,
    val portabilityScore: Int,
    val verificationScore: Int,
    val issues: List<QualityIssue>
)
