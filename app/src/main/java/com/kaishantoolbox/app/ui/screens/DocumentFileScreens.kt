package com.kaishantoolbox.app.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kaishantoolbox.app.core.BatchNamer
import com.kaishantoolbox.app.core.ExportStore
import com.kaishantoolbox.app.core.ExportedFile
import com.kaishantoolbox.app.tools.ArchiveFormat
import com.kaishantoolbox.app.tools.ArchiveTools
import com.kaishantoolbox.app.tools.ImageFormat
import com.kaishantoolbox.app.tools.ImageLoader
import com.kaishantoolbox.app.tools.ImageTools
import com.kaishantoolbox.app.tools.MlKitTools
import com.kaishantoolbox.app.tools.OfficeTools
import com.kaishantoolbox.app.ui.components.ChoiceChips
import com.kaishantoolbox.app.ui.components.ExportActions
import com.kaishantoolbox.app.ui.components.InfoText
import com.kaishantoolbox.app.ui.components.PrimaryButton
import com.kaishantoolbox.app.ui.components.ProgressPanel
import com.kaishantoolbox.app.ui.components.SecondaryButton
import com.kaishantoolbox.app.ui.components.SectionCard
import com.kaishantoolbox.app.ui.components.ToolScreen
import com.kaishantoolbox.app.ui.components.rememberMultipleFilePicker
import com.kaishantoolbox.app.ui.components.rememberSingleFilePicker
import com.kaishantoolbox.app.ui.components.rememberToolTaskState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun OfficeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var inputFile by remember { mutableStateOf<File?>(null) }
    var inputName by remember { mutableStateOf("") }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }

    val picker = rememberSingleFilePicker { uri ->
        state.runIo("正在读取文档…") {
            val name = ExportStore.displayName(context, uri, "document.docx")
            val file = ExportStore.copyUriToWorkFile(context, uri, "office", "document.bin")
            withContext(Dispatchers.Main) {
                inputFile = file
                inputName = name
                exported = null
            }
            "已选择 $name"
        }
    }

    ToolScreen(
        title = "Office 转 PDF",
        subtitle = "Apache POI Android 读取 · PDFBox 输出",
        onBack = onBack,
    ) {
        SectionCard(title = "选择文档") {
            PrimaryButton(
                "选择 TXT / HTML / DOCX / XLSX / PPTX",
                onClick = { picker.launch(arrayOf("*/*")) },
                modifier = Modifier.fillMaxWidth(),
            )
            InfoText(if (inputName.isBlank()) "尚未选择文件" else inputName)
            InfoText("保留主要文字、段落与表格文本；复杂排版、图片、图表和动画不会完整保留。")
        }
        SectionCard(title = "转换为 PDF") {
            PrimaryButton(
                "开始转换",
                onClick = {
                    val file = inputFile ?: return@PrimaryButton
                    state.runIo("正在解析 $inputName 并排版 PDF…") {
                        val output = ExportStore.newWorkFile(context, "office", "pdf")
                        OfficeTools.convert(context, file, inputName, output)
                        val saved = ExportStore.saveFile(
                            context,
                            output,
                            "${inputName.substringBeforeLast('.').ifBlank { "文档" }}.pdf",
                            "application/pdf",
                        )
                        withContext(Dispatchers.Main) { exported = saved }
                        "转换完成：${output.length() / 1024} KB，已保存到下载目录"
                    }
                },
                enabled = inputFile != null && !state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
            ExportActions(exported, "application/pdf")
        }
        ProgressPanel(state)
    }
}

@Composable
fun ArchiveScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var modeIndex by remember { mutableIntStateOf(0) }
    var formatIndex by remember { mutableIntStateOf(0) }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var password by remember { mutableStateOf("") }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var exportedMime by remember { mutableStateOf("application/zip") }
    val formats = ArchiveFormat.entries
    val modeOptions = listOf("创建压缩包", "解压文件")

    val createPicker = rememberMultipleFilePicker { uris ->
        selectedUris = uris
        exported = null
        state.reset("已选择 ${uris.size} 个文件")
    }
    val extractPicker = rememberSingleFilePicker { uri ->
        selectedUris = listOf(uri)
        exported = null
        state.reset("已选择 ${ExportStore.displayName(context, uri, "压缩包")}")
    }

    ToolScreen(
        title = "压缩与解压",
        subtitle = "Zip4j · Commons Compress · Junrar · 路径越界防护",
        onBack = onBack,
    ) {
        SectionCard(title = "操作") {
            ChoiceChips(
                options = modeOptions,
                selectedIndex = modeIndex,
                onSelected = {
                    modeIndex = it
                    selectedUris = emptyList()
                    exported = null
                    state.reset()
                },
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码（ZIP/7Z/RAR 可用；普通打包可留空）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (modeIndex == 0) {
            SectionCard(title = "创建压缩包") {
                ChoiceChips(
                    options = formats.map { it.label },
                    selectedIndex = formatIndex,
                    onSelected = { formatIndex = it },
                )
                InfoText("ZIP 和 7Z 创建时支持密码；GZIP 仅支持单个文件，多个文件请用 TAR.GZ 或 ZIP。")
                PrimaryButton(
                    "选择要打包的文件",
                    onClick = { createPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                )
                InfoText(if (selectedUris.isEmpty()) "尚未选择文件" else "已选择 ${selectedUris.size} 个文件")
                PrimaryButton(
                    "创建压缩包",
                    onClick = {
                        val format = formats[formatIndex]
                        state.runIo("正在创建 ${format.label}…") {
                            val staging = ExportStore.newWorkDir(context, "archive_stage")
                            val entries = mutableListOf<Pair<String, File>>()
                            val usedNames = mutableSetOf<String>()
                            selectedUris.forEachIndexed { index, uri ->
                                val rawName = ExportStore.displayName(context, uri, "file_${index + 1}.bin")
                                var safeName = rawName.replace(Regex("""[\\/:*?"<>|\u0000]"""), "_")
                                if (safeName.isBlank()) safeName = "file_${index + 1}.bin"
                                var unique = safeName
                                var suffix = 1
                                while (!usedNames.add(unique)) {
                                    val dot = safeName.lastIndexOf('.')
                                    unique = if (dot > 0) {
                                        "${safeName.substring(0, dot)}_${suffix++}${safeName.substring(dot)}"
                                    } else {
                                        "${safeName}_${suffix++}"
                                    }
                                }
                                val file = ExportStore.copyUriToFile(context, uri, File(staging, unique))
                                entries += unique to file
                            }
                            val output = ExportStore.newWorkFile(context, "archive", format.extension)
                            ArchiveTools.create(entries, output, format, password.takeIf { it.isNotBlank() })
                            val downloadName = if (format == ArchiveFormat.GZIP) {
                                "${entries.first().first}.gz"
                            } else {
                                "压缩包_${System.currentTimeMillis()}.${format.extension}"
                            }
                            val saved = ExportStore.saveFile(
                                context,
                                output,
                                downloadName,
                                format.mimeType,
                            )
                            withContext(Dispatchers.Main) {
                                exported = saved
                                exportedMime = format.mimeType
                            }
                            "已保存 ${saved.displayName}（${output.length() / 1024} KB）到下载目录"
                        }
                    },
                    enabled = selectedUris.isNotEmpty() && !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            SectionCard(title = "解压文件") {
                PrimaryButton(
                    "选择 ZIP / 7Z / RAR / TAR / TAR.GZ / GZ",
                    onClick = { extractPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                )
                InfoText(
                    if (selectedUris.isEmpty()) "尚未选择压缩包"
                    else "已选择 ${selectedUris.firstOrNull()?.let { ExportStore.displayName(context, it, "压缩包") }}",
                )
                PrimaryButton(
                    "解压到下载目录",
                    onClick = {
                        val uri = selectedUris.firstOrNull() ?: return@PrimaryButton
                        state.runIo("正在校验路径并解压…") {
                            val input = ExportStore.copyUriToWorkFile(context, uri, "extract", "archive.bin")
                            val baseName = ExportStore.displayName(context, uri, "压缩包")
                                .substringBeforeLast('.')
                                .replace(Regex("""[\\/:*?"<>|\u0000]"""), "_")
                            val destination = ExportStore.newWorkDir(context, "extracted")
                            val count = ArchiveTools.extract(
                                input,
                                destination,
                                password.takeIf { it.isNotBlank() },
                            )
                            require(count > 0) { "压缩包中没有可解压的文件" }
                            val (published, path) = ExportStore.publishDirectory(
                                context,
                                destination,
                                "解压_${baseName}_${System.currentTimeMillis()}",
                            )
                            "已安全解压 $published 个文件到 下载/$path"
                        }
                    },
                    enabled = selectedUris.isNotEmpty() && !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                InfoText("解压前会检查所有条目路径，包含 ../ 或绝对路径的压缩包会被拒绝。")
            }
        }
        ExportActions(exported, exportedMime)
        ProgressPanel(state)
    }
}

@Composable
fun BatchScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var operationIndex by remember { mutableIntStateOf(0) }
    var targetKb by remember { mutableStateOf("200") }
    var prefix by remember { mutableStateOf("作业") }
    var startNumber by remember { mutableStateOf("1") }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var exportedMime by remember { mutableStateOf("image/jpeg") }
    val operations = listOf("批量压缩", "批量转 WebP", "批量 OCR", "批量重命名")

    val picker = rememberMultipleFilePicker { uris ->
        selectedUris = uris
        exported = null
        state.reset("已选择 ${uris.size} 张图片")
    }

    ToolScreen(
        title = "批量处理",
        subtitle = "批量压缩 · 转换 · OCR · 顺序重命名",
        onBack = onBack,
    ) {
        SectionCard(title = "选择图片与任务") {
            PrimaryButton(
                "选择多张图片",
                onClick = { picker.launch(arrayOf("image/*")) },
                modifier = Modifier.fillMaxWidth(),
            )
            InfoText(if (selectedUris.isEmpty()) "尚未选择图片" else "已选择 ${selectedUris.size} 张图片")
            ChoiceChips(
                options = operations,
                selectedIndex = operationIndex,
                onSelected = { operationIndex = it },
            )
            when (operationIndex) {
                0 -> OutlinedTextField(
                    value = targetKb,
                    onValueChange = { targetKb = it.filter(Char::isDigit) },
                    label = { Text("每张目标大小 KB") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                3 -> {
                    OutlinedTextField(
                        value = prefix,
                        onValueChange = { prefix = it },
                        label = { Text("统一前缀") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = startNumber,
                        onValueChange = { startNumber = it.filter(Char::isDigit) },
                        label = { Text("起始序号") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            InfoText("所有批量操作都会把结果保存为新文件到下载目录，不覆盖原文件。")
            PrimaryButton(
                "开始${operations[operationIndex]}",
                onClick = {
                    if (selectedUris.isEmpty()) return@PrimaryButton
                    state.runIo("正在${operations[operationIndex]}…") {
                        val count = selectedUris.size
                        val start = startNumber.toIntOrNull()?.coerceAtLeast(1) ?: 1
                        val kb = targetKb.toIntOrNull()?.coerceAtLeast(10) ?: 200
                        val completion = when (operationIndex) {
                            0 -> {
                                val names = BatchNamer.names(prefix, "jpg", count, start)
                                var last: ExportedFile? = null
                                selectedUris.forEachIndexed { index, uri ->
                                    withContext(Dispatchers.Main) { state.message = "正在压缩 ${index + 1}/$count" }
                                    val bitmap = ImageLoader.fromUri(context, uri, 4096)
                                    val bytes = ImageTools.compressToTarget(bitmap, kb)
                                    last = ExportStore.saveBytes(context, names[index], "image/jpeg", bytes)
                                }
                                withContext(Dispatchers.Main) {
                                    exported = last
                                    exportedMime = "image/jpeg"
                                }
                                "已压缩并保存 $count 张图片"
                            }
                            1 -> {
                                val names = BatchNamer.names("转换", "webp", count)
                                var last: ExportedFile? = null
                                selectedUris.forEachIndexed { index, uri ->
                                    withContext(Dispatchers.Main) { state.message = "正在转换 ${index + 1}/$count" }
                                    val bitmap = ImageLoader.fromUri(context, uri, 4096)
                                    val bytes = ImageTools.encode(bitmap, ImageFormat.WEBP, 90)
                                    last = ExportStore.saveBytes(context, names[index], "image/webp", bytes)
                                }
                                withContext(Dispatchers.Main) {
                                    exported = last
                                    exportedMime = "image/webp"
                                }
                                "已转换并保存 $count 张 WebP 图片"
                            }
                            2 -> {
                                val builder = StringBuilder()
                                selectedUris.forEachIndexed { index, uri ->
                                    withContext(Dispatchers.Main) { state.message = "正在识别 ${index + 1}/$count" }
                                    val bitmap = ImageLoader.fromUri(context, uri, 2200)
                                    val name = ExportStore.displayName(context, uri, "image_${index + 1}")
                                    val text = MlKitTools.recognizeText(bitmap)
                                    builder.append("===== $name =====\n")
                                    builder.append(text.ifBlank { "（未识别到文字）" })
                                    builder.append("\n\n")
                                }
                                val saved = ExportStore.saveBytes(
                                    context,
                                    "批量OCR_${System.currentTimeMillis()}.txt",
                                    "text/plain",
                                    builder.toString().toByteArray(Charsets.UTF_8),
                                )
                                withContext(Dispatchers.Main) {
                                    exported = saved
                                    exportedMime = "text/plain"
                                }
                                "已识别 $count 张图片并保存为一个 TXT"
                            }
                            else -> {
                                var last: ExportedFile? = null
                                val baseNames = BatchNamer.names(prefix, "file", count, start)
                                selectedUris.forEachIndexed { index, uri ->
                                    withContext(Dispatchers.Main) { state.message = "正在复制 ${index + 1}/$count" }
                                    val originalName = ExportStore.displayName(context, uri, "file_${index + 1}.bin")
                                    val extension = originalName.substringAfterLast('.', "bin").ifBlank { "bin" }
                                    val finalName = baseNames[index].removeSuffix(".file") + ".$extension"
                                    val saved = ExportStore.saveBytes(
                                        context,
                                        finalName,
                                        ExportStore.mimeTypeFor(finalName),
                                        ExportStore.readBytes(context, uri),
                                    )
                                    last = saved
                                }
                                withContext(Dispatchers.Main) {
                                    val lastMime = last?.let { ExportStore.mimeTypeFor(it.displayName) }
                                        ?: "application/octet-stream"
                                    exported = last
                                    exportedMime = lastMime
                                }
                                "已按新名称保存 $count 个副本"
                            }
                        }
                        completion
                    }
                },
                enabled = selectedUris.isNotEmpty() && !state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        ExportActions(exported, exportedMime)
        ProgressPanel(state)
    }
}

