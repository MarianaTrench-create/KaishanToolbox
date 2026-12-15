package com.kaishantoolbox.app.tools

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.kaishantoolbox.app.core.VideoBitrateCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class VideoInfo(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
)

data class VideoCompressionResult(
    val output: File,
    val videoBitrateKbps: Int,
    val sizeBytes: Long,
)

object VideoTools {
    fun inspect(file: File): VideoInfo {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?: error("无法读取视频时长")
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()
                ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()
                ?: 0
            return VideoInfo(
                durationMs = duration,
                width = width,
                height = height,
                sizeBytes = file.length(),
            )
        } finally {
            retriever.release()
        }
    }

    @OptIn(UnstableApi::class)
    suspend fun compress(
        context: Context,
        input: File,
        targetMb: Double,
        output: File,
    ): VideoCompressionResult {
        require(targetMb >= 0.2) { "目标大小不能小于 0.2 MB" }
        val info = inspect(input)
        val bitrateKbps = VideoBitrateCalculator.videoBitrateKbps(info.durationMs, targetMb, 96)
        output.parentFile?.mkdirs()
        if (output.exists()) output.delete()

        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                val videoSettings = VideoEncoderSettings.Builder()
                    .setBitrate(bitrateKbps * 1000)
                    .build()
                val audioSettings = AudioEncoderSettings.Builder()
                    .setBitrate(96_000)
                    .build()
                val encoderFactory = DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(videoSettings)
                    .setRequestedAudioEncoderSettings(audioSettings)
                    .setEnableFallback(true)
                    .build()
                val transformer = Transformer.Builder(context)
                    .setLooper(Looper.getMainLooper())
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(encoderFactory)
                    .addListener(
                        object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                if (continuation.isActive) {
                                    if (!output.exists()) {
                                        continuation.resumeWithException(IllegalStateException("转码完成但未生成文件"))
                                    } else {
                                        continuation.resume(
                                            VideoCompressionResult(
                                                output = output,
                                                videoBitrateKbps = bitrateKbps,
                                                sizeBytes = output.length(),
                                            ),
                                        )
                                    }
                                }
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException,
                            ) {
                                if (continuation.isActive) {
                                    continuation.resumeWithException(
                                        IllegalStateException(
                                            "视频转码失败（${exportException.errorCodeName}）：${exportException.message}",
                                            exportException,
                                        ),
                                    )
                                }
                            }
                        },
                    )
                    .build()
                continuation.invokeOnCancellation { transformer.cancel() }
                val mediaItem = MediaItem.fromUri(Uri.fromFile(input))
                transformer.start(
                    EditedMediaItem.Builder(mediaItem).build(),
                    output.absolutePath,
                )
            }
        }
        return VideoCompressionResult(output, bitrateKbps, output.length())
    }
}

