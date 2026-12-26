package com.example

import com.example.core.common.Hashing
import com.example.core.common.SafePath
import com.example.core.common.SecretScanner
import com.example.core.files.ZipSecurityEngine
import com.example.core.markdown.SkillMarkdownCodec
import com.example.core.yaml.SkillFrontmatterParser
import com.example.domain.model.ImportItemStatus
import com.example.domain.model.OperationalStep
import com.example.domain.model.Skill
import com.example.domain.model.SkillStructuredContent
import com.example.domain.model.SyncStatus
import com.example.domain.sync.DeduplicationEngine
import com.example.domain.sync.ThreeWaySyncEngine
import com.example.domain.validation.SkillQualityInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RSillkCoreTests {

    @Test
    fun validSkillNames_followAgentSkillsSpec() {
        assertTrue(SafePath.isValidSkillName("professional-research"))
        assertTrue(SafePath.isValidSkillName("a"))
        assertFalse(SafePath.isValidSkillName("Bad_Name"))
        assertFalse(SafePath.isValidSkillName("-leading"))
        assertFalse(SafePath.isValidSkillName("trailing-"))
        assertFalse(SafePath.isValidSkillName("double--hyphen"))
        assertFalse(SafePath.isValidSkillName("a".repeat(65)))
    }

    @Test
    fun markdownRoundTrip_preservesUnknownSectionsAndFrontmatter() {
        val original = Skill(
            id = "s-1",
            name = "api-review",
            displayTitle = "API Review",
            description = "Use when reviewing REST API contracts before coding.",
            categoryId = "cat-programming",
            version = "1.2.0",
            author = "R-Sillk",
            license = "MIT",
            structuredContent = SkillStructuredContent(
                mainGoal = "Audit OpenAPI contracts cleanly.",
                steps = listOf(OperationalStep("1", "Inspect Endpoints", "Check paths and methods", expectedOutput = "Endpoint list")),
                unknownSections = listOf("Custom Appendix" to "Keep this exact note verbatim."),
                extraFrontmatter = mapOf("x-platform" to "universal")
            )
        )
        val md = SkillMarkdownCodec.buildMarkdown(original)
        val parsed = SkillMarkdownCodec.parseIntoSkill(md, original.copy(structuredContent = SkillStructuredContent()))
        assertEquals("api-review", parsed.name)
        assertEquals("MIT", parsed.license)
        assertEquals("1.2.0", parsed.version)
        assertTrue(parsed.structuredContent.unknownSections.any { it.first == "Custom Appendix" && it.second.contains("verbatim") })
        assertEquals("universal", parsed.structuredContent.extraFrontmatter["x-platform"])
        assertEquals(1, parsed.structuredContent.steps.size)
    }

    @Test
    fun qualityInspector_detectsSecretsAndBrokenLinks() {
        val fakeToken = "ghp_" + "A".repeat(24)
        val md = SkillFrontmatterParser.serialize(
            name = "bad-skill",
            description = "bad-skill",
            body = "# Purpose\nUse references/missing.md and token $fakeToken\n"
        )
        val skill = Skill("s-2", "bad-skill", "Bad", "bad-skill", null, rawMarkdown = md)
        val report = SkillQualityInspector.inspect(skill, emptyList(), isArabic = false)
        assertTrue(SecretScanner.findPotentialSecrets(md).isNotEmpty())
        assertTrue(report.issues.any { it.title.contains("secret", ignoreCase = true) })
        assertTrue(report.issues.any { it.title.contains("Broken file", ignoreCase = true) })
        assertTrue(report.overallScore < 70)
    }

    @Test
    fun zipSecurity_blocksZipSlipTraversalEntries() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("safe-skill/SKILL.md"))
            zos.write("---\nname: safe-skill\ndescription: Use when testing.\n---\n".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("../../etc/evil.sh"))
            zos.write("echo pwned".toByteArray())
            zos.closeEntry()
        }
        val result = ZipSecurityEngine.extractSafely(ByteArrayInputStream(baos.toByteArray()))
        assertEquals(1, result.entries.size)
        assertEquals("safe-skill/SKILL.md", result.entries.first().first)
        assertEquals(1, result.skippedSuspicious.size)
        assertNull(SafePath.sanitizeRelativePath("../escape.txt"))
    }

    @Test
    fun deduplication_identifiesExactDuplicatesAndConflicts() {
        val md = "---\nname: demo-skill\ndescription: Use when testing dedup.\n---\n# Purpose\nTest\n"
        val hash = ThreeWaySyncEngine.computeBundleHash(md, emptyList())
        val existing = listOf(
            Skill("id-1", "demo-skill", "Demo", "Use when testing dedup.", null, rawMarkdown = md, baseHash = hash, localHash = hash, syncStatus = SyncStatus.SYNCED)
        )
        val identical = DeduplicationEngine.match("id-1", "demo-skill", hash, null, existing)
        assertEquals(ImportItemStatus.IDENTICAL_EXISTING, identical.status)

        val modifiedLocal = existing.map { it.copy(localHash = Hashing.sha256("local edit"), syncStatus = SyncStatus.LOCAL_MODIFIED) }
        val conflict = DeduplicationEngine.match("id-1", "demo-skill", Hashing.sha256("remote edit"), null, modifiedLocal)
        assertEquals(ImportItemStatus.CONFLICT_LOCAL_MODIFIED, conflict.status)
        assertNotNull(conflict.matchedSkill)
    }

    @Test
    fun threeWaySync_classifiesChangesAccurately() {
        assertEquals(SyncStatus.SYNCED, ThreeWaySyncEngine.classify("base", "base", "base"))
        assertEquals(SyncStatus.LOCAL_MODIFIED, ThreeWaySyncEngine.classify("base", "local", "base"))
        assertEquals(SyncStatus.REMOTE_MODIFIED, ThreeWaySyncEngine.classify("base", "base", "remote"))
        assertEquals(SyncStatus.CONFLICT, ThreeWaySyncEngine.classify("base", "local", "remote"))
        assertEquals(SyncStatus.LOCAL_ONLY, ThreeWaySyncEngine.classify(null, "local", null))
    }
}
