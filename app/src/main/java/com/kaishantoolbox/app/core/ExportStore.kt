package com.kaishantoolbox.app.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream

data class ExportedFile(
    val uri: Uri,
    val displayName: String,
    val relativePath: String,
)

object ExportStore {
    private const val DOWNLOAD_FOLDER = "KaishanToolbox"
    private const val CAMERA_FOLDER = "camera"

    fun workDir(context: Context): File =
        File(context.cacheDir, "work").apply { mkdirs() }

    fun newWorkFile(context: Context, prefix: String, extension: String): File {
        val cleanExt = extension.trimStart('.')
        return File(workDir(context), "${prefix}_${System.currentTimeMillis()}.$cleanExt")
    }

    fun newWorkDir(context: Context, prefix: String): File =
        File(workDir(context), "${prefix}_${System.currentTimeMillis()}").apply { mkdirs() }

    fun displayName(context: Context, uri: Uri, fallback: String): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) {
                        val value = cursor.getString(index)
                        if (!value.isNullOrBlank()) return value
                    }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: fallback
    }

    fun copyUriToFile(context: Context, uri: Uri, target: File): File {
        target.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: error("无法读取所选文件")
        return target
    }

    fun copyUriToWorkFile(
        context: Context,
        uri: Uri,
        prefix: String = "import",
        fallbackName: String = "file.bin",
    ): File {
        val name = displayName(context, uri, fallbackName)
        val extension = name.substringAfterLast('.', "").ifBlank { "bin" }
        val safeName = name.replace(Regex("""[\\/:*?"<>|]"""), "_")
        return copyUriToFile(context, uri, File(workDir(context), "${prefix}_${System.currentTimeMillis()}_$safeName"))
    }

    fun createCameraFile(context: Context): File {
        val dir = File(context.cacheDir, CAMERA_FOLDER).apply { mkdirs() }
        return File(dir, "photo_${System.currentTimeMillis()}.jpg")
    }

    fun cameraUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    fun saveBytes(
        context: Context,
        displayName: String,
        mimeType: String,
        bytes: ByteArray,
    ): ExportedFile {
        val finalName = uniqueName(displayName)
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_FOLDER"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, finalName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("无法在下载目录创建文件")
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error("无法写入下载目录")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (error: Throwable) {
            resolver.delete(uri, null, null)
            throw error
        }
        return ExportedFile(uri, finalName, "$DOWNLOAD_FOLDER/$finalName")
    }

    fun saveFile(
        context: Context,
        source: File,
        displayName: String = source.name,
        mimeType: String = "application/octet-stream",
    ): ExportedFile {
        val finalName = uniqueName(displayName)
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_FOLDER"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, finalName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: error("无法在下载目录创建文件")
        try {
            source.inputStream().use { input ->
                resolver.openOutputStream(uri)?.use { output -> input.copyTo(output) }
                    ?: error("无法写入下载目录")
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (error: Throwable) {
            resolver.delete(uri, null, null)
            throw error
        }
        return ExportedFile(uri, finalName, "$DOWNLOAD_FOLDER/$finalName")
    }

    fun publishDirectory(
        context: Context,
        directory: File,
        targetFolder: String,
    ): Pair<Int, String> {
        val safeFolder = targetFolder.replace(Regex("""[\\/:*?"<>|]"""), "_")
        var count = 0
        directory.walkTopDown().filter { it.isFile }.forEach { file ->
            val relative = file.relativeTo(directory).invariantSeparatorsPath
            val safeRelative = ArchivePathPolicy.sanitize(relative)
                ?: error("输出目录中的文件路径不安全：$relative")
            val parent = safeRelative.substringBeforeLast('/', "")
            val name = safeRelative.substringAfterLast('/')
            val relativePath = buildString {
                append(Environment.DIRECTORY_DOWNLOADS)
                append('/').append(DOWNLOAD_FOLDER)
                append('/').append(safeFolder)
                if (parent.isNotEmpty()) append('/').append(parent)
            }
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, uniqueName(name))
                put(MediaStore.Downloads.MIME_TYPE, mimeTypeFor(name))
                put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("无法创建输出文件：$name")
            try {
                file.inputStream().use { input ->
                    resolver.openOutputStream(uri)?.use { output -> input.copyTo(output) }
                        ?: error("无法写入输出文件：$name")
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                count++
            } catch (error: Throwable) {
                resolver.delete(uri, null, null)
                throw error
            }
        }
        return count to "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOAD_FOLDER/$safeFolder"
    }

    fun share(context: Context, uri: Uri, mimeType: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享或发送"))
    }

    fun open(context: Context, uri: Uri, mimeType: String) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "选择打开方式"))
    }

    fun mimeTypeFor(fileName: String): String =
        when (fileName.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "tif", "tiff" -> "image/tiff"
            "heic", "heif" -> "image/heif"
            "avif" -> "image/avif"
            "pdf" -> "application/pdf"
            "txt" -> "text/plain"
            "zip" -> "application/zip"
            "7z" -> "application/x-7z-compressed"
            "rar" -> "application/vnd.rar"
            "tar" -> "application/x-tar"
            "gz", "gzip" -> "application/gzip"
            "mp4" -> "video/mp4"
            else -> "application/octet-stream"
        }

    fun readBytes(context: Context, uri: Uri): ByteArray =
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("无法读取所选文件")

    fun deleteTreeQuietly(file: File) {
        runCatching { file.deleteRecursively() }
    }

    private fun uniqueName(name: String): String {
        if (name.isBlank()) return "output_${System.currentTimeMillis()}"
        return name.replace(Regex("""[\\/:*?"<>|\u0000]"""), "_")
    }
}

