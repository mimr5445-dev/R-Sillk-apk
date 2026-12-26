package com.example.core.markdown

import com.example.core.yaml.SkillFrontmatterParser
import com.example.domain.model.OperationalStep
import com.example.domain.model.Skill
import com.example.domain.model.SkillExample
import com.example.domain.model.SkillStructuredContent
import com.example.domain.model.ToolSpecification
import java.util.UUID

/**
 * Bidirectional codec between the structured 10-section Visual Builder model and the
 * canonical SKILL.md format. Unknown or custom Markdown sections are preserved verbatim
 * so switching between Visual Builder and Markdown never destroys user content.
 */
object SkillMarkdownCodec {

    private val sectionHeaderRegex = Regex("^#\\s+(.+?)\\s*$")

    private val whenToUseAliases = setOf("when to use", "متى تستخدم المهارة", "متى تستخدم", "activation")
    private val purposeAliases = setOf("purpose", "purpose & knowledge", "purpose and knowledge", "الهدف", "الهدف والمعرفة")
    private val instructionsAliases = setOf("instructions", "operational instructions", "التعليمات", "التعليمات التشغيلية", "workflow")
    private val toolsAliases = setOf("tools", "tools & permissions", "tools and permissions", "الأدوات", "الأدوات والصلاحيات")
    private val ioAliases = setOf("inputs & outputs", "inputs and outputs", "المدخلات والمخرجات")
    private val qualityAliases = setOf("quality control", "quality control & verification", "verification", "معايير الجودة والتحقق", "الجودة والتحقق")
    private val constraintsAliases = setOf("constraints & safety", "constraints and safety", "safety", "constraints", "القيود والحماية", "القيود")
    private val examplesAliases = setOf("examples", "الأمثلة")

    fun buildMarkdown(skill: Skill): String {
        val c = skill.structuredContent
        val body = buildString {
            // Optional display heading if different from slug
            if (c.displayTitle.isNotBlank()) {
                // Keep structured top-level headings clean and standard
                append("# Purpose\n")
            } else {
                append("# Purpose\n")
            }
            if (c.mainGoal.isNotBlank()) append("${c.mainGoal.trim()}\n")
            appendField(this, "Desired Outcomes", c.desiredOutcomes)
            appendField(this, "Knowledge Domain", c.knowledgeDomain)
            appendField(this, "Allowed Assumptions", c.allowedAssumptions)
            appendField(this, "Must Verify", c.mustVerifyInfo)
            appendField(this, "Approved Sources", c.approvedSources)
            appendField(this, "Must Not Invent", c.mustNotInvent)

            // When to Use
            if (anyNotBlank(c.useCases, c.triggerPhrases, c.activationConditions, c.doNotUseWhen, c.relatedSkills, c.prerequisites)) {
                append("\n# When to Use\n")
                appendField(this, "Use Cases", c.useCases)
                appendField(this, "Trigger Phrases", c.triggerPhrases)
                appendField(this, "Activation Conditions", c.activationConditions)
                appendField(this, "Do Not Use When", c.doNotUseWhen)
                appendField(this, "Related Skills", c.relatedSkills)
                appendField(this, "Prerequisites", c.prerequisites)
            }

            // Operational Instructions
            if (c.steps.isNotEmpty()) {
                append("\n# Instructions\n")
                c.steps.forEachIndexed { idx, step ->
                    val title = step.name.ifBlank { "Step ${idx + 1}" }
                    append("\n## ${idx + 1}. $title\n")
                    appendField(this, "Task", step.task)
                    appendField(this, "Details", step.implementationDetails)
                    appendField(this, "Required Inputs", step.requiredInputs)
                    appendField(this, "Expected Output", step.expectedOutput)
                    appendField(this, "Next Condition", step.transitionCondition)
                    appendField(this, "Conditional Branch", step.conditionalBranch)
                    appendField(this, "Stop Conditions", step.stopConditions)
                    appendField(this, "Potential Errors", step.potentialErrors)
                }
            }

            // Tools & Permissions
            if (c.tools.isNotEmpty()) {
                append("\n# Tools & Permissions\n")
                c.tools.forEach { tool ->
                    val tName = tool.name.ifBlank { "Tool" }
                    append("\n## $tName\n")
                    appendField(this, "Purpose", tool.purpose)
                    appendField(this, "Inputs", tool.inputs)
                    appendField(this, "Expected Output", tool.expectedOutput)
                    append("- **Available by default:** ${if (tool.isAvailableByDefault) "yes" else "no"}\n")
                    append("- **Side effects:** ${if (tool.hasSideEffects) "yes" else "no"}\n")
                    append("- **Requires user approval:** ${if (tool.requiresUserApproval) "yes" else "no"}\n")
                    append("- **Retryable:** ${if (tool.retryable) "yes" else "no"}\n")
                    appendField(this, "On Failure", tool.onFailure)
                    appendField(this, "Alternatives", tool.alternatives)
                }
            }

            // Inputs & Outputs
            if (anyNotBlank(
                    c.inputRequirements, c.acceptedFormats, c.requiredData, c.optionalData,
                    c.defaultValues, c.missingInputHandling, c.outputType, c.outputFormat,
                    c.outputStructure, c.outputFileNames, c.outputLanguage, c.outputCompletenessCriteria
                )
            ) {
                append("\n# Inputs & Outputs\n")
                appendField(this, "Inputs Needed", c.inputRequirements)
                appendField(this, "Accepted Formats", c.acceptedFormats)
                appendField(this, "Required Data", c.requiredData)
                appendField(this, "Optional Data", c.optionalData)
                appendField(this, "Default Values", c.defaultValues)
                appendField(this, "Missing Input Handling", c.missingInputHandling)
                appendField(this, "Output Type", c.outputType)
                appendField(this, "Output Format", c.outputFormat)
                appendField(this, "Output Structure", c.outputStructure)
                appendField(this, "Output Files", c.outputFileNames)
                appendField(this, "Output Language", c.outputLanguage)
                appendField(this, "Completeness Criteria", c.outputCompletenessCriteria)
            }

            // Quality Control
            if (anyNotBlank(c.successCriteria, c.requiredTests, c.howToVerify, c.mustNotIgnore, c.completionConditions, c.onTestFailure)) {
                append("\n# Quality Control\n")
                appendField(this, "Success Criteria", c.successCriteria)
                appendField(this, "Required Tests", c.requiredTests)
                appendField(this, "How to Verify", c.howToVerify)
                appendField(this, "Must Not Ignore", c.mustNotIgnore)
                appendField(this, "Completion Conditions", c.completionConditions)
                appendField(this, "On Test Failure", c.onTestFailure)
            }

            // Constraints & Safety
            if (anyNotBlank(c.prohibitedActions, c.permissionLimits, c.sensitiveDataRules, c.privacyRules, c.priorityInstructions, c.approvalRequiredActions, c.untrustedContentHandling)) {
                append("\n# Constraints & Safety\n")
                appendField(this, "Prohibited Actions", c.prohibitedActions)
                appendField(this, "Permission Limits", c.permissionLimits)
                appendField(this, "Sensitive Data", c.sensitiveDataRules)
                appendField(this, "Privacy Rules", c.privacyRules)
                appendField(this, "Priority Instructions", c.priorityInstructions)
                appendField(this, "Approval Required", c.approvalRequiredActions)
                appendField(this, "Untrusted Content", c.untrustedContentHandling)
            }

            // Examples
            if (c.examples.isNotEmpty()) {
                append("\n# Examples\n")
                c.examples.forEachIndexed { idx, ex ->
                    append("\n## Example ${idx + 1}\n")
                    appendField(this, "Request", ex.request)
                    appendField(this, "Correct Execution", ex.correctExecution)
                    appendField(this, "Correct Result", ex.correctResult)
                    appendField(this, "Incorrect Result", ex.incorrectResult)
                    appendField(this, "Explanation", ex.explanation)
                }
            }

            // Unknown / custom preserved sections
            c.unknownSections.forEach { (heading, sectionBody) ->
                append("\n# ${heading.trim()}\n")
                if (sectionBody.isNotBlank()) {
                    append("${sectionBody.trim()}\n")
                }
            }
        }

        val extraMeta = linkedMapOf<String, String>()
        if (skill.language.isNotBlank()) extraMeta["language"] = skill.language
        if (c.displayTitle.isNotBlank()) extraMeta["title"] = c.displayTitle
        if (c.subCategory.isNotBlank()) extraMeta["subcategory"] = c.subCategory
        if (skill.tags.isNotEmpty()) extraMeta["tags"] = skill.tags.joinToString(", ")

        return SkillFrontmatterParser.serialize(
            name = skill.name,
            description = skill.description,
            license = skill.license,
            compatibility = skill.compatibility,
            allowedTools = skill.allowedTools,
            author = skill.author,
            version = skill.version,
            extraMetadata = extraMeta,
            extraFrontmatter = c.extraFrontmatter,
            body = body
        )
    }

    fun parseIntoSkill(rawMarkdown: String, existingSkill: Skill): Skill {
        val parsed = SkillFrontmatterParser.parse(rawMarkdown)
        val sections = splitTopLevelSections(parsed.body)

        var useCases = ""; var triggerPhrases = ""; var activationConditions = ""
        var doNotUseWhen = ""; var relatedSkills = ""; var prerequisites = ""
        var mainGoal = ""; var desiredOutcomes = ""; var knowledgeDomain = ""
        var allowedAssumptions = ""; var mustVerifyInfo = ""; var approvedSources = ""; var mustNotInvent = ""
        val steps = mutableListOf<OperationalStep>()
        val tools = mutableListOf<ToolSpecification>()
        var inputRequirements = ""; var acceptedFormats = ""; var requiredData = ""; var optionalData = ""
        var defaultValues = ""; var missingInputHandling = ""; var outputType = ""; var outputFormat = ""
        var outputStructure = ""; var outputFileNames = ""; var outputLanguage = ""; var outputCompletenessCriteria = ""
        var successCriteria = ""; var requiredTests = ""; var howToVerify = ""
        var mustNotIgnore = ""; var completionConditions = ""; var onTestFailure = ""
        var prohibitedActions = ""; var permissionLimits = ""; var sensitiveDataRules = ""
        var privacyRules = ""; var priorityInstructions = ""; var approvalRequiredActions = ""; var untrustedContentHandling = ""
        val examples = mutableListOf<SkillExample>()
        val unknownSections = mutableListOf<Pair<String, String>>()

        for ((heading, body) in sections) {
            val key = heading.trim().lowercase()
            when {
                key in purposeAliases -> {
                    val fields = extractFieldsAndPreamble(body)
                    mainGoal = fields.preamble.ifBlank { fields.map["Goal"].orEmpty() }
                    desiredOutcomes = fields.map["Desired Outcomes"].orEmpty()
                    knowledgeDomain = fields.map["Knowledge Domain"].orEmpty()
                    allowedAssumptions = fields.map["Allowed Assumptions"].orEmpty()
                    mustVerifyInfo = fields.map["Must Verify"].orEmpty()
                    approvedSources = fields.map["Approved Sources"].orEmpty()
                    mustNotInvent = fields.map["Must Not Invent"].orEmpty()
                }
                key in whenToUseAliases -> {
                    val fields = extractFieldsAndPreamble(body)
                    useCases = fields.map["Use Cases"] ?: fields.preamble
                    triggerPhrases = fields.map["Trigger Phrases"].orEmpty()
                    activationConditions = fields.map["Activation Conditions"].orEmpty()
                    doNotUseWhen = fields.map["Do Not Use When"].orEmpty()
                    relatedSkills = fields.map["Related Skills"].orEmpty()
                    prerequisites = fields.map["Prerequisites"].orEmpty()
                }
                key in instructionsAliases -> {
                    val subSections = splitSubSections(body)
                    if (subSections.isNotEmpty()) {
                        subSections.forEach { (subHeading, subBody) ->
                            val cleanTitle = subHeading.replace(Regex("^\\d+\\.\\s*"), "").trim()
                            val fields = extractFieldsAndPreamble(subBody)
                            steps.add(
                                OperationalStep(
                                    id = UUID.randomUUID().toString(),
                                    name = cleanTitle,
                                    task = fields.map["Task"] ?: fields.preamble,
                                    implementationDetails = fields.map["Details"].orEmpty(),
                                    requiredInputs = fields.map["Required Inputs"].orEmpty(),
                                    expectedOutput = fields.map["Expected Output"].orEmpty(),
                                    transitionCondition = fields.map["Next Condition"].orEmpty(),
                                    conditionalBranch = fields.map["Conditional Branch"].orEmpty(),
                                    stopConditions = fields.map["Stop Conditions"].orEmpty(),
                                    potentialErrors = fields.map["Potential Errors"].orEmpty()
                                )
                            )
                        }
                    } else {
                        val numberedLines = body.lines().filter { Regex("^\\d+\\.\\s+").containsMatchIn(it.trim()) }
                        if (numberedLines.isNotEmpty()) {
                            numberedLines.forEachIndexed { idx, line ->
                                val text = line.trim().replace(Regex("^\\d+\\.\\s+"), "")
                                steps.add(
                                    OperationalStep(
                                        id = UUID.randomUUID().toString(),
                                        name = "Step ${idx + 1}",
                                        task = text
                                    )
                                )
                            }
                        } else if (body.isNotBlank()) {
                            steps.add(
                                OperationalStep(
                                    id = UUID.randomUUID().toString(),
                                    name = "Instructions",
                                    task = body.trim()
                                )
                            )
                        }
                    }
                }
                key in toolsAliases -> {
                    val subSections = splitSubSections(body)
                    subSections.forEach { (subHeading, subBody) ->
                        val fields = extractFieldsAndPreamble(subBody)
                        tools.add(
                            ToolSpecification(
                                id = UUID.randomUUID().toString(),
                                name = subHeading.trim(),
                                purpose = fields.map["Purpose"] ?: fields.preamble,
                                inputs = fields.map["Inputs"].orEmpty(),
                                expectedOutput = fields.map["Expected Output"].orEmpty(),
                                isAvailableByDefault = (fields.map["Available by default"] ?: "yes").equals("yes", true),
                                hasSideEffects = (fields.map["Side effects"] ?: "no").equals("yes", true),
                                requiresUserApproval = (fields.map["Requires user approval"] ?: "no").equals("yes", true),
                                retryable = (fields.map["Retryable"] ?: "yes").equals("yes", true),
                                onFailure = fields.map["On Failure"].orEmpty(),
                                alternatives = fields.map["Alternatives"].orEmpty()
                            )
                        )
                    }
                    if (subSections.isEmpty() && body.isNotBlank()) {
                        unknownSections.add(heading to body.trim())
                    }
                }
                key in ioAliases -> {
                    val fields = extractFieldsAndPreamble(body)
                    inputRequirements = fields.map["Inputs Needed"] ?: fields.preamble
                    acceptedFormats = fields.map["Accepted Formats"].orEmpty()
                    requiredData = fields.map["Required Data"].orEmpty()
                    optionalData = fields.map["Optional Data"].orEmpty()
                    defaultValues = fields.map["Default Values"].orEmpty()
                    missingInputHandling = fields.map["Missing Input Handling"].orEmpty()
                    outputType = fields.map["Output Type"].orEmpty()
                    outputFormat = fields.map["Output Format"].orEmpty()
                    outputStructure = fields.map["Output Structure"].orEmpty()
                    outputFileNames = fields.map["Output Files"].orEmpty()
                    outputLanguage = fields.map["Output Language"].orEmpty()
                    outputCompletenessCriteria = fields.map["Completeness Criteria"].orEmpty()
                }
                key in qualityAliases -> {
                    val fields = extractFieldsAndPreamble(body)
                    successCriteria = fields.map["Success Criteria"] ?: fields.preamble
                    requiredTests = fields.map["Required Tests"].orEmpty()
                    howToVerify = fields.map["How to Verify"].orEmpty()
                    mustNotIgnore = fields.map["Must Not Ignore"].orEmpty()
                    completionConditions = fields.map["Completion Conditions"].orEmpty()
                    onTestFailure = fields.map["On Test Failure"].orEmpty()
                }
                key in constraintsAliases -> {
                    val fields = extractFieldsAndPreamble(body)
                    prohibitedActions = fields.map["Prohibited Actions"] ?: fields.preamble
                    permissionLimits = fields.map["Permission Limits"].orEmpty()
                    sensitiveDataRules = fields.map["Sensitive Data"].orEmpty()
                    privacyRules = fields.map["Privacy Rules"].orEmpty()
                    priorityInstructions = fields.map["Priority Instructions"].orEmpty()
                    approvalRequiredActions = fields.map["Approval Required"].orEmpty()
                    untrustedContentHandling = fields.map["Untrusted Content"].orEmpty()
                }
                key in examplesAliases -> {
                    val subSections = splitSubSections(body)
                    subSections.forEach { (_, subBody) ->
                        val fields = extractFieldsAndPreamble(subBody)
                        examples.add(
                            SkillExample(
                                id = UUID.randomUUID().toString(),
                                request = fields.map["Request"] ?: fields.preamble,
                                correctExecution = fields.map["Correct Execution"].orEmpty(),
                                correctResult = fields.map["Correct Result"].orEmpty(),
                                incorrectResult = fields.map["Incorrect Result"].orEmpty(),
                                explanation = fields.map["Explanation"].orEmpty()
                            )
                        )
                    }
                    if (subSections.isEmpty() && body.isNotBlank()) {
                        unknownSections.add(heading to body.trim())
                    }
                }
                else -> unknownSections.add(heading to body.trim())
            }
        }

        val parsedTags = parsed.metadata["tags"]
            ?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?: existingSkill.tags

        val updatedStructured = existingSkill.structuredContent.copy(
            displayTitle = parsed.metadata["title"]?.takeIf { it.isNotBlank() } ?: existingSkill.displayTitle,
            subCategory = parsed.metadata["subcategory"] ?: existingSkill.subCategory,
            keywords = parsedTags,
            useCases = useCases,
            triggerPhrases = triggerPhrases,
            activationConditions = activationConditions,
            doNotUseWhen = doNotUseWhen,
            relatedSkills = relatedSkills,
            prerequisites = prerequisites,
            mainGoal = mainGoal,
            desiredOutcomes = desiredOutcomes,
            knowledgeDomain = knowledgeDomain,
            allowedAssumptions = allowedAssumptions,
            mustVerifyInfo = mustVerifyInfo,
            approvedSources = approvedSources,
            mustNotInvent = mustNotInvent,
            steps = steps,
            tools = tools,
            inputRequirements = inputRequirements,
            acceptedFormats = acceptedFormats,
            requiredData = requiredData,
            optionalData = optionalData,
            defaultValues = defaultValues,
            missingInputHandling = missingInputHandling,
            outputType = outputType,
            outputFormat = outputFormat,
            outputStructure = outputStructure,
            outputFileNames = outputFileNames,
            outputLanguage = outputLanguage,
            outputCompletenessCriteria = outputCompletenessCriteria,
            successCriteria = successCriteria,
            requiredTests = requiredTests,
            howToVerify = howToVerify,
            mustNotIgnore = mustNotIgnore,
            completionConditions = completionConditions,
            onTestFailure = onTestFailure,
            prohibitedActions = prohibitedActions,
            permissionLimits = permissionLimits,
            sensitiveDataRules = sensitiveDataRules,
            privacyRules = privacyRules,
            priorityInstructions = priorityInstructions,
            approvalRequiredActions = approvalRequiredActions,
            untrustedContentHandling = untrustedContentHandling,
            examples = examples,
            unknownSections = unknownSections,
            extraFrontmatter = parsed.extraFrontmatter
        )

        return existingSkill.copy(
            name = parsed.name.ifBlank { existingSkill.name },
            displayTitle = updatedStructured.displayTitle.ifBlank { parsed.name.ifBlank { existingSkill.displayTitle } },
            description = parsed.description.ifBlank { existingSkill.description },
            license = parsed.license,
            compatibility = parsed.compatibility,
            allowedTools = parsed.allowedTools,
            author = parsed.author.ifBlank { existingSkill.author },
            version = parsed.version.ifBlank { existingSkill.version },
            language = parsed.metadata["language"]?.ifBlank { existingSkill.language } ?: existingSkill.language,
            subCategory = updatedStructured.subCategory,
            tags = parsedTags,
            rawMarkdown = rawMarkdown,
            structuredContent = updatedStructured,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun appendField(sb: StringBuilder, label: String, value: String) {
        if (value.isNotBlank()) {
            sb.append("- **$label:** ${value.trim()}\n")
        }
    }

    private fun anyNotBlank(vararg values: String): Boolean = values.any { it.isNotBlank() }

    private fun splitTopLevelSections(body: String): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val lines = body.replace("\r\n", "\n").lines()
        var currentHeading: String? = null
        val buffer = StringBuilder()
        var inCodeBlock = false

        for (line in lines) {
            if (line.trimStart().startsWith("```")) {
                inCodeBlock = !inCodeBlock
            }
            val match = if (!inCodeBlock) sectionHeaderRegex.matchEntire(line) else null
            if (match != null) {
                if (currentHeading != null) {
                    result.add(currentHeading to buffer.toString().trim())
                } else if (buffer.isNotBlank()) {
                    result.add("Notes" to buffer.toString().trim())
                }
                currentHeading = match.groupValues[1].trim()
                buffer.clear()
            } else {
                buffer.appendLine(line)
            }
        }
        if (currentHeading != null) {
            result.add(currentHeading to buffer.toString().trim())
        } else if (buffer.isNotBlank()) {
            result.add("Purpose" to buffer.toString().trim())
        }
        return result
    }

    private fun splitSubSections(body: String): List<Pair<String, String>> {
        val subRegex = Regex("^##\\s+(.+?)\\s*$")
        val result = mutableListOf<Pair<String, String>>()
        var currentHeading: String? = null
        val buffer = StringBuilder()
        var inCodeBlock = false

        for (line in body.lines()) {
            if (line.trimStart().startsWith("```")) inCodeBlock = !inCodeBlock
            val match = if (!inCodeBlock) subRegex.matchEntire(line) else null
            if (match != null) {
                if (currentHeading != null) {
                    result.add(currentHeading to buffer.toString().trim())
                }
                currentHeading = match.groupValues[1].trim()
                buffer.clear()
            } else {
                buffer.appendLine(line)
            }
        }
        if (currentHeading != null) {
            result.add(currentHeading to buffer.toString().trim())
        }
        return result
    }

    private data class ExtractedFields(val preamble: String, val map: Map<String, String>)

    private fun extractFieldsAndPreamble(body: String): ExtractedFields {
        val fieldRegex = Regex("^-\\s+\\*\\*(.+?):\\*\\*\\s*(.*)$")
        val map = linkedMapOf<String, String>()
        val preambleLines = mutableListOf<String>()
        var lastKey: String? = null

        for (line in body.lines()) {
            val match = fieldRegex.matchEntire(line.trim())
            if (match != null) {
                val key = match.groupValues[1].trim()
                val value = match.groupValues[2].trim()
                map[key] = value
                lastKey = key
            } else if (lastKey != null && line.isNotBlank()) {
                map[lastKey] = (map[lastKey].orEmpty() + "\n" + line.trim()).trim()
            } else if (line.isNotBlank()) {
                preambleLines.add(line)
            }
        }
        return ExtractedFields(preambleLines.joinToString("\n").trim(), map)
    }
}
