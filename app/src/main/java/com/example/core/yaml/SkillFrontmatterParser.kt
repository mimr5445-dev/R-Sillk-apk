package com.example.core.yaml

import org.yaml.snakeyaml.DumperOptions
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

data class ParsedSkillDocument(
    val hasFrontmatter: Boolean,
    val name: String = "",
    val description: String = "",
    val license: String = "",
    val compatibility: String = "",
    val allowedTools: String = "",
    val author: String = "",
    val version: String = "",
    val metadata: Map<String, String> = emptyMap(),
    val extraFrontmatter: Map<String, String> = emptyMap(),
    val body: String = "",
    val parseError: String? = null
)

/**
 * Safe YAML Frontmatter parser & serializer backed by SnakeYAML SafeConstructor
 * (prevents arbitrary class instantiation from untrusted imported SKILL.md files).
 */
object SkillFrontmatterParser {

    private val knownTopKeys = setOf(
        "name", "description", "license", "compatibility", "metadata", "allowed-tools"
    )

    fun parse(rawContent: String): ParsedSkillDocument {
        val normalized = rawContent.replace("\r\n", "\n").replace("\r", "\n")
        val trimmedStart = normalized.trimStart('\uFEFF')
        if (!trimmedStart.startsWith("---\n") && trimmedStart != "---") {
            return ParsedSkillDocument(
                hasFrontmatter = false,
                body = trimmedStart
            )
        }

        val endMarker = trimmedStart.indexOf("\n---", startIndex = 3)
        if (endMarker == -1) {
            return ParsedSkillDocument(
                hasFrontmatter = true,
                body = trimmedStart,
                parseError = "Missing closing YAML frontmatter delimiter (---)"
            )
        }

        val yamlText = trimmedStart.substring(4, endMarker)
        val afterMarkerIdx = endMarker + 4
        val body = if (afterMarkerIdx < trimmedStart.length) {
            trimmedStart.substring(afterMarkerIdx).removePrefix("\n").trimStart('\n')
        } else {
            ""
        }

        return try {
            val loaderOptions = LoaderOptions().apply {
                codePointLimit = 512 * 1024
                maxAliasesForCollections = 25
                isAllowDuplicateKeys = false
            }
            val yaml = Yaml(SafeConstructor(loaderOptions))
            val loaded = yaml.load<Any?>(yamlText)
            if (loaded !is Map<*, *>) {
                return ParsedSkillDocument(
                    hasFrontmatter = true,
                    body = body,
                    parseError = "YAML frontmatter must be a key-value mapping"
                )
            }

            val stringMap = linkedMapOf<String, Any?>()
            loaded.forEach { (k, v) -> if (k != null) stringMap[k.toString()] = v }

            val metadataMap = linkedMapOf<String, String>()
            val rawMetadata = stringMap["metadata"]
            if (rawMetadata is Map<*, *>) {
                rawMetadata.forEach { (k, v) ->
                    if (k != null) metadataMap[k.toString()] = v?.toString().orEmpty()
                }
            }

            val extraMap = linkedMapOf<String, String>()
            stringMap.forEach { (k, v) ->
                if (k !in knownTopKeys) {
                    extraMap[k] = when (v) {
                        is List<*> -> v.joinToString(", ") { it?.toString().orEmpty() }
                        is Map<*, *> -> dumpCompactValue(v)
                        else -> v?.toString().orEmpty()
                    }
                }
            }

            ParsedSkillDocument(
                hasFrontmatter = true,
                name = stringMap["name"]?.toString()?.trim().orEmpty(),
                description = stringMap["description"]?.toString()?.trim().orEmpty(),
                license = stringMap["license"]?.toString()?.trim().orEmpty(),
                compatibility = stringMap["compatibility"]?.toString()?.trim().orEmpty(),
                allowedTools = stringMap["allowed-tools"]?.toString()?.trim().orEmpty(),
                author = metadataMap["author"]?.trim().orEmpty(),
                version = metadataMap["version"]?.trim().orEmpty(),
                metadata = metadataMap,
                extraFrontmatter = extraMap,
                body = body
            )
        } catch (e: Exception) {
            ParsedSkillDocument(
                hasFrontmatter = true,
                body = body,
                parseError = e.message ?: "Invalid YAML syntax"
            )
        }
    }

    fun serialize(
        name: String,
        description: String,
        license: String = "",
        compatibility: String = "",
        allowedTools: String = "",
        author: String = "",
        version: String = "",
        extraMetadata: Map<String, String> = emptyMap(),
        extraFrontmatter: Map<String, String> = emptyMap(),
        body: String
    ): String {
        val root = linkedMapOf<String, Any>()
        root["name"] = name.trim()
        root["description"] = description.trim()
        if (license.isNotBlank()) root["license"] = license.trim()
        if (compatibility.isNotBlank()) root["compatibility"] = compatibility.trim()

        val metadata = linkedMapOf<String, String>()
        extraMetadata.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) metadata[k] = v
        }
        if (author.isNotBlank()) metadata["author"] = author.trim()
        if (version.isNotBlank()) metadata["version"] = version.trim()
        if (metadata.isNotEmpty()) root["metadata"] = metadata

        if (allowedTools.isNotBlank()) root["allowed-tools"] = allowedTools.trim()

        extraFrontmatter.forEach { (k, v) ->
            if (k !in knownTopKeys && k.isNotBlank()) {
                root[k] = v
            }
        }

        val options = DumperOptions().apply {
            defaultFlowStyle = DumperOptions.FlowStyle.BLOCK
            isPrettyFlow = true
            indent = 2
            width = 120
            isAllowUnicode = true
        }
        val yaml = Yaml(options)
        val yamlOut = yaml.dump(root).trimEnd()
        val cleanBody = body.trimEnd()
        return buildString {
            append("---\n")
            append(yamlOut)
            append("\n---\n")
            if (cleanBody.isNotEmpty()) {
                append("\n")
                append(cleanBody)
                append("\n")
            }
        }
    }

    private fun dumpCompactValue(value: Map<*, *>): String {
        val options = DumperOptions().apply {
            defaultFlowStyle = DumperOptions.FlowStyle.FLOW
            isAllowUnicode = true
        }
        return Yaml(options).dump(value).trim()
    }
}
