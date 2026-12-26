package com.example.features.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.Category
import com.example.domain.model.Skill
import com.example.ui.components.EditorialCard
import com.example.ui.theme.BurntBrown
import com.example.ui.theme.SemanticError
import java.util.UUID

@Composable
fun CategoriesScreen(
    categories: List<Category>,
    skills: List<Skill>,
    isArabic: Boolean,
    onSaveCategory: (Category) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onReorderCategories: (List<Category>) -> Unit,
    onOpenCategoryInLibrary: (String) -> Unit
) {
    var editing by remember { mutableStateOf<Category?>(null) }
    var showCreate by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isArabic) "التصنيفات (${categories.size})" else "Categories (${categories.size})",
                style = MaterialTheme.typography.titleMedium
            )
            Button(
                onClick = { showCreate = true },
                colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("add_category_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isArabic) "قسم جديد" else "New Category")
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(categories, key = { _, c -> c.id }) { index, cat ->
                val count = skills.count { it.categoryId == cat.id }
                val parentName = categories.firstOrNull { it.id == cat.parentId }?.name
                EditorialCard(onClick = { onOpenCategoryInLibrary(cat.id) }) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = BurntBrown)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cat.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = buildString {
                                    if (parentName != null) append("فرعي من: $parentName • ")
                                    append("$count ${if (isArabic) "مهارة" else "skills"}")
                                    if (cat.description.isNotBlank()) append(" • ${cat.description}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            enabled = index > 0,
                            onClick = {
                                val mutable = categories.toMutableList()
                                val item = mutable.removeAt(index)
                                mutable.add(index - 1, item)
                                onReorderCategories(mutable)
                            }
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = if (isArabic) "رفع" else "Move up")
                        }
                        IconButton(
                            enabled = index < categories.lastIndex,
                            onClick = {
                                val mutable = categories.toMutableList()
                                val item = mutable.removeAt(index)
                                mutable.add(index + 1, item)
                                onReorderCategories(mutable)
                            }
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = if (isArabic) "خفض" else "Move down")
                        }
                        IconButton(onClick = { editing = cat }) {
                            Icon(Icons.Rounded.Edit, contentDescription = if (isArabic) "تعديل" else "Edit", tint = BurntBrown)
                        }
                        IconButton(onClick = { onDeleteCategory(cat.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = if (isArabic) "حذف" else "Delete", tint = SemanticError)
                        }
                    }
                }
            }
        }
    }

    if (showCreate || editing != null) {
        CategoryEditorDialog(
            initial = editing,
            categories = categories,
            isArabic = isArabic,
            onDismiss = { showCreate = false; editing = null },
            onSave = {
                onSaveCategory(it)
                showCreate = false
                editing = null
            }
        )
    }
}

@Composable
private fun CategoryEditorDialog(
    initial: Category?,
    categories: List<Category>,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onSave: (Category) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var parentId by remember { mutableStateOf(initial?.parentId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) {
                    if (isArabic) "إنشاء قسم جديد" else "Create Category"
                } else {
                    if (isArabic) "تعديل القسم" else "Edit Category"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (isArabic) "اسم القسم" else "Category name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(if (isArabic) "الوصف (اختياري)" else "Description (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    if (isArabic) "قسم رئيسي (لإنشاء قسم فرعي):" else "Parent category (optional):",
                    style = MaterialTheme.typography.labelMedium
                )
                val topParents = categories.filter { it.id != initial?.id && it.parentId == null }.take(5)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TextButton(onClick = { parentId = null }) {
                        Text(if (parentId == null) "✓ رئيسي" else "رئيسي")
                    }
                    topParents.take(2).forEach { p ->
                        TextButton(onClick = { parentId = p.id }) {
                            Text((if (parentId == p.id) "✓ " else "") + p.name.take(10))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val cat = (initial ?: Category(
                        id = "cat-${UUID.randomUUID().toString().take(8)}",
                        name = name.trim(),
                        sortOrder = categories.size
                    )).copy(
                        name = name.trim(),
                        description = description.trim(),
                        parentId = parentId
                    )
                    onSave(cat)
                },
                colors = ButtonDefaults.buttonColors(containerColor = BurntBrown)
            ) {
                Text(if (isArabic) "حفظ" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isArabic) "إلغاء" else "Cancel")
            }
        }
    )
}
