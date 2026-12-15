package com.kaishantoolbox.app.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.kaishantoolbox.app.core.PageRangeParser
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTerminalField
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import java.io.Closeable
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PdfInfo(val pages: Int, val encrypted: Boolean)

data class PdfFormField(val name: String, val value: String)

object PdfTools {
    private const val FONT_ASSET = "fonts/DroidSansFallbackFull.ttf"

    fun info(file: File): PdfInfo = PDDocument.load(file).use { document ->
        PdfInfo(
            pages = document.numberOfPages,
            encrypted = document.isEncrypted,
        )
    }

    fun pageCount(file: File): Int = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { it.pageCount }
    }

    fun renderPage(file: File, pageIndex: Int, maxWidth: Int = 1600): Bitmap =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                require(pageIndex in 0 until renderer.pageCount) { "页码超出范围" }
                renderer.openPage(pageIndex).use { page ->
                    val scale = min(2.5f, maxWidth.toFloat() / page.width)
                    val width = max(1, (page.width * scale).roundToInt())
                    val height = max(1, (page.height * scale).roundToInt())
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }

    fun renderAllPages(file: File, maxWidth: Int = 1600): List<Bitmap> {
        val count = pageCount(file)
        return (0 until count).map { renderPage(file, it, maxWidth) }
    }

    fun imagesToPdf(
        images: List<Bitmap>,
        output: File,
        jpegQuality: Float? = null,
    ): File {
        require(images.isNotEmpty()) { "至少需要一张图片" }
        PDDocument().use { document ->
            images.forEach { bitmap ->
                val landscape = bitmap.width > bitmap.height
                val pageSize = if (landscape) PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width) else PDRectangle.A4
                val page = PDPage(pageSize)
                document.addPage(page)
                val image = if (jpegQuality != null) {
                    JPEGFactory.createFromImage(document, bitmap, jpegQuality.coerceIn(0.2f, 1f))
                } else {
                    LosslessFactory.createFromImage(document, bitmap)
                }
                val margin = 18f
                val availableWidth = pageSize.width - margin * 2
                val availableHeight = pageSize.height - margin * 2
                val scale = min(availableWidth / image.width, availableHeight / image.height)
                val drawWidth = image.width * scale
                val drawHeight = image.height * scale
                val x = (pageSize.width - drawWidth) / 2f
                val y = (pageSize.height - drawHeight) / 2f
                PDPageContentStream(document, page).use { stream ->
                    stream.drawImage(image, x, y, drawWidth, drawHeight)
                }
            }
            output.parentFile?.mkdirs()
            document.save(output)
        }
        return output
    }

    fun exportPdfPages(pdf: File, outputDir: File, maxWidth: Int = 1800): List<File> {
        outputDir.mkdirs()
        return renderAllPages(pdf, maxWidth).mapIndexed { index, bitmap ->
            val file = File(outputDir, "page_${(index + 1).toString().padStart(2, '0')}.jpg")
            file.outputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)) { "页面图片写入失败" }
            }
            bitmap.recycle()
            file
        }
    }

    fun merge(inputs: List<File>, output: File): File {
        require(inputs.size >= 2) { "至少选择两个 PDF 文件" }
        output.parentFile?.mkdirs()
        val merger = PDFMergerUtility().apply {
            destinationFileName = output.absolutePath
            inputs.forEach { addSource(it) }
        }
        merger.mergeDocuments()
        return output
    }

    fun extractPages(input: File, expression: String, output: File, rotateDegrees: Int = 0): File =
        processPages(input, expression, output, rotateDegrees, deleteMode = false)

    fun deletePages(input: File, expression: String, output: File): File {
        val deleted = PageRangeParser.parse(expression, pageCount(input)).toSet()
        val allIndexes = (1..pageCount(input)).filterNot { it in deleted }
        require(allIndexes.isNotEmpty()) { "不能删除全部页面" }
        return processZeroBasedPages(input, allIndexes.map { it - 1 }, output, 0)
    }

    fun reorderPages(input: File, expression: String, output: File): File {
        val order = PageRangeParser.parse(expression, pageCount(input)).map { it - 1 }
        return processZeroBasedPages(input, order, output, 0)
    }

    fun rotateAll(input: File, degrees: Int, output: File): File {
        val count = pageCount(input)
        return processZeroBasedPages(input, (0 until count).toList(), output, normalizeRotation(degrees))
    }

    fun compress(input: File, output: File, quality: Float = 0.58f, maxWidth: Int = 1400): File {
        val pages = renderAllPages(input, maxWidth)
        try {
            return imagesToPdf(pages, output, jpegQuality = quality)
        } finally {
            pages.forEach { it.recycle() }
        }
    }

    fun createSearchablePdf(
        context: Context,
        pages: List<Pair<Bitmap, String>>,
        output: File,
    ): File {
        require(pages.isNotEmpty()) { "没有可生成 PDF 的页面" }
        PDDocument().use { document ->
            val font = loadFont(context, document)
            pages.forEach { (bitmap, text) ->
                val landscape = bitmap.width > bitmap.height
                val pageSize = if (landscape) PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width) else PDRectangle.A4
                val page = PDPage(pageSize)
                document.addPage(page)
                val image = JPEGFactory.createFromImage(document, bitmap, 0.86f)
                val availableWidth = pageSize.width - 24f
                val availableHeight = pageSize.height - 24f
                val scale = min(availableWidth / image.width, availableHeight / image.height)
                val drawWidth = image.width * scale
                val drawHeight = image.height * scale
                val imageX = (pageSize.width - drawWidth) / 2f
                val imageY = (pageSize.height - drawHeight) / 2f
                PDPageContentStream(document, page).use { stream ->
                    stream.drawImage(image, imageX, imageY, drawWidth, drawHeight)
                    if (text.isNotBlank()) {
                        stream.beginText()
                        stream.setRenderingMode(RenderingMode.NEITHER)
                        stream.setLeading(10f)
                        stream.newLineAtOffset(imageX, pageSize.height - imageY - 12f)
                        text.lineSequence().take(60).forEachIndexed { index, raw ->
                            val line = raw.take(160)
                            if (index == 0) {
                                showMixedText(stream, line, font, 8f)
                            } else {
                                stream.newLine()
                                showMixedText(stream, line, font, 8f)
                            }
                        }
                        stream.endText()
                    }
                }
            }
            output.parentFile?.mkdirs()
            document.save(output)
        }
        return output
    }

    fun listFormFields(input: File): List<PdfFormField> =
        PDDocument.load(input).use { document ->
            val form = document.documentCatalog.acroForm ?: return emptyList()
            form.fields
                .filterIsInstance<PDTerminalField>()
                .map { PdfFormField(it.fullyQualifiedName, it.valueAsString.orEmpty()) }
        }

    fun fillForm(input: File, values: Map<String, String>, output: File): File {
        require(values.isNotEmpty()) { "没有填写内容" }
        PDDocument.load(input).use { document ->
            val form = document.documentCatalog.acroForm ?: error("该 PDF 不包含可填写表单")
            form.fields.filterIsInstance<PDTerminalField>().forEach { field ->
                val value = values[field.fullyQualifiedName] ?: return@forEach
                field.setValue(value)
            }
            form.needAppearances = true
            output.parentFile?.mkdirs()
            document.save(output)
        }
        return output
    }

    fun writeTextPdf(
        context: Context,
        output: File,
        block: SimplePdfWriter.(Context) -> Unit,
    ): File {
        SimplePdfWriter(context, output).use { writer ->
            block(writer, context)
        }
        return output
    }

    class SimplePdfWriter(
        context: Context,
        private val output: File,
    ) : Closeable {
        private val document = PDDocument()
        private val cjkFont: PDFont = loadFont(context, document)
        private val latinFont: PDFont = PDType1Font.HELVETICA
        private val margin = 42f
        private val fontSize = 11f
        private val lineHeight = 16f
        private val pageWidth = PDRectangle.A4.width
        private val pageHeight = PDRectangle.A4.height
        private var page: PDPage? = null
        private var stream: PDPageContentStream? = null
        private var cursorY = pageHeight - margin

        init {
            newPage()
        }

        fun heading(text: String) {
            blankLine()
            writeWrapped(text, fontSize = 16f, boldIndent = 0f)
            blankLine()
        }

        fun paragraph(text: String) {
            if (text.isBlank()) {
                blankLine()
                return
            }
            text.split('\n').forEach { rawLine ->
                val line = rawLine.trimEnd()
                if (line.isEmpty()) {
                    blankLine()
                } else {
                    writeWrapped(line)
                }
            }
        }

        fun tableRow(cells: List<String>) {
            val clean = cells.map { it.replace('\n', ' ').trim() }
            val joined = clean.joinToString("  |  ")
            paragraph(joined)
        }

        fun pageBreak() {
            closeCurrentPage()
            newPage()
        }

        override fun close() {
            closeCurrentPage()
            output.parentFile?.mkdirs()
            document.save(output)
            document.close()
        }

        private fun blankLine() {
            cursorY -= lineHeight
            ensureSpace()
        }

        private fun writeWrapped(text: String, fontSize: Float = this.fontSize, boldIndent: Float = 0f) {
            val maxWidth = pageWidth - margin * 2 - boldIndent
            val lines = wrapText(text, maxWidth, fontSize)
            lines.forEach { line ->
                ensureSpace(fontSize + 4f)
                val content = stream ?: return@forEach
                content.beginText()
                content.newLineAtOffset(margin + boldIndent, cursorY)
                showMixedText(content, line, cjkFont, fontSize)
                content.endText()
                cursorY -= fontSize + 5f
            }
        }

        private fun wrapText(text: String, maxWidth: Float, size: Float): List<String> {
            if (text.isEmpty()) return listOf("")
            val result = mutableListOf<String>()
            val current = StringBuilder()
            var currentWidth = 0f
            for (ch in text) {
                if (ch == '\r') continue
                if (ch.code < 32) continue
                val char = if (ch == '\t') ' ' else ch
                val charWidth = charWidth(char, cjkFont, size)
                if (currentWidth + charWidth > maxWidth && current.isNotEmpty()) {
                    result += current.toString()
                    current.clear()
                    currentWidth = 0f
                }
                current.append(char)
                currentWidth += charWidth
            }
            if (current.isNotEmpty() || result.isEmpty()) result += current.toString()
            return result
        }

        private fun ensureSpace(required: Float = lineHeight) {
            if (cursorY < margin + required) {
                closeCurrentPage()
                newPage()
            }
        }

        private fun newPage() {
            val newPage = PDPage(PDRectangle.A4)
            document.addPage(newPage)
            page = newPage
            stream = PDPageContentStream(document, newPage)
            cursorY = pageHeight - margin
        }

        private fun closeCurrentPage() {
            runCatching { stream?.close() }
            stream = null
            page = null
        }
    }

    private fun processPages(
        input: File,
        expression: String,
        output: File,
        rotateDegrees: Int,
        deleteMode: Boolean,
    ): File {
        val count = pageCount(input)
        val pages = PageRangeParser.parse(expression, count)
        return if (deleteMode) {
            val deleted = pages.toSet()
            processZeroBasedPages(input, (1..count).filterNot { it in deleted }.map { it - 1 }, output, rotateDegrees)
        } else {
            processZeroBasedPages(input, pages.map { it - 1 }, output, rotateDegrees)
        }
    }

    private fun processZeroBasedPages(
        input: File,
        indexes: List<Int>,
        output: File,
        rotateDegrees: Int,
    ): File {
        require(indexes.isNotEmpty()) { "没有可输出的页面" }
        PDDocument.load(input).use { source ->
            PDDocument().use { target ->
                indexes.forEach { index ->
                    val page = source.getPage(index)
                    if (rotateDegrees != 0) {
                        page.rotation = normalizeRotation(page.rotation + rotateDegrees)
                    }
                    target.importPage(page)
                }
                output.parentFile?.mkdirs()
                target.save(output)
            }
        }
        return output
    }

    private fun normalizeRotation(value: Int): Int = ((value % 360) + 360) % 360

    private fun loadFont(context: Context, document: PDDocument): PDFont =
        runCatching {
            context.assets.open(FONT_ASSET).use { PDType0Font.load(document, it, true) }
        }.getOrElse { PDType1Font.HELVETICA }

    private fun fontFor(code: Int, cjkFont: PDFont): PDFont =
        if (code in 32..126) PDType1Font.HELVETICA else cjkFont

    private fun charWidth(char: Char, cjkFont: PDFont, size: Float): Float {
        val font = fontFor(char.code, cjkFont)
        return runCatching { font.getStringWidth(char.toString()) / 1000f * size }
            .getOrDefault(size)
    }

    private fun showMixedText(
        stream: PDPageContentStream,
        text: String,
        cjkFont: PDFont,
        size: Float,
    ) {
        if (text.isEmpty()) return
        var currentFont: PDFont? = null
        val run = StringBuilder()
        fun flush() {
            val font = currentFont ?: return
            if (run.isNotEmpty()) {
                stream.setFont(font, size)
                stream.showText(run.toString())
                run.clear()
            }
        }
        text.forEach { char ->
            if (char.code < 32) return@forEach
            val font = fontFor(char.code, cjkFont)
            if (currentFont !== font) {
                flush()
                currentFont = font
            }
            run.append(char)
        }
        flush()
    }
}

