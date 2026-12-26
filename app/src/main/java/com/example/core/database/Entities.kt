package com.example.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val parentId: String? = null,
    val description: String = "",
    val sortOrder: Int = 0,
    val iconKey: String = "folder",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "skills",
    indices = [
        Index(value = ["name"]),
        Index(value = ["categoryId"]),
        Index(value = ["remotePath"])
    ]
)
data class SkillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val displayTitle: String,
    val description: String,
    val categoryId: String?,
    val subCategory: String = "",
    val tagsJson: String = "[]",
    val language: String = "ar",
    val version: String = "1.0.0",
    val author: String = "R-Sillk",
    val license: String = "",
    val compatibility: String = "",
    val allowedTools: String = "",
    val rawMarkdown: String = "",
    val structuredJson: String = "{}",
    val isFavorite: Boolean = false,
    val fileCount: Int = 1,
    val contentHash: String = "",
    val syncStatus: String = "LOCAL_ONLY",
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

@Entity(
    tableName = "skill_files",
    foreignKeys = [
        ForeignKey(
            entity = SkillEntity::class,
            parentColumns = ["id"],
            childColumns = ["skillId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["skillId"]), Index(value = ["skillId", "relativePath"], unique = true)]
)
data class SkillFileEntity(
    @PrimaryKey val id: String,
    val skillId: String,
    val relativePath: String,
    val isDirectory: Boolean = false,
    val sizeBytes: Long = 0L,
    val mimeType: String = "text/plain",
    val sha256: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "skill_versions",
    foreignKeys = [
        ForeignKey(
            entity = SkillEntity::class,
            parentColumns = ["id"],
            childColumns = ["skillId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["skillId"])]
)
data class SkillVersionEntity(
    @PrimaryKey val id: String,
    val skillId: String,
    val version: String,
    val contentHash: String,
    val rawMarkdown: String,
    val changeSummary: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "github_repositories")
data class GitHubRepositoryEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val owner: String,
    val repoName: String,
    val url: String,
    val branch: String = "main",
    val skillsPath: String = "skills",
    val pushPath: String = "skills",
    val unknownFoldersPolicy: String = "IGNORE",
    val role: String = "LIBRARY_EXTERNAL",
    val hasToken: Boolean = false,
    val lastCheckedAt: Long? = null,
    val lastCommitSha: String? = null,
    val lastSyncMessage: String = ""
)

@Entity(
    tableName = "repository_mappings",
    indices = [Index(value = ["skillId"]), Index(value = ["repoId"]), Index(value = ["skillId", "repoId"], unique = true)]
)
data class RepositoryMappingEntity(
    @PrimaryKey val id: String,
    val skillId: String,
    val repoId: String,
    val remotePath: String,
    val branch: String,
    val lastSyncedCommit: String? = null,
    val baseHash: String? = null,
    val remoteHash: String? = null,
    val lastSyncedAt: Long? = null
)

@Entity(tableName = "sync_operations")
data class SyncOperationEntity(
    @PrimaryKey val id: String,
    val repoId: String,
    val skillId: String?,
    val operationType: String,
    val pushMode: String = "UNPACKED_FOLDER",
    val targetPath: String = "",
    val status: String = "QUEUED",
    val retryCount: Int = 0,
    val errorMessage: String? = null,
    val commitSha: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "sync_conflicts")
data class SyncConflictEntity(
    @PrimaryKey val id: String,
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

@Entity(tableName = "sync_logs")
data class SyncLogEntity(
    @PrimaryKey val id: String,
    val timestamp: Long = System.currentTimeMillis(),
    val repoName: String,
    val skillName: String,
    val affectedFiles: String,
    val operation: String,
    val status: String,
    val commitSha: String? = null,
    val details: String = ""
)
