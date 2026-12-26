package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.example.core.common.Hashing
import com.example.core.network.GitHubClientFactory
import com.example.domain.model.AppRelease
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class UpdateVerificationResult(
    val valid: Boolean,
    val message: String,
    val apkFile: File? = null
)

/**
 * Downloads APK updates from R-sillk-apk releases, verifies SHA-256, packageName, versionCode,
 * and signing certificate match against the installed app, then launches Android's official installer.
 */
class AppUpdateManager(private val context: Context) {

    fun currentVersionCode(): Long {
        val info = packageInfo()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }

    fun currentVersionName(): String = packageInfo().versionName ?: "1.0"

    suspend fun downloadAndVerify(
        release: AppRelease,
        token: String?,
        onProgress: (Float) -> Unit
    ): UpdateVerificationResult = withContext(Dispatchers.IO) {
        if (release.downloadUrl.isBlank()) {
            return@withContext UpdateVerificationResult(false, "رابط تحميل ملف APK غير متوفر في هذا الإصدار.")
        }
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeFileName = release.apkAsset.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "update.apk" }
        val target = File(updatesDir, safeFileName)
        if (target.exists()) target.delete()

        val auth = GitHubClientFactory.bearerOrNull(token)
        val res = GitHubClientFactory.api.downloadFile(auth, release.downloadUrl)
        if (!res.isSuccessful) {
            return@withContext UpdateVerificationResult(false, "فشل تنزيل التحديث (HTTP ${res.code()}).")
        }
        val body = res.body() ?: return@withContext UpdateVerificationResult(false, "استجابة التنزيل فارغة.")
        val total = body.contentLength().takeIf { it > 0L } ?: release.sizeBytes

        body.byteStream().use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(16 * 1024)
                var downloaded = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    if (total > 0L) {
                        onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
        }
        onProgress(1f)

        // 1. Verify SHA-256 if provided
        if (release.sha256.isNotBlank()) {
            val actualHash = Hashing.sha256(target.readBytes())
            if (!actualHash.equals(release.sha256.trim(), ignoreCase = true)) {
                target.delete()
                return@withContext UpdateVerificationResult(
                    false,
                    "فشل التحقق من بصمة SHA-256؛ تم حذف الملف حفاظاً على الأمان."
                )
            }
        }

        // 2. Verify packageName, versionCode, and signing certificate match installed app
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archiveInfo = pm.getPackageArchiveInfo(target.absolutePath, flags)
        if (archiveInfo == null) {
            target.delete()
            return@withContext UpdateVerificationResult(false, "ملف APK تالف أو غير صالح.")
        }
        if (archiveInfo.packageName != context.packageName) {
            target.delete()
            return@withContext UpdateVerificationResult(
                false,
                "اسم الحزمة (${archiveInfo.packageName}) لا يطابق التطبيق المثبت."
            )
        }
        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }
        if (archiveVersionCode <= currentVersionCode()) {
            target.delete()
            return@withContext UpdateVerificationResult(
                false,
                "رقم الإصدار داخل الملف ($archiveVersionCode) ليس أحدث من المثبت (${currentVersionCode()})."
            )
        }

        val installedSigs = extractSignatures(packageInfoWithSigs())
        val archiveSigs = extractSignatures(archiveInfo)
        if (installedSigs.isEmpty() || archiveSigs.isEmpty() || installedSigs.intersect(archiveSigs).isEmpty()) {
            target.delete()
            return@withContext UpdateVerificationResult(
                false,
                "شهادة توقيع APK لا تطابق شهادة التطبيق المثبت؛ رُفض التثبيت."
            )
        }

        UpdateVerificationResult(
            valid = true,
            message = "تم التحقق من سلامة الملف وبصمته وتوقيعه بنجاح.",
            apkFile = target
        )
    }

    fun launchSystemInstaller(apkFile: File): Boolean {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun packageInfo(): PackageInfo =
        context.packageManager.getPackageInfo(context.packageName, 0)

    private fun packageInfoWithSigs(): PackageInfo {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        return context.packageManager.getPackageInfo(context.packageName, flags)
    }

    private fun extractSignatures(info: PackageInfo): Set<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            val sigs = if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
            sigs.map { Hashing.sha256(it.toByteArray()) }.toSet()
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.map { Hashing.sha256(it.toByteArray()) }?.toSet() ?: emptySet()
        }
    }
}
