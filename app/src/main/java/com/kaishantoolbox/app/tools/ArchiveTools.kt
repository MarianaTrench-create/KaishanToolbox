package com.kaishantoolbox.app.tools

import com.github.junrar.Junrar
import com.kaishantoolbox.app.core.ArchivePathPolicy
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

enum class ArchiveFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
) {
    ZIP("ZIP（支持密码）", "zip", "application/zip"),
    SEVEN_Z("7Z（支持密码）", "7z", "application/x-7z-compressed"),
    TAR("TAR", "tar", "application/x-tar"),
    TAR_GZ("TAR.GZ", "tar.gz", "application/gzip"),
    GZIP("GZIP（单文件）", "gz", "application/gzip"),
}

object ArchiveTools {
    private const val MAX_ENTRIES = 5000

    fun create(
        files: List<Pair<String, File>>,
        output: File,
        format: ArchiveFormat,
        password: String? = null,
    ): File {
        require(files.isNotEmpty()) { "请先选择要打包的文件" }
        output.parentFile?.mkdirs()
        val secret = password?.takeIf { it.isNotBlank() }
        when (format) {
            ArchiveFormat.ZIP -> createZip(files, output, secret)
            ArchiveFormat.SEVEN_Z -> createSevenZ(files, output, secret)
            ArchiveFormat.TAR -> createTar(files, output, gzip = false)
            ArchiveFormat.TAR_GZ -> createTar(files, output, gzip = true)
            ArchiveFormat.GZIP -> {
                require(files.size == 1) { "GZIP 一次只能打包一个文件；多个文件请选择 TAR.GZ 或 ZIP" }
                val (entryName, input) = files.first()
                check(ArchivePathPolicy.sanitize(entryName) != null) { "文件名不安全" }
                output.outputStream().use { raw ->
                    GZIPOutputStream(raw).use { gzip ->
                        input.inputStream().use { it.copyTo(gzip) }
                    }
                }
            }
        }
        return output
    }

    fun extract(
        input: File,
        destination: File,
        password: String? = null,
    ): Int {
        destination.mkdirs()
        val secret = password?.takeIf { it.isNotBlank() }
        val name = input.name.lowercase()
        when {
            name.endsWith(".zip") -> extractZip(input, destination, secret)
            name.endsWith(".7z") -> extractSevenZ(input, destination, secret)
            name.endsWith(".tar.gz") || name.endsWith(".tgz") -> extractTar(input, destination, gzip = true)
            name.endsWith(".tar") -> extractTar(input, destination, gzip = false)
            name.endsWith(".gz") -> extractGzip(input, destination)
            name.endsWith(".rar") -> extractRar(input, destination, secret)
            else -> error("无法识别压缩格式：${input.name}")
        }
        return destination.walkTopDown().count { it.isFile }
    }

    private fun createZip(files: List<Pair<String, File>>, output: File, password: String?) {
        if (output.exists()) output.delete()
        val zip = ZipFile(output, password?.toCharArray())
        files.forEach { (entryName, input) ->
            val safeName = ArchivePathPolicy.sanitize(entryName) ?: error("文件名不安全：$entryName")
            val parameters = ZipParameters().apply {
                compressionMethod = CompressionMethod.DEFLATE
                fileNameInZip = safeName
                if (password != null) {
                    isEncryptFiles = true
                    encryptionMethod = EncryptionMethod.AES
                    aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                }
            }
            zip.addFile(input, parameters)
        }
    }

    private fun createSevenZ(files: List<Pair<String, File>>, output: File, password: String?) {
        if (output.exists()) output.delete()
        val sevenZ = if (password != null) SevenZOutputFile(output, password.toCharArray()) else SevenZOutputFile(output)
        sevenZ.use { archive ->
            files.forEach { (entryName, input) ->
                val safeName = ArchivePathPolicy.sanitize(entryName) ?: error("文件名不安全：$entryName")
                val entry = SevenZArchiveEntry().apply {
                    name = safeName
                    size = input.length()
                }
                archive.putArchiveEntry(entry)
                input.inputStream().use { stream -> archive.write(stream) }
                archive.closeArchiveEntry()
            }
            archive.finish()
        }
    }

    private fun createTar(files: List<Pair<String, File>>, output: File, gzip: Boolean) {
        output.outputStream().use { raw ->
            val buffered = BufferedOutputStream(raw)
            val compressed = if (gzip) GzipCompressorOutputStream(buffered) else buffered
            TarArchiveOutputStream(compressed).use { tar ->
                tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                files.forEach { (entryName, input) ->
                    val safeName = ArchivePathPolicy.sanitize(entryName) ?: error("文件名不安全：$entryName")
                    val entry = TarArchiveEntry(safeName).apply { size = input.length() }
                    tar.putArchiveEntry(entry)
                    input.inputStream().use { stream -> stream.copyTo(tar) }
                    tar.closeArchiveEntry()
                }
                tar.finish()
            }
        }
    }

    private fun extractZip(input: File, destination: File, password: String?) {
        val zip = ZipFile(input, password?.toCharArray())
        val headers = zip.fileHeaders
        require(headers.size <= MAX_ENTRIES) { "压缩包条目过多，已拒绝解压" }
        headers.forEach { header ->
            val name = header.fileName
            if (!header.isDirectory && ArchivePathPolicy.sanitize(name) == null) {
                error("压缩包包含越界路径，已拒绝解压：$name")
            }
        }
        zip.extractAll(destination.absolutePath)
    }

    private fun extractSevenZ(input: File, destination: File, password: String?) {
        val archive = if (password != null) SevenZFile(input, password.toCharArray()) else SevenZFile(input)
        archive.use { sevenZ ->
            var entries = 0
            while (true) {
                val entry = sevenZ.nextEntry ?: break
                entries++
                require(entries <= MAX_ENTRIES) { "压缩包条目过多，已拒绝解压" }
                val safeName = ArchivePathPolicy.sanitize(entry.name)
                    ?: error("压缩包包含越界路径，已拒绝解压：${entry.name}")
                val target = File(destination, safeName)
                if (entry.isDirectory) {
                    target.mkdirs()
                    continue
                }
                target.parentFile?.mkdirs()
                target.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = sevenZ.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                }
            }
        }
    }

    private fun extractTar(input: File, destination: File, gzip: Boolean) {
        input.inputStream().buffered().use { raw ->
            val decoded = if (gzip) GzipCompressorInputStream(raw) else raw
            TarArchiveInputStream(decoded).use { tar ->
                var entries = 0
                while (true) {
                    val entry = tar.nextEntry ?: break
                    entries++
                    require(entries <= MAX_ENTRIES) { "压缩包条目过多，已拒绝解压" }
                    val safeName = ArchivePathPolicy.sanitize(entry.name)
                        ?: error("压缩包包含越界路径，已拒绝解压：${entry.name}")
                    val target = File(destination, safeName)
                    if (entry.isDirectory) {
                        target.mkdirs()
                        continue
                    }
                    target.parentFile?.mkdirs()
                    target.outputStream().use { output -> tar.copyTo(output) }
                }
            }
        }
    }

    private fun extractGzip(input: File, destination: File) {
        val baseName = input.name.removeSuffix(".gz").removeSuffix(".GZ").ifBlank { "extracted.bin" }
        val safeName = ArchivePathPolicy.sanitize(baseName) ?: "extracted.bin"
        val target = File(destination, safeName)
        GZIPInputStream(BufferedInputStream(input.inputStream())).use { gzip ->
            target.outputStream().use { output -> gzip.copyTo(output) }
        }
    }

    private fun extractRar(input: File, destination: File, password: String?) {
        val contents = Junrar.getContentsDescription(input)
        require(contents.size <= MAX_ENTRIES) { "压缩包条目过多，已拒绝解压" }
        contents.forEach { item ->
            if (ArchivePathPolicy.sanitize(item.path) == null) {
                error("压缩包包含越界路径，已拒绝解压：${item.path}")
            }
        }
        if (password != null) {
            Junrar.extract(input, destination, password)
        } else {
            Junrar.extract(input, destination)
        }
    }
}

