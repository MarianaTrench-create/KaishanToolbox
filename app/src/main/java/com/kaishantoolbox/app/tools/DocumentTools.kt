package com.kaishantoolbox.app.tools

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.kaishantoolbox.app.core.ExportStore
import com.kaishantoolbox.app.core.FormulaNormalizer
import java.io.File

data class OcrSource(val uri: Uri, val displayName: String, val mimeType: String?)

data class OcrPageResult(
    val label: String,
    val bitmap: Bitmap,
    val text: String,
)

data class OcrResult(
    val pages: List<OcrPageResult>,
    val plainText: String,
)

data class FormulaResult(
    val rawText: String,
    val plainText: String,
    val latex: String,
)

object DocumentTools {
    suspend fun recognize(
        context: Context,
        sources: List<OcrSource>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): OcrResult {
        require(sources.isNotEmpty()) { "请先选择图片或 PDF" }
        val pages = mutableListOf<OcrPageResult>()
        var completed = 0
        sources.forEach { source ->
            val isPdf = source.mimeType == "application/pdf" ||
                source.displayName.endsWith(".pdf", ignoreCase = true)
            if (isPdf) {
                val pdfFile = ExportStore.copyUriToWorkFile(context, source.uri, "ocr_pdf", "document.pdf")
                val count = PdfTools.pageCount(pdfFile)
                for (index in 0 until count) {
                    val bitmap = PdfTools.renderPage(pdfFile, index, 1800)
                    val text = MlKitTools.recognizeText(bitmap)
                    pages += OcrPageResult(
                        label = "${source.displayName} 第 ${index + 1} 页",
                        bitmap = bitmap,
                        text = text,
                    )
                    completed++
                    onProgress(completed, sources.size.coerceAtLeast(count.coerceAtMost(sources.size)))
                }
            } else {
                val bitmap = ImageLoader.fromUri(context, source.uri, 2200)
                val text = MlKitTools.recognizeText(bitmap)
                pages += OcrPageResult(source.displayName, bitmap, text)
                completed++
                onProgress(completed, sources.size)
            }
        }
        val plainText = pages.joinToString("\n\n") { page ->
            "===== ${page.label} =====\n${page.text.ifBlank { "（未识别到文字）" }}"
        }
        return OcrResult(pages, plainText)
    }

    suspend fun recognizeFormula(bitmap: Bitmap): FormulaResult {
        val raw = MlKitTools.recognizeText(bitmap)
        return FormulaResult(
            rawText = raw,
            plainText = FormulaNormalizer.toPlainText(raw),
            latex = FormulaNormalizer.toLatex(raw),
        )
    }

    fun saveSearchablePdf(
        context: Context,
        result: OcrResult,
        output: File,
    ): File = PdfTools.createSearchablePdf(
        context = context,
        pages = result.pages.map { it.bitmap to it.text },
        output = output,
    )
}

