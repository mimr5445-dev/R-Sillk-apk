package com.example.features.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.common.TimeUtils
import com.example.domain.model.AppRelease
import com.example.domain.model.Category
import com.example.domain.model.GitHubRepository
import com.example.domain.model.RepositoryRole
import com.example.domain.model.Skill
import com.example.domain.model.SyncConflict
import com.example.ui.components.EditorialCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatTile
import com.example.ui.components.SyncStatusBadge
import com.example.ui.theme.BurntBrown
import com.example.ui.theme.BurntBrownContainer
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

@Composable
fun HomeScreen(
    skills: List<Skill>,
    categories: List<Category>,
    repositories: List<GitHubRepository>,
    conflicts: List<SyncConflict>,
    latestRelease: AppRelease?,
    currentVersionCode: Long,
    isArabic: Boolean,
    onCreateSkill: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenGitHub: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenSkill: (String) -> Unit
) {
    val primaryLibrary = repositories.firstOrNull { it.role == RepositoryRole.LIBRARY_PRIMARY }
    val activeConflicts = conflicts.count { !it.resolved }
    val favorites = skills.filter { it.isFavorite }.take(4)
    val recent = skills.sortedByDescending { it.updatedAt }.take(5)
    val hasUpdate = latestRelease != null && latestRelease.versionCode > currentVersionCode

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Editorial Banner
        item {
            EditorialCard {
                Column {
                    Image(
                        painter = painterResource(id = R.drawable.img_library_banner_1798161741607),
                        contentDescription = if (isArabic) "لوحة مكتبة المهارات R-Sillk" else "R-Sillk Skills Library Banner",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(144.dp)
                            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = if (isArabic) "مكتبة R-Sillk للمهارات القياسية" else "R-Sillk Agent Skills Library",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isArabic)
                                "أنشئ ونظّم وافحص وزامن مهارات النماذج والوكلاء وفق معيار Agent Skills المفتوح."
                            else
                                "Author, inspect, package, and sync reusable Agent Skills offline and with GitHub.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onCreateSkill,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("home_create_skill_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isArabic) "إنشاء مهارة" else "New Skill")
                            }
                            OutlinedButton(
                                onClick = onOpenImport,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("home_import_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isArabic) "استيراد" else "Import")
                            }
                        }
                    }
                }
            }
        }

        // KPI Stats Grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatTile(
                    label = if (isArabic) "المهارات" else "Skills",
                    value = skills.size.toString(),
                    icon = Icons.Rounded.FolderCopy,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenLibrary
                )
                StatTile(
                    label = if (isArabic) "التصنيفات" else "Categories",
                    value = categories.size.toString(),
                    icon = Icons.Rounded.Category,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenCategories
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatTile(
                    label = if (isArabic) "المفضلة" else "Favorites",
                    value = skills.count { it.isFavorite }.toString(),
                    icon = Icons.Rounded.Star,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenLibrary
                )
                StatTile(
                    label = if (isArabic) "تعارضات" else "Conflicts",
                    value = activeConflicts.toString(),
                    icon = Icons.Rounded.Sync,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenGitHub
                )
            }
        }

        // GitHub Library Status Card
        item {
            EditorialCard(onClick = onOpenGitHub) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val configured = primaryLibrary != null && primaryLibrary.owner.isNotBlank()
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BurntBrownContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (configured) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = if (configured) SemanticSuccess else SemanticWarning
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isArabic) "مستودع المكتبة المركزية (R-sillk)" else "Central Library Repo (R-sillk)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (configured) {
                                "${primaryLibrary!!.owner}/${primaryLibrary.repoName} • ${primaryLibrary.lastSyncMessage}"
                            } else {
                                if (isArabic) "غير مربوط بعد — اضغط لإعداد المالك ورمز الوصول" else "Not configured yet — tap to link"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // App Updates Banner (R-sillk-apk ONLY)
        if (hasUpdate) {
            item {
                EditorialCard(onClick = onOpenUpdates) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = BurntBrown)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isArabic) "تحديث تطبيق متاح (${latestRelease!!.versionName})" else "App update available (${latestRelease!!.versionName})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (isArabic) "من مستودع R-sillk-apk فقط" else "Verified from R-sillk-apk",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onOpenUpdates) {
                            Text(if (isArabic) "عرض" else "View")
                        }
                    }
                }
            }
        }

        // Recent Skills
        item {
            SectionHeader(
                title = if (isArabic) "المهارات الأخيرة" else "Recent Skills",
                trailing = {
                    if (skills.isNotEmpty()) {
                        TextButton(onClick = onOpenLibrary) {
                            Text(if (isArabic) "الكل" else "All")
                        }
                    }
                }
            )
        }

        if (recent.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.AutoAwesome,
                    title = if (isArabic) "مكتبتك جاهزة للانطلاق" else "Your library is ready",
                    description = if (isArabic)
                        "لا توجد مهارات مضافة بعد. ابدأ بإنشاء مهارة منظمة من استوديو المهارات أو استورد ملف SKILL.md أو أرشيف ZIP."
                    else
                        "No skills yet. Create one in Skill Studio or import a SKILL.md file or ZIP archive.",
                    action = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onCreateSkill,
                                colors = ButtonDefaults.buttonColors(containerColor = BurntBrown)
                            ) {
                                Text(if (isArabic) "إنشاء أول مهارة" else "Create first skill")
                            }
                            OutlinedButton(onClick = onOpenGuide) {
                                Icon(Icons.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isArabic) "الدليل" else "Guide")
                            }
                        }
                    }
                )
            }
        } else {
            items(recent, key = { it.id }) { skill ->
                val catName = categories.firstOrNull { it.id == skill.categoryId }?.name
                    ?: if (isArabic) "غير مصنف" else "Uncategorized"
                EditorialCard(onClick = { onOpenSkill(skill.id) }) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = skill.displayTitle.ifBlank { skill.name },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            SyncStatusBadge(skill.syncStatus, isArabic)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = skill.description.ifBlank { if (isArabic) "بدون وصف" else "No description" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "$catName • v${skill.version} • ${skill.fileCount} ملف • ${TimeUtils.formatDateTime(skill.updatedAt, isArabic)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (favorites.isNotEmpty()) {
            item {
                SectionHeader(title = if (isArabic) "المفضلة" else "Favorites")
            }
            items(favorites, key = { "fav_${it.id}" }) { skill ->
                EditorialCard(onClick = { onOpenSkill(skill.id) }) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Star, contentDescription = null, tint = BurntBrown)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = skill.displayTitle.ifBlank { skill.name },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = skill.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        SyncStatusBadge(skill.syncStatus, isArabic)
                    }
                }
            }
        }
    }
}
