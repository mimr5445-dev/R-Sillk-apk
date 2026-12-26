package com.example.data.local

import com.example.domain.model.Category
import com.example.domain.model.GitHubRepository
import com.example.domain.model.RepositoryRole

object DefaultSeeds {

    fun defaultCategories(): List<Category> = listOf(
        Category("cat-programming", "البرمجة والهندسة", null, "مهارات تطوير البرمجيات وهندسة التطبيقات والمراجعة", 0, "code"),
        Category("cat-research", "البحث والتحليل", null, "التحقق من المصادر والتحليل المقارن وإعداد التقارير", 1, "search"),
        Category("cat-writing", "الكتابة والتحرير", null, "الصياغة التحريرية والتقنية والمراجعة اللغوية", 2, "edit"),
        Category("cat-filmmaking", "صناعة الأفلام", null, "السيناريو، الإخراج، التقطيع، وتخطيط المشاهد", 3, "movie"),
        Category("cat-design", "التصميم", null, "تجربة المستخدم، الهوية البصرية، والنظم التصميمية", 4, "palette"),
        Category("cat-pm", "إدارة المشاريع", null, "التخطيط، المخاطر، المتابعة، وتوثيق القرارات", 5, "assignment"),
        Category("cat-av", "الصوت والفيديو", null, "المونتاج، الهندسة الصوتية، ومعالجة الوسائط", 6, "graphic_eq"),
        Category("cat-data", "البيانات", null, "تنظيف البيانات، التحليل، والنمذجة", 7, "analytics"),
        Category("cat-agents", "أدوات الوكلاء", null, "تنسيق المهام، استخدام الأدوات، والتحقق الذاتي", 8, "hub"),
        Category("cat-personal", "المهارات الشخصية", null, "التعلم، التنظيم اليومي، وإدارة المعرفة", 9, "person"),
        Category("cat-other", "تصنيفات أخرى", null, "مهارات عامة أو غير مصنفة", 10, "folder")
    )

    fun defaultRepositories(): List<GitHubRepository> = listOf(
        GitHubRepository(
            id = "repo-library-primary",
            displayName = "مكتبة المهارات المركزية (R-sillk)",
            owner = "",
            repoName = "R-sillk",
            url = "https://github.com/<owner>/R-sillk",
            branch = "main",
            skillsPath = "skills",
            pushPath = "skills",
            unknownFoldersPolicy = "IGNORE",
            role = RepositoryRole.LIBRARY_PRIMARY,
            hasToken = false,
            lastSyncMessage = "أضف اسم المالك ورمز الوصول للربط بمكتبة R-sillk"
        ),
        GitHubRepository(
            id = "repo-app-updates",
            displayName = "مستودع التطبيق والتحديثات (R-sillk-apk)",
            owner = "",
            repoName = "R-sillk-apk",
            url = "https://github.com/<owner>/R-sillk-apk",
            branch = "main",
            skillsPath = "",
            pushPath = "",
            unknownFoldersPolicy = "IGNORE",
            role = RepositoryRole.APP_RELEASE_ONLY,
            hasToken = false,
            lastSyncMessage = "مخصص لفحص تحديثات التطبيق فقط — لا تُستورد منه مهارات"
        )
    )
}
