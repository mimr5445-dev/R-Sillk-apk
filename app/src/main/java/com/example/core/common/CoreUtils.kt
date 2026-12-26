package com.example.core.common

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object Hashing {
    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256(text: String): String = sha256(text.toByteArray(Charsets.UTF_8))
}

object SafePath {
    private val SKILL_NAME_REGEX = Regex("^[a-z0-9](?:[a-z0-9-]{0,62}[a-z0-9])?$")
    private val FORBIDDEN_SEGMENTS = setOf("", ".", "..")

    fun isValidSkillName(name: String): Boolean {
        if (name.isBlank() || name.length > 64) return false
        if (name.contains("--")) return false
        return SKILL_NAME_REGEX.matches(name)
    }

    fun slugify(input: String): String {
        val normalized = input.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(64)
            .trim('-')
        return if (normalized.isNotEmpty() && isValidSkillName(normalized)) normalized else "skill-${System.currentTimeMillis() % 100000}"
    }

    /**
     * Normalizes a relative path and rejects absolute paths, null bytes, backslashes traversal,
     * drive letters, and '..' segments.
     */
    fun sanitizeRelativePath(raw: String): String? {
        if (raw.isEmpty() || raw.contains('\u0000')) return null
        val unified = raw.replace('\\', '/').trim()
        if (unified.startsWith("/") || Regex("^[a-zA-Z]:").containsMatchIn(unified)) return null
        val segments = unified.split('/')
        val clean = mutableListOf<String>()
        for (seg in segments) {
            when {
                seg in FORBIDDEN_SEGMENTS -> {
                    if (seg == "..") return null
                    continue
                }
                else -> clean.add(seg)
            }
        }
        return if (clean.isEmpty()) null else clean.joinToString("/")
    }

    fun isInsideDirectory(baseDir: java.io.File, target: java.io.File): Boolean {
        val baseCanonical = baseDir.canonicalFile.toPath()
        val targetCanonical = target.canonicalFile.toPath()
        return targetCanonical.startsWith(baseCanonical)
    }
}

object TimeUtils {
    fun formatDateTime(millis: Long, isArabic: Boolean = true): String {
        if (millis <= 0L) return if (isArabic) "—" else "—"
        val locale = if (isArabic) Locale("ar") else Locale.ENGLISH
        val fmt = SimpleDateFormat("yyyy/MM/dd HH:mm", locale)
        return fmt.format(Date(millis))
    }

    fun formatIsoUtc(millis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date(millis))
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }
}

object SecretScanner {
    private val patterns = listOf(
        "GitHub Classic Token" to Regex("ghp_[A-Za-z0-9]{20,}"),
        "GitHub Fine-grained Token" to Regex("github_pat_[A-Za-z0-9_]{20,}"),
        "OpenAI Key" to Regex("sk-[A-Za-z0-9_-]{20,}"),
        "Google API Key" to Regex("AIza[0-9A-Za-z_-]{30,}"),
        "AWS Access Key" to Regex("AKIA[0-9A-Z]{16}"),
        "Private Key Header" to Regex("-----BEGIN (RSA |EC |OPENSSH |)PRIVATE KEY-----"),
        "Bearer Token Literal" to Regex("(?i)bearer\\s+[A-Za-z0-9\\-._~+/]{24,}")
    )

    fun findPotentialSecrets(text: String): List<String> {
        return patterns.mapNotNull { (label, regex) ->
            if (regex.containsMatchIn(text)) label else null
        }
    }

    fun redact(text: String): String {
        var result = text
        for ((_, regex) in patterns) {
            result = result.replace(regex, "[REDACTED]")
        }
        return result
    }
}

enum class AppLanguage(val code: String, val isRtl: Boolean) {
    ARABIC("ar", true),
    ENGLISH("en", false);

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ARABIC
    }
}
