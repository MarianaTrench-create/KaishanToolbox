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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import com.kaishantoolbox.app.core.IdPhotoSpec
import com.kaishantoolbox.app.tools.EditorRect
import com.kaishantoolbox.app.tools.EditorStroke
import com.kaishantoolbox.app.tools.EditorText
import com.kaishantoolbox.app.tools.ImageFormat
import com.kaishantoolbox.app.tools.ImageLoader
import com.kaishantoolbox.app.tools.ImageTools
import com.kaishantoolbox.app.tools.MlKitTools
import com.kaishantoolbox.app.tools.NormPoint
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
import com.kaishantoolbox.app.ui.components.rememberCameraCapture
import com.kaishantoolbox.app.ui.components.rememberSingleFilePicker
import com.kaishantoolbox.app.ui.components.rememberToolTaskState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WorksheetRestoreScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var result by remember { mutableStateOf<Bitmap?>(null) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var threshold by remember { mutableStateOf(55f) }

    fun load(uri: Uri) {
        state.runIo("正在读取图片…") {
            val bitmap = ImageLoader.fromUri(context, uri, 3200)
            withContext(Dispatchers.Main) {
                source = bitmap
                result = null
                exported = null
            }
            "图片已加载"
        }
    }

    val picker = rememberSingleFilePicker(::load)
    val camera = rememberCameraCapture(::load)

    ToolScreen(
        title = "试卷还原",
        subtitle = "OpenCV HSV 色笔检测 + Telea 修复",
        onBack = onBack,
    ) {
        SectionCard(title = "选择试卷图片") {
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
            ImagePreview(source)
        }
        SectionCard(title = "智能还原") {
            LabeledSlider(
                label = "彩色笔迹阈值",
                value = threshold,
                onValueChange = { threshold = it },
                valueRange = 20f..120f,
                valueText = threshold.toInt().toString(),
            )
            InfoText("阈值越低，擦除的彩色范围越大；黑色印刷字和黑色手写不会被误删。")
            PrimaryButton(
                "去除彩色笔迹并修复纸面",
                onClick = {
                    val current = source ?: return@PrimaryButton
                    state.runIo("正在执行试卷还原…") {
                        val restored = ImageTools.restoreWorksheet(current, threshold.toInt())
                        withContext(Dispatchers.Main) {
                            result = restored
                            exported = null
                        }
                        "还原完成"
                    }
                },
                enabled = source != null && !state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
            ImagePreview(result)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryButton(
                    "再增强纸面",
                    onClick = {
                        val current = result ?: return@SecondaryButton
                        state.runIo("正在增强对比度…") {
                            val enhanced = ImageTools.enhance(current)
                            withContext(Dispatchers.Main) { result = enhanced }
                            "增强完成"
                        }
                    },
                    enabled = result != null && !state.busy,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    "保存 JPG",
                    onClick = {
                        val current = result ?: return@PrimaryButton
                        state.runIo("正在保存…") {
                            val saved = ExportStore.saveBytes(
                                context,
                                "试卷还原_${System.currentTimeMillis()}.jpg",
                                "image/jpeg",
                                ImageTools.encode(current, ImageFormat.JPG, 94),
                            )
                            withContext(Dispatchers.Main) { exported = saved }
                            "已保存到 下载/KaishanToolbox/${saved.displayName}"
                        }
                    },
                    enabled = result != null && !state.busy,
                    modifier = Modifier.weight(1f),
                )
            }
            ExportActions(exported, "image/jpeg")
        }
        ProgressPanel(state)
    }
}

@Composable
fun CutoutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var result by remember { mutableStateOf<Bitmap?>(null) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var manualMode by remember { mutableStateOf(false) }

    fun load(uri: Uri) {
        state.runIo("正在读取图片…") {
            val bitmap = ImageLoader.fromUri(context, uri, 2600)
            withContext(Dispatchers.Main) {
                source = bitmap
                result = null
                exported = null
                manualMode = false
            }
            "图片已加载"
        }
    }

    val picker = rememberSingleFilePicker(::load)
    val camera = rememberCameraCapture(::load)

    ToolScreen(
        title = "抠图",
        subtitle = "OpenCV GrabCut · ML Kit 人像分割 · 手动擦除",
        onBack = onBack,
    ) {
        SectionCard(title = "选择图片") {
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
            ImagePreview(source)
        }
        SectionCard(title = "自动抠图") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PrimaryButton(
                    "GrabCut 主体",
                    onClick = {
                        val current = source ?: return@PrimaryButton
                        state.runIo("OpenCV 正在分割主体…") {
                            val cut = ImageTools.grabCut(current)
                            withContext(Dispatchers.Main) {
                                result = cut
                                manualMode = false
                                exported = null
                            }
                            "GrabCut 抠图完成"
                        }
                    },
                    enabled = source != null && !state.busy,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    "人像 AI 分割",
                    onClick = {
                        val current = source ?: return@SecondaryButton
                        state.runIo("ML Kit 正在分割人像…") {
                            val mask = MlKitTools.portraitMask(current)
                            val cut = ImageTools.applyPortraitMask(current, mask)
                            withContext(Dispatchers.Main) {
                                result = cut
                                manualMode = false
                                exported = null
                            }
                            "人像分割完成"
                        }
                    },
                    enabled = source != null && !state.busy,
                    modifier = Modifier.weight(1f),
                )
            }
            InfoText("GrabCut 适合纯色背景主体；人像 AI 分割适合人物照片。结果保留透明背景。")
        }
        if (result != null) {
            SectionCard(title = "抠图结果") {
                if (manualMode) {
                    EraseImageView(
                        bitmap = result!!,
                        onStroke = { points ->
                            val current = result ?: return@EraseImageView
                            state.runIo("正在擦除背景…") {
                                val erased = ImageTools.eraseStroke(current, points)
                                withContext(Dispatchers.Main) { result = erased }
                                "手动擦除完成"
                            }
                        },
                    )
                    InfoText("在图片上按住并拖动即可擦除；点击“完成擦除”返回普通预览。")
                    SecondaryButton(
                        "完成擦除",
                        onClick = { manualMode = false },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    ImagePreview(result)
                    SecondaryButton(
                        "手动擦除残留背景",
                        onClick = { manualMode = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrimaryButton(
                        "保存透明 PNG",
                        onClick = {
                            val current = result ?: return@PrimaryButton
                            state.runIo("正在保存 PNG…") {
                                val saved = ExportStore.saveBytes(
                                    context,
                                    "抠图_${System.currentTimeMillis()}.png",
                                    "image/png",
                                    ImageTools.encode(current, ImageFormat.PNG),
                                )
                                withContext(Dispatchers.Main) { exported = saved }
                                "已保存到 下载/KaishanToolbox/${saved.displayName}"
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        "重置手动擦除",
                        onClick = {
                            source?.let { result = it.copy(Bitmap.Config.ARGB_8888, true) }
                            exported = null
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                ExportActions(exported, "image/png")
            }
        }
        ProgressPanel(state)
    }
}

@Composable
private fun EraseImageView(
    bitmap: Bitmap,
    onStroke: (List<NormPoint>) -> Unit,
) {
    var activePoints by remember(bitmap) { mutableStateOf(listOf<NormPoint>()) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(bitmap.width.toFloat() / bitmap.height)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(bitmap) {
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
                        val completed = activePoints
                        activePoints = emptyList()
                        if (completed.isNotEmpty()) onStroke(completed)
                    },
                    onDragCancel = { activePoints = emptyList() },
                ) { change, _ ->
                    val next = NormPoint(
                        (change.position.x / size.width).coerceIn(0f, 1f),
                        (change.position.y / size.height).coerceIn(0f, 1f),
                    )
                    activePoints = activePoints + next
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "手动擦除预览",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )
        Canvas(modifier = Modifier.matchParentSize()) {
            if (activePoints.isNotEmpty()) {
                val path = Path()
                activePoints.forEachIndexed { index, point ->
                    val offset = Offset(point.x * size.width, point.y * size.height)
                    if (index == 0) path.moveTo(offset.x, offset.y) else path.lineTo(offset.x, offset.y)
                }
                drawPath(
                    path,
                    color = Color.White.copy(alpha = 0.75f),
                    style = Stroke(width = 20.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
    }
}

@Composable
fun IdPhotoScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    val specs = IdPhotoSpec.entries
    val backgroundLabels = listOf("白底", "蓝底", "红底")
    val backgroundColors = listOf(
        AndroidColor.WHITE,
        AndroidColor.rgb(67, 142, 219),
        AndroidColor.rgb(220, 38, 38),
    )
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var cutout by remember { mutableStateOf<Bitmap?>(null) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var specIndex by remember { mutableIntStateOf(0) }
    var backgroundIndex by remember { mutableIntStateOf(0) }
    var targetKb by remember { mutableStateOf("") }

    fun load(uri: Uri) {
        state.runIo("正在读取照片…") {
            val bitmap = ImageLoader.fromUri(context, uri, 3200)
            withContext(Dispatchers.Main) {
                source = bitmap
                cutout = null
                photo = null
                exported = null
            }
            "照片已加载"
        }
    }

    val picker = rememberSingleFilePicker(::load)
    val camera = rememberCameraCapture(::load)
    val spec = specs[specIndex]
    val pixels = spec.pixelsAt(300)

    ToolScreen(
        title = "标准证件照",
        subtitle = "一寸/二寸 · 300 DPI · 换底色 · 指定 KB",
        onBack = onBack,
    ) {
        SectionCard(title = "选择照片") {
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
            ImagePreview(source)
        }
        SectionCard(title = "规格与底色") {
            ChoiceChips(
                options = specs.map { it.label },
                selectedIndex = specIndex,
                onSelected = {
                    specIndex = it
                    photo = null
                    exported = null
                },
            )
            ChoiceChips(
                options = backgroundLabels,
                selectedIndex = backgroundIndex,
                onSelected = {
                    backgroundIndex = it
                    photo = null
                    exported = null
                },
            )
            InfoText("输出像素：${pixels.width} × ${pixels.height} px（300 DPI）")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryButton(
                    "人像抠图换底色",
                    onClick = {
                        val current = source ?: return@SecondaryButton
                        state.runIo("正在分割人像并换底色…") {
                            val mask = MlKitTools.portraitMask(current)
                            val person = ImageTools.applyPortraitMask(current, mask)
                            val made = ImageTools.makeIdPhoto(person, spec, backgroundColors[backgroundIndex])
                            withContext(Dispatchers.Main) {
                                cutout = person
                                photo = made
                                exported = null
                            }
                            "已生成 ${spec.label} 证件照"
                        }
                    },
                    enabled = source != null && !state.busy,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    "直接生成",
                    onClick = {
                        val current = cutout ?: source ?: return@PrimaryButton
                        state.runIo("正在裁剪证件照…") {
                            val made = ImageTools.makeIdPhoto(current, spec, backgroundColors[backgroundIndex])
                            withContext(Dispatchers.Main) {
                                photo = made
                                exported = null
                            }
                            "已生成 ${pixels.width}×${pixels.height} 证件照"
                        }
                    },
                    enabled = source != null && !state.busy,
                    modifier = Modifier.weight(1f),
                )
            }
            InfoText("不先分割人像时，“直接生成”只做居中裁剪与缩放；换底色请使用“人像抠图换底色”。")
        }
        if (photo != null) {
            SectionCard(title = "证件照预览") {
                ImagePreview(photo)
                OutlinedTextField(
                    value = targetKb,
                    onValueChange = { targetKb = it.filter(Char::isDigit) },
                    label = { Text("目标大小 KB（留空则保持高质量）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                PrimaryButton(
                    "保存 JPG",
                    onClick = {
                        val current = photo ?: return@PrimaryButton
                        val kb = targetKb.toIntOrNull()
                        state.runIo("正在保存证件照…") {
                            val bytes = if (kb != null && kb >= 10) {
                                ImageTools.compressToTarget(current, kb, 1200)
                            } else {
                                ImageTools.encode(current, ImageFormat.JPG, 96)
                            }
                            val saved = ExportStore.saveBytes(
                                context,
                                "证件照_${spec.widthMm.toInt()}x${spec.heightMm.toInt()}_${System.currentTimeMillis()}.jpg",
                                "image/jpeg",
                                bytes,
                            )
                            withContext(Dispatchers.Main) { exported = saved }
                            "已保存 ${bytes.size / 1024} KB 到 下载/KaishanToolbox/${saved.displayName}"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                ExportActions(exported, "image/jpeg")
            }
        }
        ProgressPanel(state)
    }
}

@Composable
fun ImageEditorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var strokes by remember { mutableStateOf<List<EditorStroke>>(emptyList()) }
    var texts by remember { mutableStateOf<List<EditorText>>(emptyList()) }
    var rectangles by remember { mutableStateOf<List<EditorRect>>(emptyList()) }
    var activePoints by remember { mutableStateOf(listOf<NormPoint>()) }
    var textDraft by remember { mutableStateOf("批注") }

    fun load(uri: Uri) {
        state.runIo("正在读取图片…") {
            val bitmap = ImageLoader.fromUri(context, uri, 3000)
            withContext(Dispatchers.Main) {
                source = bitmap
                strokes = emptyList()
                texts = emptyList()
                rectangles = emptyList()
                exported = null
            }
            "图片已加载"
        }
    }

    val picker = rememberSingleFilePicker(::load)
    val camera = rememberCameraCapture(::load)

    ToolScreen(
        title = "基础图片编辑",
        subtitle = "旋转、翻转、缩放、自由画笔、文字与矩形",
        onBack = onBack,
    ) {
        SectionCard(title = "选择图片") {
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
        }
        source?.let { bitmap ->
            SectionCard(title = "画布") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(bitmap.width.toFloat() / bitmap.height)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(bitmap) {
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
                                        strokes = strokes + EditorStroke(
                                            points = activePoints,
                                            color = AndroidColor.RED,
                                            width = 0.008f,
                                        )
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
                        contentDescription = "编辑画布",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val allStrokes = if (activePoints.isEmpty()) strokes else {
                            strokes + EditorStroke(activePoints, AndroidColor.RED, 0.008f)
                        }
                        allStrokes.forEach { stroke ->
                            if (stroke.points.size < 2) return@forEach
                            val path = Path()
                            stroke.points.forEachIndexed { index, point ->
                                val x = point.x * size.width
                                val y = point.y * size.height
                                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path,
                                color = Color.Red,
                                style = Stroke(
                                    width = (stroke.width * size.width).coerceAtLeast(4f),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }
                        rectangles.forEach { rect ->
                            drawRect(
                                color = Color.Red,
                                topLeft = Offset(rect.left * size.width, rect.top * size.height),
                                size = androidx.compose.ui.geometry.Size(
                                    (rect.right - rect.left) * size.width,
                                    (rect.bottom - rect.top) * size.height,
                                ),
                                style = Stroke(width = (rect.strokeWidth * size.width).coerceAtLeast(3f)),
                            )
                        }
                    }
                }
                InfoText("在画布上拖动可画红色画笔；旋转或翻转后标注会清空以保持坐标一致。")
            }
            SectionCard(title = "变换") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryButton("左转 90°", {
                        source = ImageTools.rotate(bitmap, -90)
                        strokes = emptyList()
                        texts = emptyList()
                        rectangles = emptyList()
                    }, Modifier.weight(1f))
                    SecondaryButton("右转 90°", {
                        source = ImageTools.rotate(bitmap, 90)
                        strokes = emptyList()
                        texts = emptyList()
                        rectangles = emptyList()
                    }, Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryButton("水平翻转", {
                        source = ImageTools.flip(bitmap, true)
                        strokes = emptyList()
                        texts = emptyList()
                        rectangles = emptyList()
                    }, Modifier.weight(1f))
                    SecondaryButton("垂直翻转", {
                        source = ImageTools.flip(bitmap, false)
                        strokes = emptyList()
                        texts = emptyList()
                        rectangles = emptyList()
                    }, Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryButton("缩小 80%", { source = ImageTools.scale(bitmap, 0.8f) }, Modifier.weight(1f))
                    SecondaryButton("放大 125%", { source = ImageTools.scale(bitmap, 1.25f) }, Modifier.weight(1f))
                }
            }
            SectionCard(title = "文字与形状") {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    label = { Text("文字内容") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrimaryButton(
                        "添加文字",
                        onClick = {
                            if (textDraft.isNotBlank()) {
                                texts = texts + EditorText(textDraft.trim(), 0.12f, 0.22f)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        "添加矩形",
                        onClick = { rectangles = rectangles + EditorRect(0.12f, 0.12f, 0.62f, 0.36f) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SecondaryButton(
                        "清除标注",
                        onClick = {
                            strokes = emptyList()
                            texts = emptyList()
                            rectangles = emptyList()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        "保存图片",
                        onClick = {
                            state.runIo("正在合成并保存…") {
                                val rendered = ImageTools.renderEditor(bitmap, strokes, texts, rectangles)
                                val saved = ExportStore.saveBytes(
                                    context,
                                    "编辑_${System.currentTimeMillis()}.png",
                                    "image/png",
                                    ImageTools.encode(rendered, ImageFormat.PNG),
                                )
                                withContext(Dispatchers.Main) { exported = saved }
                                "已保存到 下载/KaishanToolbox/${saved.displayName}"
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                ExportActions(exported, "image/png")
            }
        }
        ProgressPanel(state)
    }
}

