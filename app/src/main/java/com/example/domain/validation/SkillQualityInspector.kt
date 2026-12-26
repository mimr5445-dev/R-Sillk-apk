package com.example.domain.validation

import com.example.core.common.SafePath
import com.example.core.common.SecretScanner
import com.example.core.yaml.SkillFrontmatterParser
import com.example.domain.model.IssueSeverity
import com.example.domain.model.QualityIssue
import com.example.domain.model.Skill
import com.example.domain.model.SkillFile
import com.example.domain.model.SkillQualityReport
import java.util.UUID

/**
 * Fully local, deterministic rule-based inspector grounded in the Agent Skills specification.
 * Does NOT reward long text; measures format compliance, clarity, executability, references,
 * cross-platform portability, and verification rigor.
 */
object SkillQualityInspector {

    private val refLinkRegex = Regex("\\b(?:references|scripts|assets|examples|tests)/[A-Za-z0-9._\\-/]+")
    private val vaguePhrases = listOf(
        "do your best", "be helpful", "as appropriate", "etc.", "stuff", "things",
        "افعل ما بوسعك", "كن مفيداً", "حسب الحاجة", "إلخ"
    )

    fun inspect(
        skill: Skill,
        files: List<SkillFile>,
        isArabic: Boolean = true
    ): SkillQualityReport {
        val issues = mutableListOf<QualityIssue>()
        var formatScore = 100
        var clarityScore = 100
        var executabilityScore = 100
        var referencesScore = 100
        var portabilityScore = 100
        var verificationScore = 100

        val markdown = skill.rawMarkdown
        val parsed = SkillFrontmatterParser.parse(markdown)
        val c = skill.structuredContent

        // 1. YAML & Agent Skills spec checks
        if (!parsed.hasFrontmatter) {
            formatScore -= 45
            issues.add(
                issue(
                    IssueSeverity.ERROR,
                    if (isArabic) "غياب YAML Frontmatter" else "Missing YAML Frontmatter",
                    if (isArabic) "ملف SKILL.md يجب أن يبدأ ببيانات Frontmatter محاطة بـ ---." else "SKILL.md must begin with YAML frontmatter enclosed in ---.",
                    0,
                    if (isArabic) "الهوية / Frontmatter" else "Identity / Frontmatter"
                )
            )
        } else if (parsed.parseError != null) {
            formatScore -= 45
            issues.add(
                issue(
                    IssueSeverity.ERROR,
                    if (isArabic) "خطأ في صيغة YAML" else "Invalid YAML syntax",
                    parsed.parseError,
                    -1,
                    "Markdown / YAML"
                )
            )
        }

        if (skill.name.isBlank()) {
            formatScore -= 30
            issues.add(
                issue(
                    IssueSeverity.ERROR,
                    if (isArabic) "حقل name مطلوب" else "Required field 'name' is missing",
                    if (isArabic) "أدخل اسماً قياسياً بأحرف إنجليزية صغيرة وأرقام وشرطات فقط." else "Provide a lowercase slug using a-z, 0-9, and hyphens.",
                    0,
                    if (isArabic) "القسم 1: الهوية" else "Section 1: Identity"
                )
            )
        } else if (!SafePath.isValidSkillName(skill.name)) {
            formatScore -= 25
            issues.add(
                issue(
                    IssueSeverity.ERROR,
                    if (isArabic) "صيغة name مخالفة للمعيار" else "Invalid 'name' format",
                    if (isArabic) "يسمح فقط بأحرف صغيرة (a-z) وأرقام وشرطات مفردة دون شرطة في البداية أو النهاية وبحد أقصى 64 حرفاً." else "Only lowercase a-z, 0-9, and single hyphens allowed (max 64 chars, no leading/trailing hyphen).",
                    0,
                    if (isArabic) "القسم 1: الهوية" else "Section 1: Identity"
                )
            )
        }

        if (skill.description.isBlank()) {
            formatScore -= 30
            clarityScore -= 35
            issues.add(
                issue(
                    IssueSeverity.ERROR,
                    if (isArabic) "حقل description مطلوب" else "Required field 'description' is missing",
                    if (isArabic) "اكتب بوضوح ما تفعله المهارة ومتى يجب على الوكيل تفعيلها." else "State clearly what the skill does and when to trigger it.",
                    0,
                    if (isArabic) "القسم 1: الهوية" else "Section 1: Identity"
                )
            )
        } else {
            if (skill.description.length > 1024) {
                formatScore -= 20
                issues.add(
                    issue(
                        IssueSeverity.ERROR,
                        if (isArabic) "الوصف يتجاوز 1024 حرفاً" else "Description exceeds 1024 characters",
                        if (isArabic) "اختصر الوصف للالتزام بحدود معيار Agent Skills." else "Shorten description to stay within Agent Skills spec limit.",
                        0,
                        if (isArabic) "القسم 1: الهوية" else "Section 1: Identity"
                    )
                )
            }
            if (skill.description.length < 25 || skill.description.equals(skill.name, true)) {
                clarityScore -= 20
                issues.add(
                    issue(
                        IssueSeverity.WARNING,
                        if (isArabic) "الوصف مختصر أو غير محدد" else "Description is too vague",
                        if (isArabic) "أضف شروط الاستخدام (مثل: Use when...) لتمكين الوكلاء من اكتشاف المهارة بدقة." else "Include trigger conditions (e.g., 'Use when...') for accurate agent discovery.",
                        0,
                        if (isArabic) "القسم 1: الهوية" else "Section 1: Identity"
                    )
                )
            }
        }

        if (skill.compatibility.length > 500) {
            formatScore -= 10
            portabilityScore -= 10
            issues.add(
                issue(
                    IssueSeverity.ERROR,
                    if (isArabic) "حقل compatibility يتجاوز 500 حرف" else "Compatibility exceeds 500 characters",
                    if (isArabic) "اجعل متطلبات البيئة مختصرة وواضحة." else "Keep environment requirements concise.",
                    0,
                    if (isArabic) "القسم 1: الهوية" else "Section 1: Identity"
                )
            )
        }

        // 2. When to use clarity
        if (c.useCases.isBlank() && c.triggerPhrases.isBlank() && c.activationConditions.isBlank()) {
            clarityScore -= 20
            issues.add(
                issue(
                    IssueSeverity.WARNING,
                    if (isArabic) "لم تُحدد متى تُستخدم المهارة" else "Missing activation guidance",
                    if (isArabic) "حدّد حالات الاستخدام والعبارات التي تستدعي المهارة ومتى يُمنع استخدامها." else "Define use cases, trigger phrases, and exclusions.",
                    1,
                    if (isArabic) "القسم 2: متى تستخدم المهارة" else "Section 2: When to Use"
                )
            )
        }
        if (c.doNotUseWhen.isBlank()) {
            clarityScore -= 10
            issues.add(
                issue(
                    IssueSeverity.RECOMMENDATION,
                    if (isArabic) "أضف حالات عدم الاستخدام" else "Add 'Do Not Use When' exclusions",
                    if (isArabic) "تحديد الحالات المستثناة يمنع الوكيل من تفعيل المهارة في سياق خاطئ." else "Exclusions prevent false-positive skill activation.",
                    1,
                    if (isArabic) "القسم 2: متى تستخدم المهارة" else "Section 2: When to Use"
                )
            )
        }

        // 3. Goal & Knowledge
        if (c.mainGoal.isBlank()) {
            clarityScore -= 18
            issues.add(
                issue(
                    IssueSeverity.WARNING,
                    if (isArabic) "الهدف الرئيسي غير محدد" else "Main goal is missing",
                    if (isArabic) "عرّف النتيجة الأساسية القابلة للقياس." else "Define a concrete, measurable goal.",
                    2,
                    if (isArabic) "القسم 3: الهدف والمعرفة" else "Section 3: Purpose & Knowledge"
                )
            )
        }

        // 4. Executable Steps
        if (c.steps.isEmpty()) {
            executabilityScore -= 35
            issues.add(
                issue(
                    IssueSeverity.WARNING,
                    if (isArabic) "لا توجد خطوات تشغيلية" else "No operational steps defined",
                    if (isArabic) "أضف خطوات عملية محددة ذات مخرجات واضحة." else "Add actionable steps with expected outputs.",
                    3,
                    if (isArabic) "القسم 4: التعليمات التشغيلية" else "Section 4: Operational Instructions"
                )
            )
        } else {
            val emptyTasks = c.steps.count { it.task.isBlank() }
            if (emptyTasks > 0) {
                executabilityScore -= (emptyTasks * 10).coerceAtMost(30)
                issues.add(
                    issue(
                        IssueSeverity.WARNING,
                        if (isArabic) "خطوات تفتقر للمهمة المطلوبة" else "Steps missing task description",
                        if (isArabic) "يوجد $emptyTasks خطوة بدون وصف واضح للمهمة." else "$emptyTasks step(s) have empty task descriptions.",
                        3,
                        if (isArabic) "القسم 4: التعليمات التشغيلية" else "Section 4: Operational Instructions"
                    )
                )
            }
            val missingOutputs = c.steps.count { it.expectedOutput.isBlank() }
            if (missingOutputs == c.steps.size) {
                executabilityScore -= 15
                issues.add(
                    issue(
                        IssueSeverity.RECOMMENDATION,
                        if (isArabic) "حدد النتيجة المتوقعة لكل خطوة" else "Add expected outputs to steps",
                        if (isArabic) "تحديد مخرج كل خطوة يحسّن التحقق والتدرج." else "Expected outputs make steps verifiable.",
                        3,
                        if (isArabic) "القسم 4: التعليمات التشغيلية" else "Section 4: Operational Instructions"
                    )
                )
            }
        }

        // 5. Tools & Portability
        if (skill.allowedTools.isNotBlank()) {
            portabilityScore -= 5
            issues.add(
                issue(
                    IssueSeverity.RECOMMENDATION,
                    if (isArabic) "حقل allowed-tools تجريبي" else "'allowed-tools' is experimental",
                    if (isArabic) "قد لا تطبقه جميع المنصات والنماذج؛ تأكد من توضيح الأدوات داخل المتن أيضاً." else "Not all agents enforce allowed-tools; document tools clearly in prose too.",
                    4,
                    if (isArabic) "القسم 5: الأدوات والصلاحيات" else "Section 5: Tools & Permissions"
                )
            )
        }
        val missingFallback = c.tools.any { it.onFailure.isBlank() }
        if (missingFallback) {
            executabilityScore -= 10
            issues.add(
                issue(
                    IssueSeverity.RECOMMENDATION,
                    if (isArabic) "حدد التصرف عند فشل الأداة" else "Define tool failure handling",
                    if (isArabic) "أضف بديلاً أو إجراء استعادة لكل أداة قد تفشل." else "Add fallback behavior for tools that can fail.",
                    4,
                    if (isArabic) "القسم 5: الأدوات والصلاحيات" else "Section 5: Tools & Permissions"
                )
            )
        }

        // 6. Outputs
        if (c.outputType.isBlank() && c.outputFormat.isBlank() && c.outputStructure.isBlank()) {
            executabilityScore -= 15
            issues.add(
                issue(
                    IssueSeverity.WARNING,
                    if (isArabic) "الناتج المطلوب غير محدد" else "Output contract is unspecified",
                    if (isArabic) "وضّح صيغة وبنية المخرجات ومعايير اكتمالها." else "Specify output format, structure, and completeness criteria.",
                    5,
                    if (isArabic) "القسم 6: المدخلات والمخرجات" else "Section 6: Inputs & Outputs"
                )
            )
        }

        // 7. Verification
        if (c.successCriteria.isBlank() && c.howToVerify.isBlank() && c.completionConditions.isBlank()) {
            verificationScore -= 40
            issues.add(
                issue(
                    IssueSeverity.WARNING,
                    if (isArabic) "غياب معايير الجودة والتحقق" else "Missing verification criteria",
                    if (isArabic) "أضف معايير النجاح وكيفية التحقق قبل إعلان اكتمال المهمة." else "Define success criteria and verification checks.",
                    6,
                    if (isArabic) "القسم 7: معايير الجودة" else "Section 7: Quality Control"
                )
            )
        }

        // 8. Secret leak scan
        val secrets = SecretScanner.findPotentialSecrets(markdown)
        if (secrets.isNotEmpty()) {
            portabilityScore -= 40
            formatScore -= 20
            issues.add(
                issue(
                    IssueSeverity.ERROR,
                    if (isArabic) "اكتشاف أسرار أو رموز وصول ظاهرة!" else "Potential leaked secrets detected!",
                    if (isArabic) "أزل الرموز التالية فوراً قبل التصدير أو الدفع: ${secrets.joinToString(", ")}" else "Remove exposed credentials before exporting or pushing: ${secrets.joinToString(", ")}",
                    7,
                    if (isArabic) "القسم 8: القيود والحماية" else "Section 8: Constraints & Safety"
                )
            )
        }

        // 9. Broken relative file references
        val existingPaths = files.filter { !it.isDirectory }.map { it.relativePath.trim('/') }.toSet()
        val referenced = refLinkRegex.findAll(markdown).map { it.value.trimEnd('.', ',', ')', ';', '"', '\'') }.toSet()
        val broken = referenced.filter { it !in existingPaths }
        if (broken.isNotEmpty()) {
            referencesScore -= (broken.size * 20).coerceAtMost(60)
            issues.add(
                issue(
                    IssueSeverity.WARNING,
                    if (isArabic) "روابط إلى ملفات غير موجودة" else "Broken file references",
                    if (isArabic) "المسارات المشار إليها غير مضافة للمهارة: ${broken.joinToString(", ")}" else "Referenced files not present in skill bundle: ${broken.joinToString(", ")}",
                    9,
                    if (isArabic) "القسم 10: المراجع والملفات" else "Section 10: References & Files"
                )
            )
        }
        if (files.none { !it.isDirectory && !it.relativePath.equals("SKILL.md", true) && !it.relativePath.equals("skill.json", true) }) {
            referencesScore -= 10
        }

        // 10. Fluff & repetition detection
        val lowerBody = markdown.lowercase()
        val matchedVague = vaguePhrases.filter { lowerBody.contains(it.lowercase()) }
        if (matchedVague.isNotEmpty()) {
            clarityScore -= (matchedVague.size * 6).coerceAtMost(20)
            issues.add(
                issue(
                    IssueSeverity.RECOMMENDATION,
                    if (isArabic) "عبارات عامة أو حشو نصي" else "Generic filler phrases detected",
                    if (isArabic) "استبدل العبارات العامة بتعليمات محددة: ${matchedVague.joinToString(", ")}" else "Replace vague phrases with concrete instructions: ${matchedVague.joinToString(", ")}",
                    3,
                    if (isArabic) "التعليمات / المتن" else "Instructions / Body"
                )
            )
        }

        val lines = markdown.lines().map { it.trim() }.filter { it.length > 25 }
        val duplicates = lines.groupingBy { it }.eachCount().filter { it.value > 1 }
        if (duplicates.isNotEmpty()) {
            clarityScore -= 12
            issues.add(
                issue(
                    IssueSeverity.WARNING,
                    if (isArabic) "أسطر مكررة داخل المهارة" else "Repeated instruction lines",
                    if (isArabic) "وُجد ${duplicates.size} سطر مكرر؛ احذف التكرار لتقليل استهلاك السياق." else "${duplicates.size} repeated line(s) found; deduplicate to save context tokens.",
                    -1,
                    "Markdown"
                )
            )
        }

        // Clamp scores
        formatScore = formatScore.coerceIn(0, 100)
        clarityScore = clarityScore.coerceIn(0, 100)
        executabilityScore = executabilityScore.coerceIn(0, 100)
        referencesScore = referencesScore.coerceIn(0, 100)
        portabilityScore = portabilityScore.coerceIn(0, 100)
        verificationScore = verificationScore.coerceIn(0, 100)

        val overall = (
            formatScore * 0.25 +
                clarityScore * 0.20 +
                executabilityScore * 0.20 +
                referencesScore * 0.10 +
                portabilityScore * 0.10 +
                verificationScore * 0.15
            ).toInt().coerceIn(0, 100)

        return SkillQualityReport(
            overallScore = overall,
            formatScore = formatScore,
            clarityScore = clarityScore,
            executabilityScore = executabilityScore,
            referencesScore = referencesScore,
            portabilityScore = portabilityScore,
            verificationScore = verificationScore,
            issues = issues.sortedBy { it.severity.ordinal }
        )
    }

    private fun issue(
        severity: IssueSeverity,
        title: String,
        description: String,
        sectionIndex: Int,
        locationLabel: String
    ) = QualityIssue(
        id = UUID.randomUUID().toString(),
        severity = severity,
        title = title,
        description = description,
        sectionIndex = sectionIndex,
        locationLabel = locationLabel
    )
}
