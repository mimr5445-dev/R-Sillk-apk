package com.example.domain.sync

import com.example.core.common.Hashing
import com.example.domain.model.ImportItemStatus
import com.example.domain.model.Skill
import com.example.domain.model.SyncStatus

object ThreeWaySyncEngine {

    /**
     * Evaluates the sync status using baseHash (last synced), localHash, and remoteHash.
     */
    fun classify(
        baseHash: String?,
        localHash: String,
        remoteHash: String?
    ): SyncStatus {
        if (remoteHash == null) {
            return if (baseHash == null) SyncStatus.LOCAL_ONLY else SyncStatus.LOCAL_MODIFIED
        }
        if (localHash == remoteHash) {
            return SyncStatus.SYNCED
        }
        if (baseHash == null) {
            return SyncStatus.CONFLICT
        }
        val localChanged = localHash != baseHash
        val remoteChanged = remoteHash != baseHash
        return when {
            localChanged && remoteChanged -> SyncStatus.CONFLICT
            localChanged -> SyncStatus.LOCAL_MODIFIED
            remoteChanged -> SyncStatus.REMOTE_MODIFIED
            else -> SyncStatus.SYNCED
        }
    }

    fun computeBundleHash(skillMarkdown: String, extraFiles: List<Pair<String, ByteArray>>): String {
        val sb = StringBuilder()
        sb.append("SKILL.md:").append(Hashing.sha256(skillMarkdown)).append('\n')
        extraFiles.sortedBy { it.first }.forEach { (path, bytes) ->
            sb.append(path).append(':').append(Hashing.sha256(bytes)).append('\n')
        }
        return Hashing.sha256(sb.toString())
    }
}

object DeduplicationEngine {

    data class MatchResult(
        val status: ImportItemStatus,
        val matchedSkill: Skill?
    )

    /**
     * Matches an incoming skill against existing library skills using stable ID, content hash,
     * remote source path, and slug name.
     */
    fun match(
        incomingId: String?,
        incomingName: String,
        incomingHash: String,
        incomingSourcePath: String?,
        existingSkills: List<Skill>
    ): MatchResult {
        val byId = incomingId?.takeIf { it.isNotBlank() }?.let { id ->
            existingSkills.firstOrNull { it.id == id }
        }
        val byPath = if (byId == null && !incomingSourcePath.isNullOrBlank()) {
            existingSkills.firstOrNull { it.remotePath != null && it.remotePath == incomingSourcePath }
        } else null
        val byName = if (byId == null && byPath == null) {
            existingSkills.firstOrNull { it.name.equals(incomingName, ignoreCase = true) }
        } else null

        val match = byId ?: byPath ?: byName ?: return MatchResult(ImportItemStatus.NEW, null)

        val localHash = match.localHash.ifBlank { Hashing.sha256(match.rawMarkdown) }
        if (localHash == incomingHash) {
            return MatchResult(ImportItemStatus.IDENTICAL_EXISTING, match)
        }

        val hasLocalUnsyncedEdits = match.baseHash != null && localHash != match.baseHash
        return if (hasLocalUnsyncedEdits || match.syncStatus == SyncStatus.LOCAL_MODIFIED || match.syncStatus == SyncStatus.LOCAL_ONLY) {
            MatchResult(ImportItemStatus.CONFLICT_LOCAL_MODIFIED, match)
        } else {
            MatchResult(ImportItemStatus.UPDATE_AVAILABLE, match)
        }
    }
}
