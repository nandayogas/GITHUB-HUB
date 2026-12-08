package com.githubhub.app.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream

/** Satu file yang akan diunggah. [open] membuka stream baru setiap dipanggil. */
data class UploadFile(
    val path: String,
    val size: Long,
    val open: () -> InputStream,
)

data class ScanResult(
    val label: String,
    val files: List<UploadFile>,
    val skipped: Int,
    val totalBytes: Long,
)

sealed class UploadSource {
    data class Folder(val uri: Uri) : UploadSource()
    data class ZipExtracted(val uri: Uri) : UploadSource()
    data class ZipSingle(val uri: Uri) : UploadSource()
}

object UploadScanner {

    /** Nama folder dan file sistem yang tidak ikut diunggah. */
    val IGNORED_NAMES = setOf(".git", ".godot", ".gradle", ".idea", ".DS_Store", "Thumbs.db", "desktop.ini")

    fun scan(context: Context, source: UploadSource): ScanResult = when (source) {
        is UploadSource.Folder -> scanDocumentTree(context, source.uri)
        is UploadSource.ZipExtracted -> {
            val label = DocumentFile.fromSingleUri(context, source.uri)?.name ?: "project.zip"
            val dir = extractZip(context, source.uri)
            // Jika ZIP berisi satu folder induk, isi folder itulah yang diunggah ke root repository.
            val base = singleChildDir(dir) ?: dir
            scanFileTree(base, label)
        }
        is UploadSource.ZipSingle -> scanSingleFile(context, source.uri)
    }

    private fun scanDocumentTree(context: Context, uri: Uri): ScanResult {
        val root = DocumentFile.fromTreeUri(context, uri) ?: throw IOException("Folder tidak bisa dibuka")
        val files = mutableListOf<UploadFile>()
        var skipped = 0

        fun walk(dir: DocumentFile, prefix: String) {
            for (child in dir.listFiles()) {
                val name = child.name ?: continue
                if (name in IGNORED_NAMES) {
                    skipped++
                    continue
                }
                val path = prefix + name
                if (child.isDirectory) {
                    walk(child, "$path/")
                } else if (child.isFile) {
                    val childUri = child.uri
                    files.add(
                        UploadFile(path, child.length()) {
                            context.contentResolver.openInputStream(childUri)
                                ?: throw IOException("Tidak bisa membaca $name")
                        }
                    )
                }
            }
        }

        walk(root, "")
        return ScanResult(
            label = root.name ?: "Folder",
            files = files,
            skipped = skipped,
            totalBytes = files.sumOf { it.size },
        )
    }

    private fun scanFileTree(root: File, label: String): ScanResult {
        val files = mutableListOf<UploadFile>()
        var skipped = 0

        fun walk(dir: File, prefix: String) {
            dir.listFiles()?.forEach { child ->
                if (child.name in IGNORED_NAMES) {
                    skipped++
                    return@forEach
                }
                val path = prefix + child.name
                if (child.isDirectory) {
                    walk(child, "$path/")
                } else if (child.isFile) {
                    files.add(UploadFile(path, child.length()) { FileInputStream(child) })
                }
            }
        }

        walk(root, "")
        return ScanResult(label, files, skipped, files.sumOf { it.size })
    }

    private fun scanSingleFile(context: Context, uri: Uri): ScanResult {
        val doc = DocumentFile.fromSingleUri(context, uri) ?: throw IOException("File ZIP tidak bisa dibuka")
        val name = doc.name ?: "project.zip"
        val file = UploadFile(name, doc.length()) {
            context.contentResolver.openInputStream(uri) ?: throw IOException("Tidak bisa membaca ZIP")
        }
        return ScanResult(name, listOf(file), 0, file.size)
    }

    private fun extractZip(context: Context, uri: Uri): File {
        val root = File(context.cacheDir, "upload")
        root.deleteRecursively()
        val dir = File(root, UUID.randomUUID().toString()).apply { mkdirs() }

        val raw = context.contentResolver.openInputStream(uri) ?: throw IOException("Tidak bisa membuka ZIP")
        raw.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val parts = entry.name.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
                    // Lindungi dari path traversal (zip slip) dan lewati folder yang diabaikan.
                    val safe = parts.isNotEmpty() && parts.none { it == ".." || it in IGNORED_NAMES }
                    if (!entry.isDirectory && safe) {
                        val out = File(dir, parts.joinToString("/"))
                        out.parentFile?.mkdirs()
                        out.outputStream().use { zip.copyTo(it) }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        return dir
    }

    private fun singleChildDir(dir: File): File? {
        val children = dir.listFiles() ?: return null
        return children.singleOrNull()?.takeIf { it.isDirectory }
    }
}
