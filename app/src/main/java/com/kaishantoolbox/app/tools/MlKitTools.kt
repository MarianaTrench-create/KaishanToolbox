package com.kaishantoolbox.app.tools

import android.graphics.Bitmap
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.tasks.await
import java.nio.ByteOrder

data class BarcodeResult(
    val value: String,
    val format: Int,
    val url: String?,
)

object MlKitTools {
    private val textRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    private val barcodeScanner by lazy {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                .build(),
        )
    }

    private val segmenter by lazy {
        Segmentation.getClient(
            SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .build(),
        )
    }

    suspend fun recognizeText(bitmap: Bitmap): String {
        val image = InputImage.fromBitmap(bitmap, 0)
        return textRecognizer.process(image).await().text.trim()
    }

    suspend fun recognizeBarcode(bitmap: Bitmap): BarcodeResult {
        val image = InputImage.fromBitmap(bitmap, 0)
        val barcodes = barcodeScanner.process(image).await()
        val first = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
            ?: error("没有识别到二维码或条码")
        return BarcodeResult(
            value = first.rawValue.orEmpty(),
            format = first.format,
            url = first.url?.url,
        )
    }

    suspend fun portraitMask(bitmap: Bitmap): MaskData {
        val image = InputImage.fromBitmap(bitmap, 0)
        val mask = segmenter.process(image).await()
        val buffer = mask.buffer.duplicate().order(ByteOrder.nativeOrder())
        buffer.rewind()
        val values = FloatArray(mask.width * mask.height)
        for (index in values.indices) {
            values[index] = buffer.float.coerceIn(0f, 1f)
        }
        return MaskData(
            width = mask.width,
            height = mask.height,
            confidence = values,
        )
    }

    data class MaskData(
        val width: Int,
        val height: Int,
        val confidence: FloatArray,
    )
}

