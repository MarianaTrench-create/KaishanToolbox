package com.kaishantoolbox.app.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kaishantoolbox.app.core.BatchNamer
import com.kaishantoolbox.app.core.ExportStore
import com.kaishantoolbox.app.core.ExportedFile
import com.kaishantoolbox.app.tools.ImageFormat
import com.kaishantoolbox.app.tools.ImageLoader
import com.kaishantoolbox.app.tools.ImageTools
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
import com.kaishantoolbox.app.ui.components.rememberMultipleFilePicker
import com.kaishantoolbox.app.ui.components.rememberSingleFilePicker
import com.kaishantoolbox.app.ui.components.rememberToolTaskState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

@Composable
fun ImageCompressionScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var outputBytes by remember { mutableStateOf<ByteArray?>(null) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var quality by remember { mutableStateOf(92f) }
    var maxDimensionIndex by remember { mutableIntStateOf(1) }
    var targetKb by remember { mutableStateOf("") }
    val dimensionOptions = listOf("原始尺寸", "1920 px", "1280 px", "800 px")
    val dimensions = listOf(Int.MAX_VALUE, 1920, 1280, 800)

    fun load(uri: Uri) {
        state.runIo("正在读取图片…") {
            val bitmap = ImageLoader.fromUri(context, uri, 4096)
            withContext(Dispatchers.Main) {
                source = bitmap
                preview = null
                outputBytes = null
                exported = null
            }
            "图片已加载：${bitmap.width} × ${bitmap.height}"
        }
    }

    val picker = rememberSingleFilePicker(::load)
    val camera = rememberCameraCapture(::load)

    ToolScreen(
        title = "图片压缩",
        subtitle = "质量 / 尺寸 / 指定 KB · 本地重编码",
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
            ImagePreview(source ?: preview)
        }
        source?.let { original ->
            SectionCard(title = "压缩参数") {
                ChoiceChips(
                    options = dimensionOptions,
                    selectedIndex = maxDimensionIndex,
                    onSelected = { maxDimensionIndex = it },
                )
                LabeledSlider(
                    label = "JPEG 质量",
                    value = quality,
                    onValueChange = { quality = it },
                    valueRange = 20f..100f,
                    valueText = quality.toInt().toString(),
                )
                OutlinedTextField(
                    value = targetKb,
                    onValueChange = { targetKb = it.filter(Char::isDigit) },
                    label = { Text("指定 KB（填写后优先按目标大小压缩）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                PrimaryButton(
                    "开始压缩",
                    onClick = {
                        state.runIo("正在压缩图片…") {
                            val kb = targetKb.toIntOrNull()?.takeIf { it >= 10 }
                            val maxDimension = dimensions[maxDimensionIndex].takeIf { it != Int.MAX_VALUE }
                            val bytes = if (kb != null) {
                                ImageTools.compressToTarget(original, kb, maxDimension)
                            } else {
                                val resized = if (maxDimension != null) ImageTools.resize(original, maxDimension) else original
                                ImageTools.encode(resized, ImageFormat.JPG, quality.toInt())
                            }
                            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            withContext(Dispatchers.Main) {
                                outputBytes = bytes
                                preview = decoded
                                exported = null
                            }
                            "压缩完成：${bytes.size / 1024} KB，输出 ${decoded.width}×${decoded.height}（原图 ${original.width}×${original.height}）"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.busy,
                )
                outputBytes?.let { bytes ->
                    PrimaryButton(
                        "保存压缩结果",
                        onClick = {
                            runCatching {
                                ExportStore.saveBytes(
                                    context,
                                    "压缩_${System.currentTimeMillis()}.jpg",
                                    "image/jpeg",
                                    bytes,
                                )
                            }.onSuccess { saved ->
                                exported = saved
                                state.reset("已保存到 下载/KaishanToolbox/${saved.displayName}（${bytes.size / 1024} KB）")
                            }.onFailure { state.error = it.message }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ExportActions(exported, "image/jpeg")
            }
            ImagePreview(preview)
        }
        ProgressPanel(state)
    }
}

@Composable
fun ImageFormatScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var outputBytes by remember { mutableStateOf<ByteArray?>(null) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var formatIndex by remember { mutableIntStateOf(0) }
    val formats = ImageFormat.entries

    fun load(uri: Uri) {
        state.runIo("正在读取图片（支持系统可解码的 HEIC/AVIF）…") {
            val bitmap = ImageLoader.fromUri(context, uri, 4096)
            withContext(Dispatchers.Main) {
                source = bitmap
                preview = null
                outputBytes = null
                exported = null
            }
            "图片已加载：${bitmap.width} × ${bitmap.height}"
        }
    }

    val picker = rememberSingleFilePicker(::load)
    val camera = rememberCameraCapture(::load)
    val format = formats[formatIndex]

    ToolScreen(
        title = "图片格式转换",
        subtitle = "JPG / PNG / WebP / BMP / TIFF · HEIC/AVIF 可作输入",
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
            ImagePreview(source ?: preview)
        }
        SectionCard(title = "输出格式") {
            ChoiceChips(
                options = formats.map { it.label },
                selectedIndex = formatIndex,
                onSelected = {
                    formatIndex = it
                    outputBytes = null
                    preview = null
                    exported = null
                },
            )
            InfoText("JPG/PNG/WebP 使用 Android 编码器；BMP/TIFF 使用 OpenCV imgcodecs。HEIC/AVIF 能否读取取决于手机系统解码器。")
            PrimaryButton(
                "转换格式",
                onClick = {
                    val current = source ?: return@PrimaryButton
                    state.runIo("正在转换为 ${format.label}…") {
                        val bytes = ImageTools.encode(current, format, 94)
                        val decoded = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
                        withContext(Dispatchers.Main) {
                            outputBytes = bytes
                            preview = decoded
                            exported = null
                        }
                        val previewInfo = decoded?.let { "，${it.width}×${it.height}" }.orEmpty()
                        "转换成功：${bytes.size / 1024} KB（${format.label}$previewInfo）"
                    }
                },
                enabled = source != null && !state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
            outputBytes?.let { bytes ->
                PrimaryButton(
                    "保存 ${format.label}",
                    onClick = {
                        runCatching {
                            ExportStore.saveBytes(
                                context,
                                "转换_${System.currentTimeMillis()}.${format.extension}",
                                format.mimeType,
                                bytes,
                            )
                        }.onSuccess { saved ->
                            exported = saved
                            state.reset("已保存到 下载/KaishanToolbox/${saved.displayName}")
                        }.onFailure { state.error = it.message }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            ExportActions(exported, format.mimeType)
        }
        ProgressPanel(state)
    }
}

@Composable
fun ImageStitchSplitScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var images by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var results by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var modeIndex by remember { mutableIntStateOf(0) }
    var parts by remember { mutableIntStateOf(3) }
    val modes = listOf("纵向拼接", "横向拼接", "2 列网格", "切分长图")
    val partsOptions = listOf("2 份", "3 份", "4 份", "5 份")

    val picker = rememberMultipleFilePicker { uris ->
        state.runIo("正在读取 ${uris.size} 张图片…") {
            val loaded = uris.map { ImageLoader.fromUri(context, it, 2400) }
            withContext(Dispatchers.Main) {
                images = loaded
                results = emptyList()
                exported = null
            }
            "已选择 ${loaded.size} 张图片"
        }
    }

    ToolScreen(
        title = "图片拼接与分割",
        subtitle = "长图拼接 · 2 列网格 · 长图等分切分",
        onBack = onBack,
    ) {
        SectionCard(title = "选择图片") {
            PrimaryButton(
                "选择多张图片",
                onClick = { picker.launch(arrayOf("image/*")) },
                modifier = Modifier.fillMaxWidth(),
            )
            InfoText(if (images.isEmpty()) "尚未选择图片" else "已选择 ${images.size} 张图片")
            ImagePreview(images.firstOrNull())
        }
        SectionCard(title = "处理方式") {
            ChoiceChips(
                options = modes,
                selectedIndex = modeIndex,
                onSelected = {
                    modeIndex = it
                    results = emptyList()
                    exported = null
                },
            )
            if (modeIndex == 3) {
                ChoiceChips(
                    options = partsOptions,
                    selectedIndex = parts - 2,
                    onSelected = { parts = it + 2 },
                )
                InfoText("切分使用第一张图片，适合把长截图或长笔记拆成多页。")
            } else {
                InfoText("纵向/横向会按统一最大边长对齐；2 列网格按行排列。")
            }
            PrimaryButton(
                if (modeIndex == 3) "开始切分" else "开始拼接",
                onClick = {
                    if (images.isEmpty()) return@PrimaryButton
                    state.runIo("正在处理图片…") {
                        val output = when (modeIndex) {
                            0 -> listOf(ImageTools.stitch(images, columns = 1))
                            1 -> listOf(ImageTools.stitch(images, columns = images.size))
                            2 -> listOf(ImageTools.stitch(images, columns = 2))
                            else -> ImageTools.split(images.first(), parts)
                        }
                        withContext(Dispatchers.Main) {
                            results = output
                            exported = null
                        }
                        if (modeIndex == 3) "已切分为 ${output.size} 张图片" else "拼接完成：${output.first().width} × ${output.first().height}"
                    }
                },
                enabled = images.isNotEmpty() && !state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (results.isNotEmpty()) {
            SectionCard(title = "结果（${results.size} 张）") {
                ImagePreview(results.first())
                PrimaryButton(
                    "保存全部图片",
                    onClick = {
                        state.runIo("正在保存 ${results.size} 张图片…") {
                            val names = BatchNamer.names(
                                prefix = if (modeIndex == 3) "切分" else "拼接",
                                extension = "jpg",
                                count = results.size,
                            )
                            var savedLast: ExportedFile? = null
                            results.forEachIndexed { index, bitmap ->
                                val saved = ExportStore.saveBytes(
                                    context,
                                    names[index],
                                    "image/jpeg",
                                    ImageTools.encode(bitmap, ImageFormat.JPG, 94),
                                )
                                savedLast = saved
                            }
                            withContext(Dispatchers.Main) { exported = savedLast }
                            "已保存 ${results.size} 张到 下载/KaishanToolbox"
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
fun PrivacyMaskScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var result by remember { mutableStateOf<Bitmap?>(null) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var selection by remember { mutableStateOf(RectF(0.22f, 0.22f, 0.68f, 0.52f)) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var watermark by remember { mutableStateOf("仅用于校内提交") }

    fun load(uri: Uri) {
        state.runIo("正在读取图片…") {
            val bitmap = ImageLoader.fromUri(context, uri, 3000)
            withContext(Dispatchers.Main) {
                source = bitmap
                result = null
                exported = null
            }
            "图片已加载，请拖动预览区域框选遮挡范围"
        }
    }

    val picker = rememberSingleFilePicker(::load)
    val camera = rememberCameraCapture(::load)

    ToolScreen(
        title = "隐私遮挡",
        subtitle = "马赛克 · 模糊 · 文字水印 · 重新编码去 EXIF",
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
        source?.let { original ->
            val display = result ?: original
            SectionCard(title = "框选遮挡区域") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(display.width.toFloat() / display.height)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(display) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val start = Offset(
                                        (offset.x / size.width).coerceIn(0f, 1f),
                                        (offset.y / size.height).coerceIn(0f, 1f),
                                    )
                                    dragStart = start
                                    selection = RectF(start.x, start.y, start.x, start.y)
                                },
                                onDragEnd = { dragStart = null },
                                onDragCancel = { dragStart = null },
                            ) { change, _ ->
                                val start = dragStart ?: return@detectDragGestures
                                val end = Offset(
                                    (change.position.x / size.width).coerceIn(0f, 1f),
                                    (change.position.y / size.height).coerceIn(0f, 1f),
                                )
                                selection = RectF(
                                    min(start.x, end.x),
                                    min(start.y, end.y),
                                    max(start.x, end.x),
                                    max(start.y, end.y),
                                )
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = display.asImageBitmap(),
                        contentDescription = "隐私遮挡预览",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val left = selection.left * size.width
                        val top = selection.top * size.height
                        val width = (selection.right - selection.left) * size.width
                        val height = (selection.bottom - selection.top) * size.height
                        drawRect(
                            color = Color(0xFFFF6B00),
                            topLeft = Offset(left, top),
                            size = Size(width, height),
                            style = Stroke(width = 4.dp.toPx()),
                        )
                        drawRect(
                            color = Color(0x33FF6B00),
                            topLeft = Offset(left, top),
                            size = Size(width, height),
                        )
                    }
                }
                InfoText("在图片上按住并拖动可重新框选矩形区域。")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrimaryButton(
                        "马赛克",
                        onClick = {
                            val current = result ?: original
                            state.runIo("正在添加马赛克…") {
                                val masked = ImageTools.mosaic(current, selection, 26)
                                withContext(Dispatchers.Main) {
                                    result = masked
                                    exported = null
                                }
                                "马赛克已应用"
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        "高斯模糊",
                        onClick = {
                            val current = result ?: original
                            state.runIo("正在模糊选中区域…") {
                                val masked = ImageTools.blur(current, selection, 31)
                                withContext(Dispatchers.Main) {
                                    result = masked
                                    exported = null
                                }
                                "模糊已应用"
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            SectionCard(title = "文字水印与元数据") {
                OutlinedTextField(
                    value = watermark,
                    onValueChange = { watermark = it },
                    label = { Text("水印文字") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrimaryButton(
                        "添加文字水印",
                        onClick = {
                            val current = result ?: original
                            if (watermark.isBlank()) return@PrimaryButton
                            state.runIo("正在添加水印…") {
                                val marked = ImageTools.addWatermark(current, watermark.trim())
                                withContext(Dispatchers.Main) {
                                    result = marked
                                    exported = null
                                }
                                "水印已添加"
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        "去 EXIF 副本",
                        onClick = {
                            result = original.copy(Bitmap.Config.ARGB_8888, true)
                            exported = null
                            state.reset("已准备去 EXIF 副本；保存时会重新编码，不保留定位等元数据")
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                ImagePreview(result)
                PrimaryButton(
                    "保存 JPG",
                    onClick = {
                        val current = result ?: original
                        state.runIo("正在重新编码并保存…") {
                            val saved = ExportStore.saveBytes(
                                context,
                                "隐私处理_${System.currentTimeMillis()}.jpg",
                                "image/jpeg",
                                ImageTools.encode(current, ImageFormat.JPG, 94),
                            )
                            withContext(Dispatchers.Main) { exported = saved }
                            "已保存到 下载/KaishanToolbox/${saved.displayName}（已重新编码，不含原 EXIF）"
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

