package com.example.core.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RSillkDao {

    // Categories
    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    suspend fun getCategoriesOnce(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategoryById(id: String)

    // Skills
    @Query("SELECT * FROM skills ORDER BY updatedAt DESC")
    fun observeSkills(): Flow<List<SkillEntity>>

    @Query("SELECT * FROM skills ORDER BY updatedAt DESC")
    suspend fun getSkillsOnce(): List<SkillEntity>

    @Query("SELECT * FROM skills WHERE id = :id LIMIT 1")
    fun observeSkillById(id: String): Flow<SkillEntity?>

    @Query("SELECT * FROM skills WHERE id = :id LIMIT 1")
    suspend fun getSkillById(id: String): SkillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkill(skill: SkillEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkills(skills: List<SkillEntity>)

    @Query("DELETE FROM skills WHERE id = :id")
    suspend fun deleteSkillById(id: String)

    @Query("DELETE FROM skills")
    suspend fun clearAllSkills()

    @Query("UPDATE skills SET isFavorite = :fav, updatedAt = :now WHERE id = :id")
    suspend fun setFavorite(id: String, fav: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE skills SET categoryId = :newCategoryId WHERE categoryId = :oldCategoryId")
    suspend fun reassignCategory(oldCategoryId: String, newCategoryId: String?)

    // Skill Files
    @Query("SELECT * FROM skill_files WHERE skillId = :skillId ORDER BY isDirectory DESC, relativePath ASC")
    fun observeFilesForSkill(skillId: String): Flow<List<SkillFileEntity>>

    @Query("SELECT * FROM skill_files WHERE skillId = :skillId ORDER BY relativePath ASC")
    suspend fun getFilesForSkillOnce(skillId: String): List<SkillFileEntity>

    @Query("SELECT * FROM skill_files")
    suspend fun getAllFilesOnce(): List<SkillFileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkillFile(file: SkillFileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSkillFiles(files: List<SkillFileEntity>)

    @Query("DELETE FROM skill_files WHERE skillId = :skillId AND relativePath = :relativePath")
    suspend fun deleteSkillFile(skillId: String, relativePath: String)

    @Query("DELETE FROM skill_files WHERE skillId = :skillId")
    suspend fun deleteAllFilesForSkill(skillId: String)

    @Query("UPDATE skills SET fileCount = :count WHERE id = :skillId")
    suspend fun updateFileCount(skillId: String, count: Int)

    // Versions
    @Query("SELECT * FROM skill_versions WHERE skillId = :skillId ORDER BY createdAt DESC")
    fun observeVersionsForSkill(skillId: String): Flow<List<SkillVersionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVersion(version: SkillVersionEntity)

    // Repositories
    @Query("SELECT * FROM github_repositories ORDER BY role ASC, displayName ASC")
    fun observeRepositories(): Flow<List<GitHubRepositoryEntity>>

    @Query("SELECT * FROM github_repositories ORDER BY role ASC, displayName ASC")
    suspend fun getRepositoriesOnce(): List<GitHubRepositoryEntity>

    @Query("SELECT * FROM github_repositories WHERE id = :id LIMIT 1")
    suspend fun getRepositoryById(id: String): GitHubRepositoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRepository(repo: GitHubRepositoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRepositories(repos: List<GitHubRepositoryEntity>)

    @Query("DELETE FROM github_repositories WHERE id = :id")
    suspend fun deleteRepositoryById(id: String)

    // Mappings
    @Query("SELECT * FROM repository_mappings WHERE skillId = :skillId")
    fun observeMappingsForSkill(skillId: String): Flow<List<RepositoryMappingEntity>>

    @Query("SELECT * FROM repository_mappings WHERE repoId = :repoId")
    suspend fun getMappingsForRepo(repoId: String): List<RepositoryMappingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMapping(mapping: RepositoryMappingEntity)

    // Sync Operations
    @Query("SELECT * FROM sync_operations ORDER BY createdAt DESC")
    fun observeSyncOperations(): Flow<List<SyncOperationEntity>>

    @Query("SELECT * FROM sync_operations WHERE status = 'QUEUED' OR status = 'FAILED' ORDER BY createdAt ASC")
    suspend fun getPendingSyncOperations(): List<SyncOperationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncOperation(op: SyncOperationEntity)

    @Update
    suspend fun updateSyncOperation(op: SyncOperationEntity)

    @Delete
    suspend fun deleteSyncOperation(op: SyncOperationEntity)

    // Sync Conflicts
    @Query("SELECT * FROM sync_conflicts ORDER BY resolved ASC, createdAt DESC")
    fun observeConflicts(): Flow<List<SyncConflictEntity>>

    @Query("SELECT * FROM sync_conflicts WHERE id = :id LIMIT 1")
    suspend fun getConflictById(id: String): SyncConflictEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConflict(conflict: SyncConflictEntity)

    @Query("UPDATE sync_conflicts SET resolved = 1, resolution = :resolution WHERE id = :id")
    suspend fun markConflictResolved(id: String, resolution: String)

    // Logs
    @Query("SELECT * FROM sync_logs ORDER BY timestamp DESC LIMIT 250")
    fun observeLogs(): Flow<List<SyncLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: SyncLogEntity)

    @Query("DELETE FROM sync_logs")
    suspend fun clearLogs()

    // Transactional helpers
    @Transaction
    suspend fun saveSkillWithFiles(
        skill: SkillEntity,
        files: List<SkillFileEntity>,
        version: SkillVersionEntity? = null
    ) {
        upsertSkill(skill.copy(fileCount = files.count { !it.isDirectory }.coerceAtLeast(1)))
        deleteAllFilesForSkill(skill.id)
        if (files.isNotEmpty()) {
            upsertSkillFiles(files)
        }
        if (version != null) {
            insertVersion(version)
        }
    }

    @Transaction
    suspend fun replaceEntireLibrary(
        categories: List<CategoryEntity>,
        skillsWithFiles: List<Pair<SkillEntity, List<SkillFileEntity>>>
    ) {
        clearAllSkills()
        if (categories.isNotEmpty()) {
            upsertCategories(categories)
        }
        for ((skill, files) in skillsWithFiles) {
            upsertSkill(skill.copy(fileCount = files.count { !it.isDirectory }.coerceAtLeast(1)))
            if (files.isNotEmpty()) {
                upsertSkillFiles(files)
            }
        }
    }
}
