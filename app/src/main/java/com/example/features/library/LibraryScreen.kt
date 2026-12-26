package com.example.features.library

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.common.TimeUtils
import com.example.domain.model.Category
import com.example.domain.model.Skill
import com.example.ui.components.EditorialCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.SyncStatusBadge
import com.example.ui.theme.BurntBrown

@Composable
fun LibraryScreen(
    skills: List<Skill>,
    categories: List<Category>,
    isArabic: Boolean,
    initialCategoryId: String? = null,
    onCreateSkill: () -> Unit,
    onOpenSkill: (String) -> Unit,
    onToggleFavorite: (String, Boolean) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategoryId by remember(initialCategoryId) { mutableStateOf(initialCategoryId) }
    var favoritesOnly by remember { mutableStateOf(false) }

    val filtered by remember(skills, query, selectedCategoryId, favoritesOnly) {
        derivedStateOf {
            val q = query.trim().lowercase()
            skills.filter { skill ->
                val matchesCat = selectedCategoryId == null || skill.categoryId == selectedCategoryId
                val matchesFav = !favoritesOnly || skill.isFavorite
                val matchesQuery = q.isEmpty() ||
                    skill.name.lowercase().contains(q) ||
                    skill.displayTitle.lowercase().contains(q) ||
                    skill.description.lowercase().contains(q) ||
                    skill.rawMarkdown.lowercase().contains(q) ||
                    skill.tags.any { it.lowercase().contains(q) } ||
                    skill.subCategory.lowercase().contains(q)
                matchesCat && matchesFav && matchesQuery
            }.sortedByDescending { it.updatedAt }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("library_search_input"),
            placeholder = {
                Text(
                    if (isArabic) "ابحث في الاسم، الوصف، المحتوى، والوسوم..."
                    else "Search name, description, content, tags..."
                )
            },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Clear, contentDescription = if (isArabic) "مسح" else "Clear")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedCategoryId == null && !favoritesOnly,
                onClick = { selectedCategoryId = null; favoritesOnly = false },
                label = { Text(if (isArabic) "الكل (${skills.size})" else "All (${skills.size})") }
            )
            FilterChip(
                selected = favoritesOnly,
                onClick = { favoritesOnly = !favoritesOnly },
                leadingIcon = { Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(if (isArabic) "المفضلة" else "Favorites") }
            )
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategoryId == cat.id,
                    onClick = {
                        selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id
                    },
                    label = { Text(cat.name) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            EmptyStatePanel(
                icon = Icons.Rounded.FolderCopy,
                title = if (isArabic) "لا توجد مهارات مطابقة" else "No matching skills",
                description = if (query.isNotBlank()) {
                    if (isArabic) "جرّب كلمات بحث مختلفة أو امسح عوامل التصفية." else "Try different keywords or clear filters."
                } else {
                    if (isArabic) "أنشئ مهارة جديدة أو استوردها من ملف أو مجلد أو GitHub." else "Create a new skill or import from file, folder, or GitHub."
                },
                action = {
                    Button(
                        onClick = onCreateSkill,
                        colors = ButtonDefaults.buttonColors(containerColor = BurntBrown)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "إنشاء مهارة" else "New Skill")
                    }
                }
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.id }) { skill ->
                    val catName = categories.firstOrNull { it.id == skill.categoryId }?.name
                        ?: if (isArabic) "غير مصنف" else "Uncategorized"
                    EditorialCard(
                        onClick = { onOpenSkill(skill.id) },
                        modifier = Modifier.testTag("skill_card_${skill.name}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = skill.displayTitle.ifBlank { skill.name },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = skill.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BurntBrown
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleFavorite(skill.id, !skill.isFavorite) }
                                ) {
                                    Icon(
                                        imageVector = if (skill.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                        contentDescription = if (isArabic) "مفضلة" else "Favorite",
                                        tint = BurntBrown
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = skill.description.ifBlank { if (isArabic) "بدون وصف" else "No description" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$catName • v${skill.version} • ${skill.fileCount} ${if (isArabic) "ملف" else "files"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                SyncStatusBadge(skill.syncStatus, isArabic)
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${if (isArabic) "آخر تعديل" else "Updated"}: ${TimeUtils.formatDateTime(skill.updatedAt, isArabic)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
