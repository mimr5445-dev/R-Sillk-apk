package com.example.features.settings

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.common.AppLanguage
import com.example.core.common.TimeUtils
import com.example.core.preferences.UserSettings
import com.example.domain.model.GitHubRepository
import com.example.domain.model.RepositoryRole
import com.example.ui.MainViewModel
import com.example.ui.components.EditorialCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.BurntBrown
import com.example.ui.theme.CodeTextStyle

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    settings: UserSettings,
    repositories: List<GitHubRepository>,
    onOpenGitHub: () -> Unit,
    onOpenUpdates: () -> Unit
) {
    val isArabic = settings.language.isRtl
    val backups by viewModel.backups.collectAsState()
    val libraryRepo = repositories.firstOrNull { it.role == RepositoryRole.LIBRARY_PRIMARY }
    val appRepo = repositories.firstOrNull { it.role == RepositoryRole.APP_RELEASE_ONLY }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Language & Direction
        item {
            EditorialCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Language, contentDescription = null, tint = BurntBrown)
                        Text(if (isArabic) "اللغة واتجاه الواجهة" else "Language & Direction", style = MaterialTheme.typography.titleMedium)
                    }
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = settings.language == AppLanguage.ARABIC,
                            onClick = { viewModel.setLanguage(AppLanguage.ARABIC) },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            modifier = Modifier.testTag("lang_arabic_button")
                        ) { Text("العربية (RTL)") }
                        SegmentedButton(
                            selected = settings.language == AppLanguage.ENGLISH,
                            onClick = { viewModel.setLanguage(AppLanguage.ENGLISH) },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            modifier = Modifier.testTag("lang_english_button")
                        ) { Text("English (LTR)") }
                    }
                }
            }
        }

        // Separated Repository Settings
        item {
            SectionHeader(title = if (isArabic) "فصل المستودعين (قرار معماري)" else "Repository Separation")
            EditorialCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column {
                        Text(if (isArabic) "1. مستودع مكتبة المهارات (R-sillk)" else "1. Skills Library Repo (R-sillk)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (libraryRepo?.owner.isNullOrBlank()) "غير مضبوط" else "${libraryRepo?.owner}/${libraryRepo?.repoName}",
                            style = CodeTextStyle, color = BurntBrown
                        )
                    }
                    Column {
                        Text(if (isArabic) "2. مستودع التطبيق والتحديثات (R-sillk-apk)" else "2. App Updates Repo (R-sillk-apk)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (appRepo?.owner.isNullOrBlank()) "غير مضبوط" else "${appRepo?.owner}/${appRepo?.repoName}",
                            style = CodeTextStyle, color = BurntBrown
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenGitHub, modifier = Modifier.weight(1f).height(48.dp)) {
                            Icon(Icons.Rounded.CloudSync, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "إعداد R-sillk" else "GitHub Sync")
                        }
                        OutlinedButton(onClick = onOpenUpdates, modifier = Modifier.weight(1f).height(48.dp)) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isArabic) "التحديثات" else "Updates")
                        }
                    }
                }
            }
        }

        // Offline Sync Policy
        item {
            EditorialCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (isArabic) "سياسة المزامنة في الخلفية" else "Background Sync Policy", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (isArabic) "استئناف الطابور تلقائياً عند الاتصال" else "Auto-resume offline queue", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = settings.autoBackgroundSync, onCheckedChange = { viewModel.setAutoSync(it) })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (isArabic) "عبر Wi-Fi فقط" else "Wi-Fi only", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = settings.wifiOnlySync, onCheckedChange = { viewModel.setWifiOnly(it) })
                    }
                }
            }
        }

        // Local Backups
        item {
            EditorialCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, tint = BurntBrown)
                        Text(if (isArabic) "النسخ الاحتياطي المحلي" else "Local Backups", style = MaterialTheme.typography.titleMedium)
                    }
                    Button(
                        onClick = { viewModel.createManualBackup() },
                        colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(if (isArabic) "إنشاء نسخة احتياطية الآن" else "Create Backup Now")
                    }
                }
            }
        }

        items(backups, key = { it.name }) { file ->
            EditorialCard {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(file.name, style = CodeTextStyle)
                    Text("${TimeUtils.formatBytes(file.length())} • ${TimeUtils.formatDateTime(file.lastModified(), isArabic)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
