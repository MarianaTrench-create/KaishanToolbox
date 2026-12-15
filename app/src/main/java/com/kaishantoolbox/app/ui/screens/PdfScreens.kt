package com.kaishantoolbox.app.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kaishantoolbox.app.core.ExportStore
import com.kaishantoolbox.app.core.ExportedFile
import com.kaishantoolbox.app.tools.EditorStroke
import com.kaishantoolbox.app.tools.EditorText
import com.kaishantoolbox.app.tools.ImageLoader
import com.kaishantoolbox.app.tools.ImageTools
import com.kaishantoolbox.app.tools.NormPoint
import com.kaishantoolbox.app.tools.PdfFormField
import com.kaishantoolbox.app.tools.PdfTools
import com.kaishantoolbox.app.ui.components.ChoiceChips
import com.kaishantoolbox.app.ui.components.ExportActions
import com.kaishantoolbox.app.ui.components.ImagePreview
import com.kaishantoolbox.app.ui.components.InfoText
import com.kaishantoolbox.app.ui.components.LabeledSlider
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
fun PdfToolboxScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var modeIndex by remember { mutableIntStateOf(0) }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var selectedPdf by remember { mutableStateOf<File?>(null) }
    var selectedPdfName by remember { mutableStateOf("") }
    var pageCount by remember { mutableIntStateOf(0) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var exportedMime by remember { mutableStateOf("application/pdf") }
    var pageExpression by remember { mutableStateOf("1") }
    var opIndex by remember { mutableIntStateOf(0) }
    var rotateIndex by remember { mutableIntStateOf(0) }
    var compressQuality by remember { mutableStateOf(58f) }
    val modes = listOf("图片转 PDF", "PDF 转图片", "合并 PDF", "页面处理", "压缩 PDF")
    val operations = listOf("提取页面", "删除页面", "重排页面", "旋转全部")
    val rotations = listOf("顺时针 90°", "180°", "顺时针 270°")
    val rotationDegrees = listOf(90, 180, 270)

    fun resetSelection() {
        selectedUris = emptyList()
        selectedPdf = null
        selectedPdfName = ""
        pageCount = 0
        exported = null
        state.reset()
    }

    val multiPicker = rememberMultipleFilePicker { uris ->
        selectedUris = uris
        selectedPdf = null
        exported = null
        state.reset("已选择 ${uris.size} 个文件")
    }
    val singlePdfPicker = rememberSingleFilePicker { uri ->
        state.runIo("正在读取 PDF 信息…") {
            val name = ExportStore.displayName(context, uri, "文档.pdf")
            val file = ExportStore.copyUriToWorkFile(context, uri, "pdf", "document.pdf")
            val info = PdfTools.info(file)
            withContext(Dispatchers.Main) {
                selectedUris = listOf(uri)
                selectedPdf = file
                selectedPdfName = name
                pageCount = info.pages
                exported = null
            }
            "已选择 $name，共 ${info.pages} 页"
        }
    }

    ToolScreen(
        title = "PDF 工具箱",
        subtitle = "PDFBox + Android PdfRenderer · 本地处理",
        onBack = onBack,
    ) {
        SectionCard(title = "功能模式") {
            ChoiceChips(
                options = modes,
                selectedIndex = modeIndex,
                onSelected = {
                    modeIndex = it
                    resetSelection()
                },
            )
            when (modeIndex) {
                0 -> {
                    PrimaryButton(
                        "选择多张图片",
                        onClick = { multiPicker.launch(arrayOf("image/*")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    InfoText(if (selectedUris.isEmpty()) "尚未选择图片" else "已选择 ${selectedUris.size} 张图片")
                    PrimaryButton(
                        "生成 PDF",
                        onClick = {
                            state.runIo("正在生成 PDF…") {
                                val bitmaps = selectedUris.map { ImageLoader.fromUri(context, it, 2400) }
                                val output = ExportStore.newWorkFile(context, "images", "pdf")
                                PdfTools.imagesToPdf(bitmaps, output, jpegQuality = 0.9f)
                                val saved = ExportStore.saveFile(
                                    context,
                                    output,
                                    "图片转PDF_${System.currentTimeMillis()}.pdf",
                                    "application/pdf",
                                )
                                withContext(Dispatchers.Main) {
                                    exported = saved
                                    exportedMime = "application/pdf"
                                }
                                "已保存到 下载/KaishanToolbox/${saved.displayName}"
                            }
                        },
                        enabled = selectedUris.isNotEmpty() && !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                1 -> {
                    SecondaryButton(
                        "选择 PDF",
                        onClick = { singlePdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    InfoText(if (selectedPdf == null) "尚未选择 PDF" else "$selectedPdfName · $pageCount 页")
                    PrimaryButton(
                        "导出全部页面为 JPG",
                        onClick = {
                            val file = selectedPdf ?: return@PrimaryButton
                            state.runIo("正在渲染 PDF 页面…") {
                                val outDir = ExportStore.newWorkDir(context, "pdf_pages")
                                val pages = PdfTools.exportPdfPages(file, outDir, 1800)
                                val (count, path) = ExportStore.publishDirectory(
                                    context,
                                    outDir,
                                    "PDF页面_${System.currentTimeMillis()}",
                                )
                                "已导出 ${pages.size} 页到 下载/$path"
                            }
                        },
                        enabled = selectedPdf != null && !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                2 -> {
                    SecondaryButton(
                        "选择多个 PDF",
                        onClick = { multiPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    InfoText(if (selectedUris.isEmpty()) "尚未选择 PDF" else "已选择 ${selectedUris.size} 个 PDF")
                    PrimaryButton(
                        "合并 PDF",
                        onClick = {
                            state.runIo("正在合并 PDF…") {
                                val files = selectedUris.map {
                                    ExportStore.copyUriToWorkFile(context, it, "merge", "document.pdf")
                                }
                                val output = ExportStore.newWorkFile(context, "merged", "pdf")
                                PdfTools.merge(files, output)
                                val saved = ExportStore.saveFile(
                                    context,
                                    output,
                                    "合并_${System.currentTimeMillis()}.pdf",
                                    "application/pdf",
                                )
                                withContext(Dispatchers.Main) {
                                    exported = saved
                                    exportedMime = "application/pdf"
                                }
                                "已保存到 下载/KaishanToolbox/${saved.displayName}"
                            }
                        },
                        enabled = selectedUris.size >= 2 && !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                3 -> {
                    SecondaryButton(
                        "选择 PDF",
                        onClick = { singlePdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    InfoText(if (selectedPdf == null) "尚未选择 PDF" else "$selectedPdfName · $pageCount 页")
                    ChoiceChips(
                        options = operations,
                        selectedIndex = opIndex,
                        onSelected = { opIndex = it },
                    )
                    if (opIndex == 3) {
                        ChoiceChips(
                            options = rotations,
                            selectedIndex = rotateIndex,
                            onSelected = { rotateIndex = it },
                        )
                    } else {
                        OutlinedTextField(
                            value = pageExpression,
                            onValueChange = { pageExpression = it },
                            label = { Text(if (opIndex == 1) "要删除的页码，如 1,3-5" else "页码，如 1,3-5") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        InfoText("页码从 1 开始；重排会按输入顺序输出，例如输入 3,1,2。")
                    }
                    PrimaryButton(
                        "执行并保存新 PDF",
                        onClick = {
                            val file = selectedPdf ?: return@PrimaryButton
                            state.runIo("正在处理 PDF 页面…") {
                                val output = ExportStore.newWorkFile(context, "processed", "pdf")
                                when (opIndex) {
                                    0 -> PdfTools.extractPages(file, pageExpression, output)
                                    1 -> PdfTools.deletePages(file, pageExpression, output)
                                    2 -> PdfTools.reorderPages(file, pageExpression, output)
                                    else -> PdfTools.rotateAll(file, rotationDegrees[rotateIndex], output)
                                }
                                val saved = ExportStore.saveFile(
                                    context,
                                    output,
                                    "PDF处理_${System.currentTimeMillis()}.pdf",
                                    "application/pdf",
                                )
                                withContext(Dispatchers.Main) {
                                    exported = saved
                                    exportedMime = "application/pdf"
                                }
                                "已保存到 下载/KaishanToolbox/${saved.displayName}"
                            }
                        },
                        enabled = selectedPdf != null && !state.busy && (opIndex == 3 || pageExpression.isNotBlank()),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                else -> {
                    SecondaryButton(
                        "选择 PDF",
                        onClick = { singlePdfPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    InfoText(if (selectedPdf == null) "尚未选择 PDF" else "$selectedPdfName · $pageCount 页")
                    LabeledSlider(
                        label = "JPEG 质量",
                        value = compressQuality,
                        onValueChange = { compressQuality = it },
                        valueRange = 30f..85f,
                        valueText = compressQuality.toInt().toString(),
                    )
                    PrimaryButton(
                        "压缩 PDF",
                        onClick = {
                            val file = selectedPdf ?: return@PrimaryButton
                            state.runIo("正在重渲染并压缩 PDF…") {
                                val output = ExportStore.newWorkFile(context, "compressed", "pdf")
                                PdfTools.compress(file, output, compressQuality / 100f, 1400)
                                val saved = ExportStore.saveFile(
                                    context,
                                    output,
                                    "压缩_${System.currentTimeMillis()}.pdf",
                                    "application/pdf",
                                )
                                withContext(Dispatchers.Main) {
                                    exported = saved
                                    exportedMime = "application/pdf"
                                }
                                "压缩完成：${file.length() / 1024} KB → ${output.length() / 1024} KB，已保存到下载目录"
                            }
                        },
                        enabled = selectedPdf != null && !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        ExportActions(exported, exportedMime)
        ProgressPanel(state)
    }
}

private data class PageAnnotations(
    val strokes: List<EditorStroke> = emptyList(),
    val texts: List<EditorText> = emptyList(),
)

@Composable
fun PdfAnnotateScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var pdfFile by remember { mutableStateOf<File?>(null) }
    var pdfName by remember { mutableStateOf("") }
    var pageCount by remember { mutableIntStateOf(0) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var annotations by remember { mutableStateOf<Map<Int, PageAnnotations>>(emptyMap()) }
    var activePoints by remember { mutableStateOf(listOf<NormPoint>()) }
    var toolIndex by remember { mutableIntStateOf(0) }
    var textDraft by remember { mutableStateOf("批注") }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var formFields by remember { mutableStateOf<List<PdfFormField>>(emptyList()) }
    var formValues by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val tools = listOf("自由画笔", "高亮", "下划线", "文字")

    fun loadPdf(uri: Uri) {
        state.runIo("正在打开 PDF 并渲染第一页…") {
            val name = ExportStore.displayName(context, uri, "文档.pdf")
            val file = ExportStore.copyUriToWorkFile(context, uri, "annotate", "document.pdf")
            val count = PdfTools.pageCount(file)
            val bitmap = PdfTools.renderPage(file, 0, 1600)
            val fields = runCatching { PdfTools.listFormFields(file) }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) {
                pdfFile = file
                pdfName = name
                pageCount = count
                pageIndex = 0
                pageBitmap = bitmap
                annotations = emptyMap()
                exported = null
                formFields = fields
                formValues = fields.associate { it.name to it.value }
            }
            "已打开 $name，共 $count 页"
        }
    }

    fun goToPage(target: Int) {
        val file = pdfFile ?: return
        state.runIo("正在渲染第 ${target + 1} 页…") {
            val bitmap = PdfTools.renderPage(file, target, 1600)
            withContext(Dispatchers.Main) {
                pageIndex = target
                pageBitmap = bitmap
            }
            "第 ${target + 1} / $pageCount 页"
        }
    }

    val pdfPicker = rememberSingleFilePicker(::loadPdf)
    val currentAnnotations = annotations[pageIndex] ?: PageAnnotations()

    ToolScreen(
        title = "PDF 批注",
        subtitle = "高亮 · 下划线 · 手写 · 文字 · 基础 AcroForm 填表",
        onBack = onBack,
    ) {
        SectionCard(title = "选择 PDF") {
            SecondaryButton(
                "打开 PDF",
                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                modifier = Modifier.fillMaxWidth(),
            )
            InfoText(if (pdfFile == null) "尚未选择 PDF" else "$pdfName · 共 $pageCount 页")
        }

        pdfFile?.let {
            SectionCard(title = "第 ${pageIndex + 1} / $pageCount 页") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SecondaryButton(
                        "上一页",
                        onClick = { goToPage(pageIndex - 1) },
                        enabled = pageIndex > 0 && !state.busy,
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        "下一页",
                        onClick = { goToPage(pageIndex + 1) },
                        enabled = pageIndex < pageCount - 1 && !state.busy,
                        modifier = Modifier.weight(1f),
                    )
                }
                ChoiceChips(
                    options = tools,
                    selectedIndex = toolIndex,
                    onSelected = { toolIndex = it },
                )
                pageBitmap?.let { bitmap ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(bitmap.width.toFloat() / bitmap.height)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .pointerInput(pageIndex, toolIndex, bitmap) {
                                if (toolIndex == 3) return@pointerInput
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        activePoints = listOf(
                                            NormPoint(
                                                (offset.x / size.width).coerceIn(0f, 1f),
                                                (offset.y / size.height).coerceIn(0f, 1f),
                                            ),
                                        )
                                    },
                                    onDragEnd = {
                                        if (activePoints.isNotEmpty()) {
                                            val points = if (toolIndex == 2 && activePoints.size >= 2) {
                                                listOf(activePoints.first(), activePoints.last())
                                            } else {
                                                activePoints
                                            }
                                            val stroke = when (toolIndex) {
                                                0 -> EditorStroke(points, AndroidColor.RED, 0.008f)
                                                1 -> EditorStroke(points, AndroidColor.argb(115, 255, 193, 7), 0.05f)
                                                else -> EditorStroke(points, AndroidColor.BLUE, 0.006f)
                                            }
                                            val base = annotations[pageIndex] ?: PageAnnotations()
                                            annotations = annotations + (
                                                pageIndex to base.copy(strokes = base.strokes + stroke)
                                                )
                                            exported = null
                                        }
                                        activePoints = emptyList()
                                    },
                                    onDragCancel = { activePoints = emptyList() },
                                ) { change, _ ->
                                    activePoints = activePoints + NormPoint(
                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                        (change.position.y / size.height).coerceIn(0f, 1f),
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "PDF 批注页面",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                        )
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val strokes = currentAnnotations.strokes +
                                if (activePoints.isEmpty()) emptyList() else listOf(
                                    EditorStroke(
                                        activePoints,
                                        when (toolIndex) {
                                            0 -> AndroidColor.RED
                                            1 -> AndroidColor.argb(115, 255, 193, 7)
                                            else -> AndroidColor.BLUE
                                        },
                                        when (toolIndex) {
                                            1 -> 0.05f
                                            else -> 0.008f
                                        },
                                    ),
                                )
                            strokes.forEach { stroke ->
                                if (stroke.points.size < 2) return@forEach
                                val path = Path()
                                stroke.points.forEachIndexed { index, point ->
                                    val x = point.x * size.width
                                    val y = point.y * size.height
                                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(
                                    path = path,
                                    color = Color(stroke.color),
                                    style = Stroke(
                                        width = (stroke.width * size.width).coerceAtLeast(3f),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round,
                                    ),
                                )
                            }
                        }
                    }
                }
                if (toolIndex == 3) {
                    OutlinedTextField(
                        value = textDraft,
                        onValueChange = { textDraft = it },
                        label = { Text("文字批注内容") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    PrimaryButton(
                        "添加到当前页",
                        onClick = {
                            if (textDraft.isBlank()) return@PrimaryButton
                            val base = annotations[pageIndex] ?: PageAnnotations()
                            annotations = annotations + (
                                pageIndex to base.copy(
                                    texts = base.texts + EditorText(
                                        text = textDraft.trim(),
                                        x = 0.12f,
                                        y = 0.18f + (base.texts.size * 0.08f),
                                    ),
                                )
                                )
                            exported = null
                            state.reset("已添加文字批注")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    InfoText("在页面上拖动添加批注；“下划线”会连接起点和终点。")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SecondaryButton(
                        "清除本页批注",
                        onClick = {
                            annotations = annotations - pageIndex
                            activePoints = emptyList()
                            exported = null
                            state.reset("已清除本页批注")
                        },
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        "保存批注 PDF",
                        onClick = {
                            val file = pdfFile ?: return@PrimaryButton
                            state.runIo("正在扁平化批注并生成新 PDF…") {
                                val pages = mutableListOf<Bitmap>()
                                for (index in 0 until pageCount) {
                                    val base = PdfTools.renderPage(file, index, 1600)
                                    val pageAnnotations = annotations[index] ?: PageAnnotations()
                                    pages += ImageTools.renderEditor(
                                        base,
                                        pageAnnotations.strokes,
                                        pageAnnotations.texts,
                                        emptyList(),
                                    )
                                }
                                val output = ExportStore.newWorkFile(context, "annotated", "pdf")
                                PdfTools.imagesToPdf(pages, output, jpegQuality = 0.9f)
                                val saved = ExportStore.saveFile(
                                    context,
                                    output,
                                    "批注_${System.currentTimeMillis()}.pdf",
                                    "application/pdf",
                                )
                                withContext(Dispatchers.Main) { exported = saved }
                                "已保存到 下载/KaishanToolbox/${saved.displayName}"
                            }
                        },
                        enabled = !state.busy,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            SectionCard(title = "表单填写") {
                if (formFields.isEmpty()) {
                    InfoText("未检测到可填写的 AcroForm 字段。")
                } else {
                    InfoText("检测到 ${formFields.size} 个字段；填写后另存新 PDF，不覆盖原文件。")
                    formFields.take(12).forEach { field ->
                        OutlinedTextField(
                            value = formValues[field.name].orEmpty(),
                            onValueChange = { formValues = formValues + (field.name to it) },
                            label = { Text(field.name.ifBlank { "未命名字段" }) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    PrimaryButton(
                        "保存填表 PDF",
                        onClick = {
                            val file = pdfFile ?: return@PrimaryButton
                            state.runIo("正在填写并保存表单 PDF…") {
                                val output = ExportStore.newWorkFile(context, "form", "pdf")
                                PdfTools.fillForm(file, formValues, output)
                                val saved = ExportStore.saveFile(
                                    context,
                                    output,
                                    "填表_${System.currentTimeMillis()}.pdf",
                                    "application/pdf",
                                )
                                withContext(Dispatchers.Main) { exported = saved }
                                "已保存到 下载/KaishanToolbox/${saved.displayName}"
                            }
                        },
                        enabled = !state.busy,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            ExportActions(exported, "application/pdf")
        }
        ProgressPanel(state)
    }
}

