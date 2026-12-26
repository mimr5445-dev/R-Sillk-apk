package com.example.features.updates

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.common.TimeUtils
import com.example.domain.model.GitHubRepository
import com.example.ui.MainViewModel
import com.example.ui.components.EditorialCard
import com.example.ui.theme.BurntBrown
import com.example.ui.theme.CodeTextStyle
import com.example.ui.theme.SemanticSuccess

@Composable
fun AppUpdatesScreen(
    viewModel: MainViewModel,
    appRepo: GitHubRepository?,
    isArabic: Boolean
) {
    val latest by viewModel.latestRelease.collectAsState()
    val statusMsg by viewModel.updateStatusMsg.collectAsState()
    val progress by viewModel.updateProgress.collectAsState()
    val verifiedApk by viewModel.verifiedApk.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()

    val curName = viewModel.repository.updateManager.currentVersionName()
    val curCode = viewModel.repository.updateManager.currentVersionCode()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            EditorialCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isArabic) "تحديثات تطبيق R-Sillk" else "R-Sillk App Updates", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (isArabic) "الإصدار الحالي المثبت: $curName (versionCode: $curCode)" else "Installed: $curName (versionCode: $curCode)",
                        style = CodeTextStyle,
                        color = BurntBrown
                    )
                    Text(
                        text = if (appRepo == null || appRepo.owner.isBlank())
                            "مستودع R-sillk-apk غير مضبوط بعد. أضف اسم المالك من الإعدادات أو مركز GitHub."
                        else
                            "المصدر الحصري: ${appRepo.owner}/${appRepo.repoName} (GitHub Releases)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { viewModel.checkAppUpdates() },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("check_updates_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "فحص أحدث إصدار" else "Check for Updates")
                    }
                    if (isBusy) {
                        LinearProgressIndicator(
                            progress = { if (progress > 0f) progress else 0.3f },
                            modifier = Modifier.fillMaxWidth(),
                            color = BurntBrown
                        )
                    }
                    if (statusMsg.isNotBlank()) {
                        Text(statusMsg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        val release = latest
        if (release != null) {
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${release.versionName} (${release.releaseTag})", style = MaterialTheme.typography.titleMedium)
                        Text("versionCode: ${release.versionCode} • ${TimeUtils.formatBytes(release.sizeBytes)}", style = CodeTextStyle)
                        if (release.publishedAt.isNotBlank()) {
                            Text("تاريخ الإصدار: ${release.publishedAt}", style = MaterialTheme.typography.labelSmall)
                        }
                        if (release.releaseNotes.isNotBlank()) {
                            Text(release.releaseNotes, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (release.sha256.isNotBlank()) {
                            Text("SHA-256: ${release.sha256.take(24)}...", style = CodeTextStyle, color = BurntBrown)
                        }
                        OutlinedButton(
                            onClick = { viewModel.downloadAndVerifyUpdate(release) },
                            enabled = !isBusy && release.versionCode > curCode,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isArabic) "تنزيل والتحقق الأمني" else "Download & Verify")
                        }
                        if (verifiedApk != null) {
                            Button(
                                onClick = { viewModel.launchInstaller() },
                                colors = ButtonDefaults.buttonColors(containerColor = SemanticSuccess),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isArabic) "بدء التثبيت الرسمي عبر Android" else "Install via Android")
                            }
                        }
                    }
                }
            }
        }

        item {
            EditorialCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = BurntBrown)
                    Text(if (isArabic) "شروط التحقق الإلزامية قبل التثبيت" else "Mandatory Update Verification", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (isArabic) "• تطابق اسم الحزمة (packageName)\n• versionCode أحدث من المثبت\n• مطابقة بصمة SHA-256 عند توفرها\n• تطابق شهادة توقيع التطبيق"
                        else "• Matching packageName\n• Higher versionCode\n• SHA-256 checksum match\n• Matching signing certificate",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
