package com.example.core.files

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.documentfile.provider.DocumentFile
import com.example.core.common.Hashing
import com.example.core.common.SafePath
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Manages safe internal file storage for skill attachments inside filesDir/skills/<skillId>/
 * with strict canonical path confinement.
 */
class SkillFileStore(private val context: Context) {

    private val rootDir: File
        get() = File(context.filesDir, "skills").apply { mkdirs() }

    fun skillDir(skillId: String): File {
        val safeId = skillId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val dir = File(rootDir, safeId)
        check(SafePath.isInsideDirectory(rootDir, dir)) { "Invalid skill directory path" }
        return dir
    }

    fun writeFile(skillId: String, relativePath: String, bytes: ByteArray): Pair<String, String> {
        val clean = SafePath.sanitizeRelativePath(relativePath)
            ?: throw SecurityException("Unsafe relative path rejected: $relativePath")
        val base = skillDir(skillId).apply { mkdirs() }
        val target = File(base, clean)
        if (!SafePath.isInsideDirectory(base, target)) {
            throw SecurityException("Path escapes skill directory: $relativePath")
        }
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)
        return clean to Hashing.sha256(bytes)
    }

    fun readFile(skillId: String, relativePath: String): ByteArray? {
        val clean = SafePath.sanitizeRelativePath(relativePath) ?: return null
        val base = skillDir(skillId)
        val target = File(base, clean)
        if (!SafePath.isInsideDirectory(base, target) || !target.isFile) return null
        return target.readBytes()
    }

    fun deleteFile(skillId: String, relativePath: String): Boolean {
        val clean = SafePath.sanitizeRelativePath(relativePath) ?: return false
        val base = skillDir(skillId)
        val target = File(base, clean)
        if (!SafePath.isInsideDirectory(base, target)) return false
        return if (target.exists()) target.deleteRecursively() else false
    }

    fun renameOrMoveFile(skillId: String, oldRelative: String, newRelative: String): Boolean {
        val cleanOld = SafePath.sanitizeRelativePath(oldRelative) ?: return false
        val cleanNew = SafePath.sanitizeRelativePath(newRelative) ?: return false
        val base = skillDir(skillId)
        val src = File(base, cleanOld)
        val dst = File(base, cleanNew)
        if (!SafePath.isInsideDirectory(base, src) || !SafePath.isInsideDirectory(base, dst)) return false
        if (!src.exists()) return false
        dst.parentFile?.mkdirs()
        return src.renameTo(dst)
    }

    fun deleteSkillFolder(skillId: String) {
        val dir = skillDir(skillId)
        if (dir.exists()) dir.deleteRecursively()
    }

    fun listAllFiles(skillId: String): List<Pair<String, ByteArray>> {
        val base = skillDir(skillId)
        if (!base.exists()) return emptyList()
        return base.walkTopDown()
            .filter { it.isFile }
            .map { file ->
                val rel = file.relativeTo(base).path.replace(File.separatorChar, '/')
                rel to file.readBytes()
            }
            .sortedBy { it.first }
            .toList()
    }

    fun detectMimeType(path: String): String {
        val ext = path.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "md", "markdown" -> "text/markdown"
            "txt" -> "text/plain"
            "json" -> "application/json"
            "yaml", "yml" -> "application/x-yaml"
            "py" -> "text/x-python"
            "kt" -> "text/x-kotlin"
            "js" -> "application/javascript"
            "ts" -> "application/typescript"
            "sh" -> "text/x-sh"
            "pdf" -> "application/pdf"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
    }
}

/**
 * Hardened ZIP reader/writer protecting against Zip Slip, zip bombs (max bytes & entry count),
 * deep directory nesting, and suspicious entries. Never executes extracted files.
 */
object ZipSecurityEngine {

    const val MAX_ENTRIES = 600
    const val MAX_TOTAL_BYTES = 40L * 1024L * 1024L // 40 MB
    const val MAX_SINGLE_FILE_BYTES = 10L * 1024L * 1024L // 10 MB
    const val MAX_DEPTH = 10

    data class ExtractedZipResult(
        val entries: List<Pair<String, ByteArray>>,
        val skippedSuspicious: List<String>
    )

    fun extractSafely(inputStream: InputStream): ExtractedZipResult {
        val results = mutableListOf<Pair<String, ByteArray>>()
        val skipped = mutableListOf<String>()
        var totalBytes = 0L
        var entryCount = 0

        ZipInputStream(inputStream.buffered()).use { zis ->
            while (true) {
                val entry: ZipEntry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ENTRIES) {
                    throw SecurityException("ZIP exceeds maximum allowed entry count ($MAX_ENTRIES)")
                }
                if (entry.isDirectory) {
                    zis.closeEntry()
                    continue
                }
                val rawName = entry.name
                val cleanPath = SafePath.sanitizeRelativePath(rawName)
                if (cleanPath == null) {
                    skipped.add(rawName)
                    zis.closeEntry()
                    continue
                }
                val depth = cleanPath.count { it == '/' }
                if (depth > MAX_DEPTH) {
                    skipped.add(rawName)
                    zis.closeEntry()
                    continue
                }
                // Check Unix symlink attribute if present via ZipEntry comment/extra isn't standard in Java ZipInputStream;
                // ensure no path escape or dangerous control chars
                if (cleanPath.contains('\r') || cleanPath.contains('\n')) {
                    skipped.add(rawName)
                    zis.closeEntry()
                    continue
                }

                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var fileBytes = 0L
                while (true) {
                    val read = zis.read(buf)
                    if (read == -1) break
                    fileBytes += read
                    totalBytes += read
                    if (fileBytes > MAX_SINGLE_FILE_BYTES) {
                        throw SecurityException("File inside ZIP exceeds 10 MB limit: $cleanPath")
                    }
                    if (totalBytes > MAX_TOTAL_BYTES) {
                        throw SecurityException("Total extracted ZIP size exceeds 40 MB limit")
                    }
                    out.write(buf, 0, read)
                }
                results.add(cleanPath to out.toByteArray())
                zis.closeEntry()
            }
        }
        return ExtractedZipResult(results, skipped)
    }

    fun packToZipBytes(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out.buffered()).use { zos ->
            val seen = mutableSetOf<String>()
            for ((path, bytes) in entries) {
                val clean = SafePath.sanitizeRelativePath(path) ?: continue
                if (!seen.add(clean)) continue
                zos.putNextEntry(ZipEntry(clean))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    fun readDocumentTreeSafely(
        context: Context,
        treeUri: Uri,
        maxDepth: Int = MAX_DEPTH
    ): ExtractedZipResult {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalArgumentException("Unable to open selected folder")
        val entries = mutableListOf<Pair<String, ByteArray>>()
        val skipped = mutableListOf<String>()
        var totalBytes = 0L

        fun walk(doc: DocumentFile, prefix: String, depth: Int) {
            if (depth > maxDepth || entries.size >= MAX_ENTRIES) return
            for (child in doc.listFiles()) {
                val name = child.name ?: continue
                val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                val clean = SafePath.sanitizeRelativePath(rel)
                if (clean == null) {
                    skipped.add(rel)
                    continue
                }
                if (child.isDirectory) {
                    walk(child, clean, depth + 1)
                } else if (child.isFile) {
                    if (entries.size >= MAX_ENTRIES) {
                        skipped.add(clean)
                        continue
                    }
                    val bytes = context.contentResolver.openInputStream(child.uri)?.use { stream ->
                        val baos = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        var size = 0L
                        while (true) {
                            val r = stream.read(buf)
                            if (r == -1) break
                            size += r
                            if (size > MAX_SINGLE_FILE_BYTES || totalBytes + size > MAX_TOTAL_BYTES) {
                                skipped.add(clean)
                                return@use null
                            }
                            baos.write(buf, 0, r)
                        }
                        baos.toByteArray()
                    }
                    if (bytes != null) {
                        totalBytes += bytes.size
                        entries.add(clean to bytes)
                    }
                }
            }
        }

        walk(root, "", 0)
        return ExtractedZipResult(entries, skipped)
    }

    fun writeEntriesToDocumentTree(
        context: Context,
        treeUri: Uri,
        entries: List<Pair<String, ByteArray>>
    ): Int {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalArgumentException("Unable to open target folder")
        var written = 0
        for ((path, bytes) in entries) {
            val clean = SafePath.sanitizeRelativePath(path) ?: continue
            val parts = clean.split('/')
            var current: DocumentFile = root
            for (i in 0 until parts.lastIndex) {
                val seg = parts[i]
                current = current.findFile(seg)?.takeIf { it.isDirectory }
                    ?: current.createDirectory(seg)
                    ?: continue
            }
            val fileName = parts.last()
            current.findFile(fileName)?.delete()
            val mime = when (fileName.substringAfterLast('.', "").lowercase()) {
                "md" -> "text/markdown"
                "json" -> "application/json"
                "yaml", "yml" -> "application/x-yaml"
                "zip" -> "application/zip"
                else -> "application/octet-stream"
            }
            val target = current.createFile(mime, fileName) ?: continue
            context.contentResolver.openOutputStream(target.uri)?.use { out ->
                out.write(bytes)
                written++
            }
        }
        return written
    }
}

class LibraryBackupManager(private val context: Context) {
    private val backupDir: File
        get() = File(context.filesDir, "backups").apply { mkdirs() }

    fun saveBackupZip(label: String, zipBytes: ByteArray): File {
        val safe = label.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(backupDir, "backup_${safe}_${System.currentTimeMillis()}.zip")
        file.writeBytes(zipBytes)
        return file
    }

    fun listBackups(): List<File> =
        backupDir.listFiles { f -> f.isFile && f.extension == "zip" }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
}
