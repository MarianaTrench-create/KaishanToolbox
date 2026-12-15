package com.kaishantoolbox.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.kaishantoolbox.app.core.ExportStore
import com.kaishantoolbox.app.core.ExportedFile
import com.kaishantoolbox.app.tools.DocumentTools
import com.kaishantoolbox.app.tools.FormulaResult
import com.kaishantoolbox.app.tools.ImageLoader
import com.kaishantoolbox.app.tools.ImageTools
import com.kaishantoolbox.app.tools.OcrResult
import com.kaishantoolbox.app.tools.OcrSource
import com.kaishantoolbox.app.tools.PdfTools
import com.kaishantoolbox.app.ui.components.ChoiceChips
import com.kaishantoolbox.app.ui.components.ExportActions
import com.kaishantoolbox.app.ui.components.ImagePreview
import com.kaishantoolbox.app.ui.components.InfoText
import com.kaishantoolbox.app.ui.components.PrimaryButton
import com.kaishantoolbox.app.ui.components.ProgressPanel
import com.kaishantoolbox.app.ui.components.SecondaryButton
import com.kaishantoolbox.app.ui.components.SectionCard
import com.kaishantoolbox.app.ui.components.ToolScreen
import com.kaishantoolbox.app.ui.components.rememberCameraCapture
import com.kaishantoolbox.app.ui.components.rememberMultipleFilePicker
import com.kaishantoolbox.app.ui.components.rememberSingleFilePicker
import com.kaishantoolbox.app.ui.components.rememberToolTaskState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DocumentScanScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var pages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var mode by remember { mutableIntStateOf(1) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }

    fun addUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        state.runIo("正在检测纸张并校正…") {
            val added = mutableListOf<Bitmap>()
            uris.forEach { uri ->
                val source = ImageLoader.fromUri(context, uri, 2800)
                var processed = ImageTools.detectAndCorrectDocument(source)
                if (mode >= 1) processed = ImageTools.enhance(processed)
                if (mode == 2) processed = ImageTools.blackWhite(processed)
                added += processed
            }
            withContext(Dispatchers.Main) {
                pages = pages + added
            }
            "已添加 ${added.size} 页，共 ${pages.size} 页"
        }
    }

    val imagePicker = rememberMultipleFilePicker(::addUris)
    val camera = rememberCameraCapture { uri -> addUris(listOf(uri)) }

    ToolScreen(
        title = "文档扫描",
        subtitle = "OpenCV 自动裁边 · 透视校正 · 多页 PDF",
        onBack = onBack,
    ) {
        SectionCard(title = "扫描选项") {
            ChoiceChips(
                options = listOf("仅透视校正", "校正 + 增强", "校正 + 黑白"),
                selectedIndex = mode,
                onSelected = { mode = it },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PrimaryButton("拍照扫描", camera, Modifier.weight(1f))
                SecondaryButton(
                    "选择图片",
                    onClick = { imagePicker.launch(arrayOf("image/*")) },
                    modifier = Modifier.weight(1f),
                )
            }
            InfoText("系统相机拍摄的图片不会上传；自动裁边失败时会使用安全内缩裁剪。")
        }

        SectionCard(title = "扫描结果（${pages.size} 页）") {
            ImagePreview(pages.lastOrNull())
            if (pages.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrimaryButton(
                        "导出多页 PDF",
                        onClick = {
                            state.runIo("正在生成多页 PDF…") {
                                val output = ExportStore.newWorkFile(context, "scan", "pdf")
                                PdfTools.imagesToPdf(pages, output)
                                val result = ExportStore.saveFile(
                                    context,
                                    output,
                                    "扫描_${System.currentTimeMillis()}.pdf",
                                    "application/pdf",
                                )
                                withContext(Dispatchers.Main) { exported = result }
                                "已保存到 下载/KaishanToolbox/${result.displayName}"
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        "清空",
                        onClick = {
                            pages = emptyList()
                            exported = null
                            state.reset()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            ExportActions(exported, "application/pdf")
        }
        ProgressPanel(state)
    }
}

@Composable
fun OcrScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val state = rememberToolTaskState()
    var sources by remember { mutableStateOf<List<OcrSource>>(emptyList()) }
    var result by remember { mutableStateOf<OcrResult?>(null) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }

    val picker = rememberMultipleFilePicker { uris ->
        sources = uris.map { uri ->
            OcrSource(
                uri = uri,
                displayName = ExportStore.displayName(context, uri, "文件"),
                mimeType = context.contentResolver.getType(uri),
            )
        }
        result = null
        exported = null
        state.reset("已选择 ${sources.size} 个文件")
    }

    ToolScreen(
        title = "图片转文字 OCR",
        subtitle = "批量图片 / PDF 页面 · 离线中文与拉丁文字",
        onBack = onBack,
    ) {
        SectionCard(title = "选择识别对象") {
            SecondaryButton(
                "选择图片或 PDF",
                onClick = { picker.launch(arrayOf("image/*", "application/pdf")) },
                modifier = Modifier.fillMaxWidth(),
            )
            if (sources.isNotEmpty()) {
                InfoText(sources.joinToString("、") { it.displayName })
            }
            PrimaryButton(
                "开始离线识别",
                onClick = {
                    state.runIo("正在识别文字…") {
                        val recognized = DocumentTools.recognize(context, sources)
                        withContext(Dispatchers.Main) { result = recognized }
                        "已识别 ${recognized.pages.size} 页"
                    }
                },
                enabled = sources.isNotEmpty() && !state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        result?.let { ocr ->
            SectionCard(title = "识别结果") {
                SelectionContainer {
                    Text(
                        ocr.plainText,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrimaryButton(
                        "保存 TXT",
                        onClick = {
                            runCatching {
                                ExportStore.saveBytes(
                                    context,
                                    "OCR_${System.currentTimeMillis()}.txt",
                                    "text/plain",
                                    ocr.plainText.toByteArray(Charsets.UTF_8),
                                )
                            }.onSuccess { saved ->
                                exported = saved
                                state.reset("已保存到 下载/KaishanToolbox/${saved.displayName}")
                            }.onFailure { state.error = it.message ?: "保存失败" }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        "复制文本",
                        onClick = {
                            clipboard.setText(AnnotatedString(ocr.plainText))
                            state.reset("已复制识别文本")
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                PrimaryButton(
                    "生成可搜索 PDF",
                    onClick = {
                        state.runIo("正在生成可搜索 PDF…") {
                            val output = ExportStore.newWorkFile(context, "ocr", "pdf")
                            DocumentTools.saveSearchablePdf(context, ocr, output)
                            val saved = ExportStore.saveFile(
                                context,
                                output,
                                "可搜索_${System.currentTimeMillis()}.pdf",
                                "application/pdf",
                            )
                            withContext(Dispatchers.Main) { exported = saved }
                            "已保存到 下载/KaishanToolbox/${saved.displayName}"
                        }
                    },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                ExportActions(exported, if (exported?.displayName?.endsWith(".pdf") == true) "application/pdf" else "text/plain")
            }
        }
        ProgressPanel(state)
    }
}

@Composable
fun FormulaScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val state = rememberToolTaskState()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var result by remember { mutableStateOf<FormulaResult?>(null) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }

    fun recognize(uri: Uri) {
        state.runIo("正在识别公式…") {
            val bitmap = ImageLoader.fromUri(context, uri, 2400)
            val recognized = DocumentTools.recognizeFormula(bitmap)
            withContext(Dispatchers.Main) {
                source = bitmap
                result = recognized
                exported = null
            }
            "公式识别完成"
        }
    }

    val picker = rememberSingleFilePicker(::recognize)
    val camera = rememberCameraCapture(::recognize)

    ToolScreen(
        title = "公式识别",
        subtitle = "离线 OCR + 常用数学符号 LaTeX 规范化",
        onBack = onBack,
    ) {
        SectionCard(title = "选择公式图片") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PrimaryButton("拍照", camera, Modifier.weight(1f))
                SecondaryButton(
                    "选择图片",
                    onClick = { picker.launch(arrayOf("image/*")) },
                    modifier = Modifier.weight(1f),
                )
            }
            InfoText("说明：使用本地 OCR 读取字符，再把 ×、÷、≤、希腊字母、上下标和 √ 转为 LaTeX；复杂分式排版仍需人工核对。")
            ImagePreview(source)
        }

        result?.let { formula ->
            SectionCard(title = "原始 OCR") {
                SelectionContainer { Text(formula.rawText.ifBlank { "（未识别到文字）" }) }
            }
            SectionCard(title = "纯文本") {
                SelectionContainer { Text(formula.plainText.ifBlank { "（空）" }) }
            }
            SectionCard(title = "LaTeX") {
                OutlinedTextField(
                    value = formula.latex,
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrimaryButton(
                        "复制 LaTeX",
                        onClick = {
                            clipboard.setText(AnnotatedString(formula.latex))
                            state.reset("已复制 LaTeX")
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        "保存结果",
                        onClick = {
                            val content = "纯文本：\n${formula.plainText}\n\nLaTeX：\n${formula.latex}"
                            runCatching {
                                ExportStore.saveBytes(
                                    context,
                                    "公式_${System.currentTimeMillis()}.txt",
                                    "text/plain",
                                    content.toByteArray(Charsets.UTF_8),
                                )
                            }.onSuccess { saved ->
                                exported = saved
                                state.reset("已保存到 下载/KaishanToolbox/${saved.displayName}")
                            }.onFailure { state.error = it.message }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                ExportActions(exported, "text/plain")
            }
        }
        ProgressPanel(state)
    }
}


