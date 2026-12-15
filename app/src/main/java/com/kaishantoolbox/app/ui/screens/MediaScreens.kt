package com.kaishantoolbox.app.ui.screens

import android.content.Intent
import android.graphics.Bitmap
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.kaishantoolbox.app.core.ExportStore
import com.kaishantoolbox.app.core.ExportedFile
import com.kaishantoolbox.app.tools.BarcodeResult
import com.kaishantoolbox.app.tools.ImageFormat
import com.kaishantoolbox.app.tools.ImageLoader
import com.kaishantoolbox.app.tools.ImageTools
import com.kaishantoolbox.app.tools.MlKitTools
import com.kaishantoolbox.app.tools.QrTools
import com.kaishantoolbox.app.tools.VideoInfo
import com.kaishantoolbox.app.tools.VideoTools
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
import java.io.File
import java.util.Locale

@Composable
fun VideoScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = rememberToolTaskState()
    var inputFile by remember { mutableStateOf<File?>(null) }
    var inputName by remember { mutableStateOf("") }
    var info by remember { mutableStateOf<VideoInfo?>(null) }
    var targetMb by remember { mutableStateOf(5f) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }

    val picker = rememberSingleFilePicker { uri ->
        state.runIo("正在读取视频信息…") {
            val name = ExportStore.displayName(context, uri, "video.mp4")
            val file = ExportStore.copyUriToWorkFile(context, uri, "video", "video.mp4")
            val metadata = VideoTools.inspect(file)
            withContext(Dispatchers.Main) {
                inputFile = file
                inputName = name
                info = metadata
                exported = null
                targetMb = (metadata.sizeBytes / (1024f * 1024f) * 0.6f).coerceIn(0.5f, 50f)
            }
            "已选择 $name"
        }
    }

    ToolScreen(
        title = "视频压缩",
        subtitle = "AndroidX Media3 Transformer · H.264 + AAC MP4",
        onBack = onBack,
    ) {
        SectionCard(title = "选择视频") {
            PrimaryButton(
                "选择视频",
                onClick = { picker.launch(arrayOf("video/*")) },
                modifier = Modifier.fillMaxWidth(),
            )
            InfoText(if (inputName.isBlank()) "尚未选择视频" else inputName)
            info?.let { metadata ->
                InfoText(
                    "时长 ${String.format(Locale.CHINA, "%.1f", metadata.durationMs / 1000f)} 秒 · " +
                        "${metadata.width}×${metadata.height} · " +
                        "${String.format(Locale.CHINA, "%.2f", metadata.sizeBytes / (1024f * 1024f))} MB",
                )
            }
        }
        SectionCard(title = "压缩目标") {
            LabeledSlider(
                label = "目标大小",
                value = targetMb,
                onValueChange = { targetMb = it },
                valueRange = 0.5f..50f,
                valueText = String.format(Locale.CHINA, "%.1f MB", targetMb),
            )
            InfoText("按目标 MB 自动计算视频码率，并预留约 96 kbps 音频与容器余量。")
            PrimaryButton(
                "压缩为 MP4",
                onClick = {
                    val file = inputFile ?: return@PrimaryButton
                    state.runIo("正在使用 Media3 转码，请保持应用在前台…") {
                        val output = ExportStore.newWorkFile(context, "compressed", "mp4")
                        val result = VideoTools.compress(context, file, targetMb.toDouble(), output)
                        val saved = ExportStore.saveFile(
                            context,
                            output,
                            "压缩视频_${System.currentTimeMillis()}.mp4",
                            "video/mp4",
                        )
                        withContext(Dispatchers.Main) { exported = saved }
                        "压缩完成：${file.length() / 1024} KB → ${result.sizeBytes / 1024} KB，" +
                            "视频码率 ${result.videoBitrateKbps} kbps，已保存到下载目录"
                    }
                },
                enabled = inputFile != null && !state.busy,
                modifier = Modifier.fillMaxWidth(),
            )
            ExportActions(exported, "video/mp4")
        }
        ProgressPanel(state)
    }
}

@Composable
fun QrScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val state = rememberToolTaskState()
    var modeIndex by remember { mutableIntStateOf(0) }
    var content by remember { mutableStateOf("https://github.com/MarianaTrench-create/KaishanToolbox") }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var exported by remember { mutableStateOf<ExportedFile?>(null) }
    var scanSource by remember { mutableStateOf<Bitmap?>(null) }
    var scanResult by remember { mutableStateOf<BarcodeResult?>(null) }

    fun scan(uri: Uri) {
        state.runIo("正在识别二维码与条码…") {
            val bitmap = ImageLoader.fromUri(context, uri, 2600)
            val result = MlKitTools.recognizeBarcode(bitmap)
            withContext(Dispatchers.Main) {
                scanSource = bitmap
                scanResult = result
            }
            "识别成功"
        }
    }

    val picker = rememberSingleFilePicker(::scan)
    val camera = rememberCameraCapture(::scan)

    ToolScreen(
        title = "二维码",
        subtitle = "ZXing 生成 · ML Kit 本地识别二维码/条码",
        onBack = onBack,
    ) {
        SectionCard(title = "模式") {
            ChoiceChips(
                options = listOf("生成二维码", "识别二维码"),
                selectedIndex = modeIndex,
                onSelected = {
                    modeIndex = it
                    exported = null
                    state.reset()
                },
            )
        }
        if (modeIndex == 0) {
            SectionCard(title = "生成二维码") {
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("文本、网址或任意内容") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                PrimaryButton(
                    "生成二维码",
                    onClick = {
                        state.runIo("正在生成二维码…") {
                            val bitmap = QrTools.generate(content.trim())
                            withContext(Dispatchers.Main) {
                                qrBitmap = bitmap
                                exported = null
                            }
                            "二维码已生成"
                        }
                    },
                    enabled = content.isNotBlank() && !state.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                ImagePreview(qrBitmap)
                if (qrBitmap != null) {
                    PrimaryButton(
                        "保存 PNG",
                        onClick = {
                            val current = qrBitmap ?: return@PrimaryButton
                            state.runIo("正在保存二维码…") {
                                val saved = ExportStore.saveBytes(
                                    context,
                                    "二维码_${System.currentTimeMillis()}.png",
                                    "image/png",
                                    ImageTools.encode(current, ImageFormat.PNG),
                                )
                                withContext(Dispatchers.Main) { exported = saved }
                                "已保存到 下载/KaishanToolbox/${saved.displayName}"
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ExportActions(exported, "image/png")
            }
        } else {
            SectionCard(title = "识别二维码或条码") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrimaryButton("拍照识别", camera, Modifier.weight(1f))
                    SecondaryButton(
                        "选择图片",
                        onClick = { picker.launch(arrayOf("image/*")) },
                        modifier = Modifier.weight(1f),
                    )
                }
                ImagePreview(scanSource)
                scanResult?.let { result ->
                    OutlinedTextField(
                        value = result.value,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("识别内容") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                    )
                    result.url?.let { url ->
                        InfoText("链接：$url")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PrimaryButton(
                            "复制内容",
                            onClick = {
                                clipboard.setText(AnnotatedString(result.value))
                                state.reset("已复制识别内容")
                            },
                            modifier = Modifier.weight(1f),
                        )
                        if (result.url != null) {
                            SecondaryButton(
                                "在浏览器打开",
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(result.url)),
                                        )
                                    }.onFailure { state.error = "无法打开链接：${it.message}" }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
        ProgressPanel(state)
    }
}

