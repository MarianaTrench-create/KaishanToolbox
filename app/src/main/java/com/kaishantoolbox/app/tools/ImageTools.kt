package com.kaishantoolbox.app.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import com.kaishantoolbox.app.core.CompressionMath
import com.kaishantoolbox.app.core.DocumentGeometry
import com.kaishantoolbox.app.core.ExportStore
import com.kaishantoolbox.app.core.IdPhotoSpec
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import org.opencv.photo.Photo
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ImageFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
) {
    JPG("JPG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WebP", "webp", "image/webp"),
    BMP("BMP", "bmp", "image/bmp"),
    TIFF("TIFF", "tiff", "image/tiff"),
}

data class NormPoint(val x: Float, val y: Float)

data class EditorStroke(
    val points: List<NormPoint>,
    val color: Int,
    val width: Float,
)

data class EditorText(
    val text: String,
    val x: Float,
    val y: Float,
    val color: Int = Color.RED,
    val size: Float = 0.08f,
)

data class EditorRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val color: Int = Color.RED,
    val strokeWidth: Float = 0.008f,
)

object ImageLoader {
    fun fromUri(context: Context, uri: Uri, maxDimension: Int = 4096): Bitmap =
        runCatching {
            decodeImageDecoder(ImageDecoder.createSource(context.contentResolver, uri), maxDimension)
        }
            .recoverCatching {
                val file = ExportStore.copyUriToWorkFile(context, uri, "decode", fallbackName = "image.bin")
                fromFile(file, maxDimension)
            }
            .getOrThrow()

    fun fromFile(file: File, maxDimension: Int = 4096): Bitmap =
        runCatching {
            decodeImageDecoder(ImageDecoder.createSource(file), maxDimension)
        }
            .recoverCatching { decodeWithOpenCv(file, maxDimension) }
            .recoverCatching {
                BitmapFactory.decodeFile(file.absolutePath)
                    ?: error("无法读取图片：${file.name}")
            }
            .getOrThrow()

    private fun decodeImageDecoder(imageSource: ImageDecoder.Source, maxDimension: Int): Bitmap =
        ImageDecoder.decodeBitmap(imageSource) { decoder, info, _ ->
            val width = info.size.width
            val height = info.size.height
            if (width > 0 && height > 0) {
                val target = CompressionMath.fitWithin(width, height, maxDimension)
                decoder.setTargetSize(target.width, target.height)
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }

    private fun decodeWithOpenCv(file: File, maxDimension: Int): Bitmap {
        val loaded = Imgcodecs.imread(file.absolutePath, Imgcodecs.IMREAD_UNCHANGED)
        check(!loaded.empty()) { "当前设备不支持解码 ${file.extension.uppercase()} 图片" }
        val rgba = Mat()
        try {
            when (loaded.channels()) {
                1 -> Imgproc.cvtColor(loaded, rgba, Imgproc.COLOR_GRAY2RGBA)
                3 -> Imgproc.cvtColor(loaded, rgba, Imgproc.COLOR_BGR2RGBA)
                4 -> Imgproc.cvtColor(loaded, rgba, Imgproc.COLOR_BGRA2RGBA)
                else -> error("不支持的图片通道数")
            }
            val target = CompressionMath.fitWithin(rgba.cols(), rgba.rows(), maxDimension)
            val resized = if (target.width != rgba.cols() || target.height != rgba.rows()) {
                Mat().also {
                    Imgproc.resize(rgba, it, Size(target.width.toDouble(), target.height.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
                }
            } else {
                rgba.clone()
            }
            return Bitmap.createBitmap(resized.cols(), resized.rows(), Bitmap.Config.ARGB_8888).also {
                Utils.matToBitmap(resized, it)
                resized.release()
            }
        } finally {
            loaded.release()
            rgba.release()
        }
    }
}

object ImageTools {
    fun enhance(bitmap: Bitmap): Bitmap {
        val rgba = bitmap.toRgbaMat()
        val rgb = Mat()
        val lab = Mat()
        val channels = ArrayList<Mat>()
        val merged = Mat()
        val enhancedRgb = Mat()
        val resultRgba = Mat()
        try {
            Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
            Imgproc.cvtColor(rgb, lab, Imgproc.COLOR_RGB2Lab)
            Core.split(lab, channels)
            val clahe = Imgproc.createCLAHE(2.2, Size(8.0, 8.0))
            clahe.apply(channels[0], channels[0])
            Core.merge(channels, merged)
            Imgproc.cvtColor(merged, enhancedRgb, Imgproc.COLOR_Lab2RGB)
            Imgproc.cvtColor(enhancedRgb, resultRgba, Imgproc.COLOR_RGB2RGBA)
            return resultRgba.toBitmap()
        } finally {
            listOf(rgba, rgb, lab, merged, enhancedRgb, resultRgba).forEach { it.release() }
            channels.forEach { it.release() }
        }
    }

    fun blackWhite(bitmap: Bitmap, blockSize: Int = 31, constant: Double = 10.0): Bitmap {
        val rgba = bitmap.toRgbaMat()
        val gray = Mat()
        val binary = Mat()
        val result = Mat()
        try {
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            val safeBlock = blockSize.coerceAtLeast(3).let { if (it % 2 == 0) it + 1 else it }
                .coerceAtMost(min(gray.cols(), gray.rows()).let { if (it % 2 == 0) it - 1 else it }.coerceAtLeast(3))
            Imgproc.adaptiveThreshold(
                gray,
                binary,
                255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY,
                safeBlock,
                constant,
            )
            Imgproc.cvtColor(binary, result, Imgproc.COLOR_GRAY2RGBA)
            return result.toBitmap()
        } finally {
            listOf(rgba, gray, binary, result).forEach { it.release() }
        }
    }

    fun restoreWorksheet(bitmap: Bitmap, saturationThreshold: Int = 55): Bitmap {
        val rgba = bitmap.toRgbaMat()
        val rgb = Mat()
        val hsv = Mat()
        val mask = Mat()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
        val inpainted = Mat()
        val result = Mat()
        try {
            Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
            Imgproc.cvtColor(rgb, hsv, Imgproc.COLOR_RGB2HSV)
            Core.inRange(
                hsv,
                Scalar(0.0, saturationThreshold.toDouble().coerceIn(1.0, 255.0), 35.0),
                Scalar(180.0, 255.0, 255.0),
                mask,
            )
            Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_OPEN, kernel)
            Imgproc.dilate(mask, mask, kernel)
            Photo.inpaint(rgb, mask, inpainted, 5.0, Photo.INPAINT_TELEA)
            Imgproc.cvtColor(inpainted, result, Imgproc.COLOR_RGB2RGBA)
            return result.toBitmap()
        } finally {
            listOf(rgba, rgb, hsv, mask, kernel, inpainted, result).forEach { it.release() }
        }
    }

    fun detectAndCorrectDocument(bitmap: Bitmap): Bitmap {
        val full = bitmap.toRgbaMat()
        val small = Mat()
        val gray = Mat()
        val blurred = Mat()
        val edges = Mat()
        val hierarchy = Mat()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
        try {
            val detectSize = CompressionMath.fitWithin(bitmap.width, bitmap.height, 1200)
            val scaleX = bitmap.width.toDouble() / detectSize.width
            val scaleY = bitmap.height.toDouble() / detectSize.height
            if (detectSize.width != bitmap.width || detectSize.height != bitmap.height) {
                Imgproc.resize(full, small, Size(detectSize.width.toDouble(), detectSize.height.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
            } else {
                full.copyTo(small)
            }
            Imgproc.cvtColor(small, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)
            Imgproc.Canny(blurred, edges, 45.0, 140.0)
            Imgproc.dilate(edges, edges, kernel)
            val contours = ArrayList<MatOfPoint>()
            Imgproc.findContours(edges, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
            val imageArea = detectSize.width.toDouble() * detectSize.height.toDouble()
            val ordered = contours.asSequence()
                .filter { Imgproc.contourArea(it) > imageArea * 0.12 }
                .sortedByDescending { Imgproc.contourArea(it) }
                .mapNotNull { contour ->
                    val contour2f = MatOfPoint2f(*contour.toArray())
                    val approx = MatOfPoint2f()
                    Imgproc.approxPolyDP(contour2f, approx, 0.02 * Imgproc.arcLength(contour2f, true), true)
                    contour2f.release()
                    val points = approx.toArray()
                    approx.release()
                    if (points.size == 4) {
                        DocumentGeometry.orderCorners(
                            points.map { DocumentGeometry.Point((it.x * scaleX).toFloat(), (it.y * scaleY).toFloat()) },
                        )
                    } else {
                        null
                    }
                }
                .firstOrNull()

            val corners = ordered ?: listOf(
                DocumentGeometry.Point(bitmap.width * 0.04f, bitmap.height * 0.04f),
                DocumentGeometry.Point(bitmap.width * 0.96f, bitmap.height * 0.04f),
                DocumentGeometry.Point(bitmap.width * 0.96f, bitmap.height * 0.96f),
                DocumentGeometry.Point(bitmap.width * 0.04f, bitmap.height * 0.96f),
            )
            val (targetWidth, targetHeight) = DocumentGeometry.targetSize(corners)
            val srcPoints = MatOfPoint2f(
                Point(corners[0].x.toDouble(), corners[0].y.toDouble()),
                Point(corners[1].x.toDouble(), corners[1].y.toDouble()),
                Point(corners[2].x.toDouble(), corners[2].y.toDouble()),
                Point(corners[3].x.toDouble(), corners[3].y.toDouble()),
            )
            val dstPoints = MatOfPoint2f(
                Point(0.0, 0.0),
                Point((targetWidth - 1).toDouble(), 0.0),
                Point((targetWidth - 1).toDouble(), (targetHeight - 1).toDouble()),
                Point(0.0, (targetHeight - 1).toDouble()),
            )
            val transform = Imgproc.getPerspectiveTransform(srcPoints, dstPoints)
            val warped = Mat()
            Imgproc.warpPerspective(
                full,
                warped,
                transform,
                Size(targetWidth.toDouble(), targetHeight.toDouble()),
                Imgproc.INTER_CUBIC,
                Core.BORDER_REPLICATE,
                Scalar(255.0, 255.0, 255.0, 255.0),
            )
            srcPoints.release()
            dstPoints.release()
            transform.release()
            return warped.toBitmap().also { warped.release() }
        } finally {
            listOf(full, small, gray, blurred, edges, hierarchy, kernel).forEach { it.release() }
        }
    }

    fun grabCut(bitmap: Bitmap): Bitmap {
        val rgba = bitmap.toRgbaMat()
        val rgb = Mat()
        val mask = Mat.zeros(rgba.rows(), rgba.cols(), CvType.CV_8UC1)
        val bgdModel = Mat.zeros(1, 65, CvType.CV_64FC1)
        val fgdModel = Mat.zeros(1, 65, CvType.CV_64FC1)
        val fg1 = Mat()
        val fg2 = Mat()
        val foregroundMask = Mat()
        val channels = ArrayList<Mat>()
        val output = Mat()
        try {
            Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
            val insetX = max(4, (rgba.cols() * 0.08).toInt())
            val insetY = max(4, (rgba.rows() * 0.08).toInt())
            val rect = org.opencv.core.Rect(
                insetX,
                insetY,
                max(2, rgba.cols() - insetX * 2),
                max(2, rgba.rows() - insetY * 2),
            )
            Imgproc.grabCut(rgb, mask, rect, bgdModel, fgdModel, 3, Imgproc.GC_INIT_WITH_RECT)
            Core.compare(mask, Scalar(Imgproc.GC_FGD.toDouble()), fg1, Core.CMP_EQ)
            Core.compare(mask, Scalar(Imgproc.GC_PR_FGD.toDouble()), fg2, Core.CMP_EQ)
            Core.bitwise_or(fg1, fg2, foregroundMask)
            Core.split(rgba, channels)
            val merged = listOf(channels[0], channels[1], channels[2], foregroundMask)
            Core.merge(merged, output)
            return output.toBitmap()
        } finally {
            listOf(rgba, rgb, mask, bgdModel, fgdModel, fg1, fg2, foregroundMask, output).forEach { it.release() }
            channels.forEach { it.release() }
        }
    }

    fun applyPortraitMask(bitmap: Bitmap, mask: MlKitTools.MaskData): Bitmap {
        val src = bitmap.toRgbaMat()
        val confidence = Mat(mask.height, mask.width, CvType.CV_32FC1)
        val resized = Mat()
        val scaled = Mat()
        val mask8 = Mat()
        val channels = ArrayList<Mat>()
        val output = Mat()
        try {
            confidence.put(0, 0, mask.confidence)
            Imgproc.resize(confidence, resized, src.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
            Core.multiply(resized, Scalar(255.0), scaled)
            scaled.convertTo(mask8, CvType.CV_8UC1)
            Core.split(src, channels)
            val merged = listOf(channels[0], channels[1], channels[2], mask8)
            Core.merge(merged, output)
            return output.toBitmap()
        } finally {
            listOf(src, confidence, resized, scaled, mask8, output).forEach { it.release() }
            channels.forEach { it.release() }
        }
    }

    fun mosaic(bitmap: Bitmap, normalizedRect: RectF, blockSize: Int = 24): Bitmap {
        val rgba = bitmap.toRgbaMat()
        try {
            val rect = normalizedRect.toPixelRect(bitmap.width, bitmap.height)
            if (rect.width <= 0 || rect.height <= 0) return bitmap.copy(Bitmap.Config.ARGB_8888, true)
            val roi = rgba.submat(rect)
            val block = blockSize.coerceAtLeast(4)
            val small = Mat()
            val enlarged = Mat()
            try {
                Imgproc.resize(
                    roi,
                    small,
                    Size(max(1, rect.width / block).toDouble(), max(1, rect.height / block).toDouble()),
                    0.0,
                    0.0,
                    Imgproc.INTER_AREA,
                )
                Imgproc.resize(small, enlarged, roi.size(), 0.0, 0.0, Imgproc.INTER_NEAREST)
                enlarged.copyTo(roi)
            } finally {
                small.release()
                enlarged.release()
                roi.release()
            }
            return rgba.toBitmap()
        } finally {
            rgba.release()
        }
    }

    fun blur(bitmap: Bitmap, normalizedRect: RectF, radius: Int = 31): Bitmap {
        val rgba = bitmap.toRgbaMat()
        try {
            val rect = normalizedRect.toPixelRect(bitmap.width, bitmap.height)
            if (rect.width <= 0 || rect.height <= 0) return bitmap.copy(Bitmap.Config.ARGB_8888, true)
            val roi = rgba.submat(rect)
            val blurred = Mat()
            try {
                val safeRadius = radius.coerceAtLeast(3).let { if (it % 2 == 0) it + 1 else it }
                Imgproc.GaussianBlur(roi, blurred, Size(safeRadius.toDouble(), safeRadius.toDouble()), 0.0)
                blurred.copyTo(roi)
            } finally {
                blurred.release()
                roi.release()
            }
            return rgba.toBitmap()
        } finally {
            rgba.release()
        }
    }

    fun addWatermark(bitmap: Bitmap, text: String, alpha: Int = 180): Bitmap {
        require(text.isNotBlank()) { "水印文字不能为空" }
        val output = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.alpha = alpha.coerceIn(0, 255)
            textSize = max(28f, output.width * 0.052f)
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(4f, 2f, 2f, Color.BLACK)
        }
        val metrics = paint.fontMetrics
        val x = output.width - paint.measureText(text) - 24f
        val y = output.height - 24f - metrics.descent
        canvas.drawText(text, max(12f, x), y.coerceAtMost(output.height - 12f), paint)
        return output
    }

    fun compressToTarget(
        bitmap: Bitmap,
        targetKb: Int,
        maxDimension: Int? = null,
    ): ByteArray {
        require(targetKb >= 10) { "目标大小不能小于 10 KB" }
        val targetBytes = targetKb * 1024
        val initialMax = maxDimension ?: max(bitmap.width, bitmap.height)
        var smallest = ByteArray(0)
        for (scale in listOf(1.0, 0.86, 0.74, 0.63, 0.52, 0.42, 0.34, 0.27, 0.2)) {
            val scaledMax = max(64, (initialMax * scale).roundToInt())
            val resized = resizeToMax(bitmap, scaledMax)
            try {
                for (quality in 95 downTo 15 step 5) {
                    val bytes = encode(resized, ImageFormat.JPG, quality)
                    if (smallest.isEmpty() || bytes.size < smallest.size) smallest = bytes
                    if (bytes.size <= targetBytes) return bytes
                }
            } finally {
                if (resized !== bitmap) resized.recycle()
            }
        }
        return if (smallest.isEmpty()) encode(bitmap, ImageFormat.JPG, 15) else smallest
    }

    fun encode(bitmap: Bitmap, format: ImageFormat, quality: Int = 92): ByteArray {
        val safeQuality = quality.coerceIn(1, 100)
        if (format == ImageFormat.BMP || format == ImageFormat.TIFF) {
            return encodeWithOpenCv(bitmap, format, safeQuality)
        }
        val compressFormat = when (format) {
            ImageFormat.JPG -> Bitmap.CompressFormat.JPEG
            ImageFormat.PNG -> Bitmap.CompressFormat.PNG
            ImageFormat.WEBP -> webpCompressFormat()
        }
        return ByteArrayOutputStream().use { output ->
            check(bitmap.compress(compressFormat, safeQuality, output)) { "图片编码失败" }
            output.toByteArray()
        }
    }

    fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0) return bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun flip(bitmap: Bitmap, horizontal: Boolean): Bitmap {
        val matrix = Matrix().apply { setScale(if (horizontal) -1f else 1f, if (horizontal) 1f else -1f) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun scale(bitmap: Bitmap, factor: Float): Bitmap {
        require(factor > 0f) { "缩放比例必须大于 0" }
        val newWidth = (bitmap.width * factor).roundToInt().coerceIn(64, 4096)
        val newHeight = (bitmap.height * factor).roundToInt().coerceIn(64, 4096)
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }

    fun eraseStroke(
        bitmap: Bitmap,
        normalizedPoints: List<NormPoint>,
        radius: Float = 0.045f,
    ): Bitmap {
        if (normalizedPoints.isEmpty()) return bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val output = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.TRANSPARENT
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = max(8f, radius * min(output.width, output.height) * 2f)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        if (normalizedPoints.size == 1) {
            val point = normalizedPoints.first()
            canvas.drawCircle(
                point.x * output.width,
                point.y * output.height,
                paint.strokeWidth / 2f,
                paint,
            )
        } else {
            for (index in 1 until normalizedPoints.size) {
                val from = normalizedPoints[index - 1]
                val to = normalizedPoints[index]
                canvas.drawLine(
                    from.x * output.width,
                    from.y * output.height,
                    to.x * output.width,
                    to.y * output.height,
                    paint,
                )
            }
        }
        return output
    }

    fun resize(bitmap: Bitmap, maxDimension: Int): Bitmap = resizeToMax(bitmap, maxDimension)

    fun stitch(
        images: List<Bitmap>,
        columns: Int = 1,
        gap: Int = 12,
        background: Int = Color.WHITE,
    ): Bitmap {
        require(images.isNotEmpty()) { "至少需要一张图片" }
        val cols = columns.coerceIn(1, images.size)
        val cellWidth = images.maxOf { it.width }
        val cellHeight = images.maxOf { it.height }
        val rows = ceil(images.size / cols.toDouble()).toInt()
        val outputWidth = cols * cellWidth + (cols - 1) * gap
        val outputHeight = rows * cellHeight + (rows - 1) * gap
        val output = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(background)
        images.forEachIndexed { index, image ->
            val row = index / cols
            val column = index % cols
            val cellLeft = column * (cellWidth + gap)
            val cellTop = row * (cellHeight + gap)
            val left = cellLeft + (cellWidth - image.width) / 2f
            val top = cellTop + (cellHeight - image.height) / 2f
            canvas.drawBitmap(image, left, top, null)
        }
        return output
    }

    fun split(bitmap: Bitmap, parts: Int): List<Bitmap> {
        require(parts in 2..20) { "切分份数需在 2 到 20 之间" }
        val partHeight = ceil(bitmap.height / parts.toDouble()).toInt().coerceAtLeast(1)
        val result = ArrayList<Bitmap>(parts)
        var top = 0
        while (top < bitmap.height) {
            val height = min(partHeight, bitmap.height - top)
            result += Bitmap.createBitmap(bitmap, 0, top, bitmap.width, height)
            top += height
        }
        return result
    }

    fun makeIdPhoto(
        source: Bitmap,
        spec: IdPhotoSpec,
        background: Int,
        dpi: Int = 300,
    ): Bitmap {
        val target = spec.pixelsAt(dpi)
        val sourceAspect = source.width.toFloat() / source.height
        val targetAspect = target.width.toFloat() / target.height
        val cropWidth: Int
        val cropHeight: Int
        if (sourceAspect > targetAspect) {
            cropHeight = source.height
            cropWidth = (source.height * targetAspect).roundToInt().coerceIn(1, source.width)
        } else {
            cropWidth = source.width
            cropHeight = (source.width / targetAspect).roundToInt().coerceIn(1, source.height)
        }
        val left = (source.width - cropWidth) / 2
        val top = (source.height - cropHeight) / 2
        val cropped = Bitmap.createBitmap(source, left, top, cropWidth, cropHeight)
        val scaled = Bitmap.createScaledBitmap(cropped, target.width, target.height, true)
        val output = Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(background)
        canvas.drawBitmap(scaled, 0f, 0f, null)
        if (cropped !== source) cropped.recycle()
        if (scaled !== cropped) scaled.recycle()
        return output
    }

    fun renderEditor(
        source: Bitmap,
        strokes: List<EditorStroke>,
        texts: List<EditorText>,
        rectangles: List<EditorRect>,
    ): Bitmap {
        val output = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        strokes.forEach { stroke ->
            if (stroke.points.size < 2) return@forEach
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stroke.color
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = max(2f, stroke.width * output.width)
            }
            for (index in 1 until stroke.points.size) {
                val from = stroke.points[index - 1]
                val to = stroke.points[index]
                canvas.drawLine(
                    from.x * output.width,
                    from.y * output.height,
                    to.x * output.width,
                    to.y * output.height,
                    paint,
                )
            }
        }
        rectangles.forEach { rect ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = rect.color
                style = Paint.Style.STROKE
                strokeWidth = max(2f, rect.strokeWidth * output.width)
            }
            canvas.drawRect(
                rect.left * output.width,
                rect.top * output.height,
                rect.right * output.width,
                rect.bottom * output.height,
                paint,
            )
        }
        texts.forEach { text ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = text.color
                textSize = max(18f, text.size * output.height)
                typeface = Typeface.DEFAULT_BOLD
                setShadowLayer(3f, 1f, 1f, Color.BLACK)
            }
            canvas.drawText(text.text, text.x * output.width, text.y * output.height, paint)
        }
        return output
    }

    fun renderDrawingLayer(
        source: Bitmap,
        strokes: List<EditorStroke>,
        rectangles: List<EditorRect>,
        texts: List<EditorText>,
    ): Bitmap = renderEditor(source, strokes, texts, rectangles)

    private fun encodeWithOpenCv(bitmap: Bitmap, format: ImageFormat, quality: Int): ByteArray {
        val rgba = bitmap.toRgbaMat()
        val converted = Mat()
        val encoded = MatOfByte()
        val params = MatOfInt()
        try {
            val hasAlpha = bitmap.hasAlpha()
            if (format == ImageFormat.BMP || format == ImageFormat.TIFF) {
                Imgproc.cvtColor(rgba, converted, Imgproc.COLOR_RGBA2BGR)
            } else if (hasAlpha) {
                Imgproc.cvtColor(rgba, converted, Imgproc.COLOR_RGBA2BGRA)
            } else {
                Imgproc.cvtColor(rgba, converted, Imgproc.COLOR_RGBA2BGR)
            }
            if (format == ImageFormat.JPG) {
                params.fromList(listOf(Imgcodecs.IMWRITE_JPEG_QUALITY, quality))
            } else if (format == ImageFormat.WEBP) {
                params.fromList(listOf(Imgcodecs.IMWRITE_WEBP_QUALITY, quality))
            }
            val extension = ".${format.extension}"
            val ok = Imgcodecs.imencode(extension, converted, encoded, params)
            check(ok && !encoded.empty()) { "OpenCV 不支持输出 ${format.label} 图片" }
            return encoded.toArray()
        } finally {
            listOf(rgba, converted, encoded, params).forEach { runCatching { it.release() } }
        }
    }

    @Suppress("DEPRECATION")
    private fun webpCompressFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }

    private fun resizeToMax(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val target = CompressionMath.fitWithin(bitmap.width, bitmap.height, maxDimension)
        if (target.width == bitmap.width && target.height == bitmap.height) {
            return bitmap.copy(Bitmap.Config.ARGB_8888, true)
        }
        return Bitmap.createScaledBitmap(bitmap, target.width, target.height, true)
    }

    private fun Bitmap.toRgbaMat(): Mat = Mat().also { Utils.bitmapToMat(this, it) }

    private fun Mat.toBitmap(): Bitmap =
        Bitmap.createBitmap(cols(), rows(), Bitmap.Config.ARGB_8888).also { Utils.matToBitmap(this, it) }

    private fun RectF.toPixelRect(width: Int, height: Int): org.opencv.core.Rect {
        val left = (this.left.coerceIn(0f, 1f) * width).roundToInt().coerceIn(0, width - 1)
        val top = (this.top.coerceIn(0f, 1f) * height).roundToInt().coerceIn(0, height - 1)
        val right = (this.right.coerceIn(0f, 1f) * width).roundToInt().coerceIn(left + 1, width)
        val bottom = (this.bottom.coerceIn(0f, 1f) * height).roundToInt().coerceIn(top + 1, height)
        return org.opencv.core.Rect(left, top, right - left, bottom - top)
    }
}

