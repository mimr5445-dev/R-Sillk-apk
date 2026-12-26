package com.example.features.skill_guide

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.core.files.ZipSecurityEngine
import com.example.data.local.SkillAuthoringGuideContent
import com.example.ui.MainViewModel
import com.example.ui.components.EditorialCard
import com.example.ui.theme.BurntBrown
import com.example.ui.theme.CodeTextStyle

@Composable
fun SkillGuideScreen(
    viewModel: MainViewModel,
    isArabic: Boolean
) {
    val guideMarkdown = remember { SkillAuthoringGuideContent.buildMarkdown() }
    val clipboard = LocalClipboardManager.current

    val saveMd = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri ->
        if (uri != null) {
            viewModel.exportToUri(uri, guideMarkdown.toByteArray(Charsets.UTF_8), "تم تنزيل دليل إنشاء المهارات للوكلاء.")
        }
    }
    val saveZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            val zipBytes = ZipSecurityEngine.packToZipBytes(
                listOf("docs/AGENT_GUIDE.md" to guideMarkdown.toByteArray(Charsets.UTF_8))
            )
            viewModel.exportToUri(uri, zipBytes, "تم تنزيل حزمة ZIP لدليل الوكلاء.")
        }
    }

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
                    Text(
                        text = if (isArabic) "دليل إنشاء المهارات للوكلاء (Skill Authoring Guide)" else "Skill Authoring Guide for AI Agents",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = if (isArabic)
                            "انسخ أو نزّل هذا الدليل وأعطه لأي نموذج أو وكيل برمجة لكي ينتج حزمة مهارة قياسية متوافقة مع R-Sillk دون خلطها بملفات بناء التطبيق أو إدارة المستودع."
                        else
                            "Copy or download this guide for any LLM or agent so it outputs a clean, R-Sillk-compatible Agent Skills package.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { clipboard.setText(AnnotatedString(guideMarkdown)) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("copy_guide_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = BurntBrown),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isArabic) "نسخ الدليل" else "Copy MD")
                        }
                        OutlinedButton(
                            onClick = { saveMd.launch("R-Sillk-AGENT_GUIDE.md") },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("AGENT_GUIDE.md")
                        }
                    }
                    OutlinedButton(
                        onClick = { saveZip.launch("R-Sillk-Agent-Guide.zip") },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isArabic) "تنزيل الدليل كحزمة ZIP (v${SkillAuthoringGuideContent.GUIDE_VERSION})" else "Download Guide ZIP")
                    }
                }
            }
        }
        item {
            EditorialCard {
                Text(
                    text = guideMarkdown,
                    style = CodeTextStyle,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}
