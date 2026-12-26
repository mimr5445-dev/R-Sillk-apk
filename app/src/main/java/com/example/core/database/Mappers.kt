package com.example.core.database

import com.example.domain.model.Category
import com.example.domain.model.GitHubRepository
import com.example.domain.model.OperationalStep
import com.example.domain.model.RepositoryMapping
import com.example.domain.model.RepositoryRole
import com.example.domain.model.Skill
import com.example.domain.model.SkillExample
import com.example.domain.model.SkillFile
import com.example.domain.model.SkillStructuredContent
import com.example.domain.model.SkillVersion
import com.example.domain.model.SyncConflict
import com.example.domain.model.SyncLogEntry
import com.example.domain.model.SyncOperation
import com.example.domain.model.SyncStatus
import com.example.domain.model.ToolSpecification
import org.json.JSONArray
import org.json.JSONObject

object EntityMappers {

    fun CategoryEntity.toDomain() = Category(id, name, parentId, description, sortOrder, iconKey, createdAt)
    fun Category.toEntity() = CategoryEntity(id, name, parentId, description, sortOrder, iconKey, createdAt)

    fun SkillFileEntity.toDomain() = SkillFile(id, skillId, relativePath, isDirectory, sizeBytes, mimeType, sha256, updatedAt)
    fun SkillFile.toEntity() = SkillFileEntity(id, skillId, relativePath, isDirectory, sizeBytes, mimeType, sha256, updatedAt)

    fun SkillVersionEntity.toDomain() = SkillVersion(id, skillId, version, contentHash, rawMarkdown, changeSummary, createdAt)
    fun SkillVersion.toEntity() = SkillVersionEntity(id, skillId, version, contentHash, rawMarkdown, changeSummary, createdAt)

    fun GitHubRepositoryEntity.toDomain() = GitHubRepository(
        id = id,
        displayName = displayName,
        owner = owner,
        repoName = repoName,
        url = url,
        branch = branch,
        skillsPath = skillsPath,
        pushPath = pushPath,
        unknownFoldersPolicy = unknownFoldersPolicy,
        role = runCatching { RepositoryRole.valueOf(role) }.getOrDefault(RepositoryRole.LIBRARY_EXTERNAL),
        hasToken = hasToken,
        lastCheckedAt = lastCheckedAt,
        lastCommitSha = lastCommitSha,
        lastSyncMessage = lastSyncMessage
    )

    fun GitHubRepository.toEntity() = GitHubRepositoryEntity(
        id = id,
        displayName = displayName,
        owner = owner,
        repoName = repoName,
        url = url,
        branch = branch,
        skillsPath = skillsPath,
        pushPath = pushPath,
        unknownFoldersPolicy = unknownFoldersPolicy,
        role = role.name,
        hasToken = hasToken,
        lastCheckedAt = lastCheckedAt,
        lastCommitSha = lastCommitSha,
        lastSyncMessage = lastSyncMessage
    )

    fun RepositoryMappingEntity.toDomain() = RepositoryMapping(id, skillId, repoId, remotePath, branch, lastSyncedCommit, baseHash, remoteHash, lastSyncedAt)
    fun RepositoryMapping.toEntity() = RepositoryMappingEntity(id, skillId, repoId, remotePath, branch, lastSyncedCommit, baseHash, remoteHash, lastSyncedAt)

    fun SyncOperationEntity.toDomain() = SyncOperation(id, repoId, skillId, operationType, pushMode, targetPath, status, retryCount, errorMessage, commitSha, createdAt, updatedAt)
    fun SyncOperation.toEntity() = SyncOperationEntity(id, repoId, skillId, operationType, pushMode, targetPath, status, retryCount, errorMessage, commitSha, createdAt, updatedAt)

    fun SyncConflictEntity.toDomain() = SyncConflict(id, skillId, skillName, repoId, remotePath, baseHash, localHash, remoteHash, localMarkdown, remoteMarkdown, baseMarkdown, resolved, resolution, createdAt)
    fun SyncConflict.toEntity() = SyncConflictEntity(id, skillId, skillName, repoId, remotePath, baseHash, localHash, remoteHash, localMarkdown, remoteMarkdown, baseMarkdown, resolved, resolution, createdAt)

    fun SyncLogEntity.toDomain() = SyncLogEntry(id, timestamp, repoName, skillName, affectedFiles, operation, status, commitSha, details)
    fun SyncLogEntry.toEntity() = SyncLogEntity(id, timestamp, repoName, skillName, affectedFiles, operation, status, commitSha, details)

    fun SkillEntity.toDomain(): Skill = Skill(
        id = id,
        name = name,
        displayTitle = displayTitle,
        description = description,
        categoryId = categoryId,
        subCategory = subCategory,
        tags = decodeStringList(tagsJson),
        language = language,
        version = version,
        author = author,
        license = license,
        compatibility = compatibility,
        allowedTools = allowedTools,
        rawMarkdown = rawMarkdown,
        structuredContent = decodeStructured(structuredJson),
        isFavorite = isFavorite,
        fileCount = fileCount,
        contentHash = contentHash,
        syncStatus = runCatching { SyncStatus.valueOf(syncStatus) }.getOrDefault(SyncStatus.LOCAL_ONLY),
        sourceRepoId = sourceRepoId,
        remotePath = remotePath,
        remoteBranch = remoteBranch,
        lastSyncedCommit = lastSyncedCommit,
        baseHash = baseHash,
        localHash = localHash,
        remoteHash = remoteHash,
        lastSyncedAt = lastSyncedAt,
        parentSkillId = parentSkillId,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    fun Skill.toEntity(): SkillEntity = SkillEntity(
        id = id,
        name = name,
        displayTitle = displayTitle,
        description = description,
        categoryId = categoryId,
        subCategory = subCategory,
        tagsJson = JSONArray(tags).toString(),
        language = language,
        version = version,
        author = author,
        license = license,
        compatibility = compatibility,
        allowedTools = allowedTools,
        rawMarkdown = rawMarkdown,
        structuredJson = encodeStructured(structuredContent),
        isFavorite = isFavorite,
        fileCount = fileCount,
        contentHash = contentHash,
        syncStatus = syncStatus.name,
        sourceRepoId = sourceRepoId,
        remotePath = remotePath,
        remoteBranch = remoteBranch,
        lastSyncedCommit = lastSyncedCommit,
        baseHash = baseHash,
        localHash = localHash,
        remoteHash = remoteHash,
        lastSyncedAt = lastSyncedAt,
        parentSkillId = parentSkillId,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun decodeStringList(json: String): List<String> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())

    fun encodeStructured(c: SkillStructuredContent): String {
        val o = JSONObject()
        o.put("displayTitle", c.displayTitle)
        o.put("subCategory", c.subCategory)
        o.put("keywords", JSONArray(c.keywords))
        o.put("useCases", c.useCases)
        o.put("triggerPhrases", c.triggerPhrases)
        o.put("activationConditions", c.activationConditions)
        o.put("doNotUseWhen", c.doNotUseWhen)
        o.put("relatedSkills", c.relatedSkills)
        o.put("prerequisites", c.prerequisites)
        o.put("mainGoal", c.mainGoal)
        o.put("desiredOutcomes", c.desiredOutcomes)
        o.put("knowledgeDomain", c.knowledgeDomain)
        o.put("allowedAssumptions", c.allowedAssumptions)
        o.put("mustVerifyInfo", c.mustVerifyInfo)
        o.put("approvedSources", c.approvedSources)
        o.put("mustNotInvent", c.mustNotInvent)
        o.put("steps", JSONArray().apply {
            c.steps.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("task", s.task)
                    put("implementationDetails", s.implementationDetails)
                    put("requiredInputs", s.requiredInputs)
                    put("expectedOutput", s.expectedOutput)
                    put("transitionCondition", s.transitionCondition)
                    put("stopConditions", s.stopConditions)
                    put("potentialErrors", s.potentialErrors)
                    put("conditionalBranch", s.conditionalBranch)
                })
            }
        })
        o.put("tools", JSONArray().apply {
            c.tools.forEach { t ->
                put(JSONObject().apply {
                    put("id", t.id)
                    put("name", t.name)
                    put("purpose", t.purpose)
                    put("inputs", t.inputs)
                    put("expectedOutput", t.expectedOutput)
                    put("hasSideEffects", t.hasSideEffects)
                    put("requiresUserApproval", t.requiresUserApproval)
                    put("onFailure", t.onFailure)
                    put("retryable", t.retryable)
                    put("alternatives", t.alternatives)
                    put("isAvailableByDefault", t.isAvailableByDefault)
                })
            }
        })
        o.put("inputRequirements", c.inputRequirements)
        o.put("acceptedFormats", c.acceptedFormats)
        o.put("requiredData", c.requiredData)
        o.put("optionalData", c.optionalData)
        o.put("defaultValues", c.defaultValues)
        o.put("missingInputHandling", c.missingInputHandling)
        o.put("outputType", c.outputType)
        o.put("outputFormat", c.outputFormat)
        o.put("outputStructure", c.outputStructure)
        o.put("outputFileNames", c.outputFileNames)
        o.put("outputLanguage", c.outputLanguage)
        o.put("outputCompletenessCriteria", c.outputCompletenessCriteria)
        o.put("successCriteria", c.successCriteria)
        o.put("requiredTests", c.requiredTests)
        o.put("howToVerify", c.howToVerify)
        o.put("mustNotIgnore", c.mustNotIgnore)
        o.put("completionConditions", c.completionConditions)
        o.put("onTestFailure", c.onTestFailure)
        o.put("prohibitedActions", c.prohibitedActions)
        o.put("permissionLimits", c.permissionLimits)
        o.put("sensitiveDataRules", c.sensitiveDataRules)
        o.put("privacyRules", c.privacyRules)
        o.put("priorityInstructions", c.priorityInstructions)
        o.put("approvalRequiredActions", c.approvalRequiredActions)
        o.put("untrustedContentHandling", c.untrustedContentHandling)
        o.put("examples", JSONArray().apply {
            c.examples.forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id)
                    put("request", e.request)
                    put("correctExecution", e.correctExecution)
                    put("correctResult", e.correctResult)
                    put("incorrectResult", e.incorrectResult)
                    put("explanation", e.explanation)
                })
            }
        })
        o.put("unknownSections", JSONArray().apply {
            c.unknownSections.forEach { (h, b) ->
                put(JSONObject().apply {
                    put("heading", h)
                    put("body", b)
                })
            }
        })
        o.put("extraFrontmatter", JSONObject().apply {
            c.extraFrontmatter.forEach { (k, v) -> put(k, v) }
        })
        return o.toString()
    }

    fun decodeStructured(json: String): SkillStructuredContent = runCatching {
        val o = JSONObject(json.ifBlank { "{}" })
        val stepsArr = o.optJSONArray("steps") ?: JSONArray()
        val steps = List(stepsArr.length()) { i ->
            val s = stepsArr.getJSONObject(i)
            OperationalStep(
                id = s.optString("id"),
                name = s.optString("name"),
                task = s.optString("task"),
                implementationDetails = s.optString("implementationDetails"),
                requiredInputs = s.optString("requiredInputs"),
                expectedOutput = s.optString("expectedOutput"),
                transitionCondition = s.optString("transitionCondition"),
                stopConditions = s.optString("stopConditions"),
                potentialErrors = s.optString("potentialErrors"),
                conditionalBranch = s.optString("conditionalBranch")
            )
        }
        val toolsArr = o.optJSONArray("tools") ?: JSONArray()
        val tools = List(toolsArr.length()) { i ->
            val t = toolsArr.getJSONObject(i)
            ToolSpecification(
                id = t.optString("id"),
                name = t.optString("name"),
                purpose = t.optString("purpose"),
                inputs = t.optString("inputs"),
                expectedOutput = t.optString("expectedOutput"),
                hasSideEffects = t.optBoolean("hasSideEffects", false),
                requiresUserApproval = t.optBoolean("requiresUserApproval", false),
                onFailure = t.optString("onFailure"),
                retryable = t.optBoolean("retryable", true),
                alternatives = t.optString("alternatives"),
                isAvailableByDefault = t.optBoolean("isAvailableByDefault", true)
            )
        }
        val exArr = o.optJSONArray("examples") ?: JSONArray()
        val examples = List(exArr.length()) { i ->
            val e = exArr.getJSONObject(i)
            SkillExample(
                id = e.optString("id"),
                request = e.optString("request"),
                correctExecution = e.optString("correctExecution"),
                correctResult = e.optString("correctResult"),
                incorrectResult = e.optString("incorrectResult"),
                explanation = e.optString("explanation")
            )
        }
        val unkArr = o.optJSONArray("unknownSections") ?: JSONArray()
        val unknowns = List(unkArr.length()) { i ->
            val u = unkArr.getJSONObject(i)
            u.optString("heading") to u.optString("body")
        }
        val extraObj = o.optJSONObject("extraFrontmatter")
        val extraMap = linkedMapOf<String, String>()
        if (extraObj != null) {
            val keys = extraObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                extraMap[k] = extraObj.optString(k)
            }
        }
        val kwArr = o.optJSONArray("keywords") ?: JSONArray()
        val kw = List(kwArr.length()) { kwArr.optString(it) }.filter { it.isNotBlank() }

        SkillStructuredContent(
            displayTitle = o.optString("displayTitle"),
            subCategory = o.optString("subCategory"),
            keywords = kw,
            useCases = o.optString("useCases"),
            triggerPhrases = o.optString("triggerPhrases"),
            activationConditions = o.optString("activationConditions"),
            doNotUseWhen = o.optString("doNotUseWhen"),
            relatedSkills = o.optString("relatedSkills"),
            prerequisites = o.optString("prerequisites"),
            mainGoal = o.optString("mainGoal"),
            desiredOutcomes = o.optString("desiredOutcomes"),
            knowledgeDomain = o.optString("knowledgeDomain"),
            allowedAssumptions = o.optString("allowedAssumptions"),
            mustVerifyInfo = o.optString("mustVerifyInfo"),
            approvedSources = o.optString("approvedSources"),
            mustNotInvent = o.optString("mustNotInvent"),
            steps = steps,
            tools = tools,
            inputRequirements = o.optString("inputRequirements"),
            acceptedFormats = o.optString("acceptedFormats"),
            requiredData = o.optString("requiredData"),
            optionalData = o.optString("optionalData"),
            defaultValues = o.optString("defaultValues"),
            missingInputHandling = o.optString("missingInputHandling"),
            outputType = o.optString("outputType"),
            outputFormat = o.optString("outputFormat"),
            outputStructure = o.optString("outputStructure"),
            outputFileNames = o.optString("outputFileNames"),
            outputLanguage = o.optString("outputLanguage"),
            outputCompletenessCriteria = o.optString("outputCompletenessCriteria"),
            successCriteria = o.optString("successCriteria"),
            requiredTests = o.optString("requiredTests"),
            howToVerify = o.optString("howToVerify"),
            mustNotIgnore = o.optString("mustNotIgnore"),
            completionConditions = o.optString("completionConditions"),
            onTestFailure = o.optString("onTestFailure"),
            prohibitedActions = o.optString("prohibitedActions"),
            permissionLimits = o.optString("permissionLimits"),
            sensitiveDataRules = o.optString("sensitiveDataRules"),
            privacyRules = o.optString("privacyRules"),
            priorityInstructions = o.optString("priorityInstructions"),
            approvalRequiredActions = o.optString("approvalRequiredActions"),
            untrustedContentHandling = o.optString("untrustedContentHandling"),
            examples = examples,
            unknownSections = unknowns,
            extraFrontmatter = extraMap
        )
    }.getOrDefault(SkillStructuredContent())
}
