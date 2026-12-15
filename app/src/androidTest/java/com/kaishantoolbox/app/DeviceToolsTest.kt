package com.kaishantoolbox.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kaishantoolbox.app.core.ExportStore
import com.kaishantoolbox.app.core.IdPhotoSpec
import com.kaishantoolbox.app.tools.ArchiveFormat
import com.kaishantoolbox.app.tools.ArchiveTools
import com.kaishantoolbox.app.tools.ImageFormat
import com.kaishantoolbox.app.tools.ImageLoader
import com.kaishantoolbox.app.tools.ImageTools
import com.kaishantoolbox.app.tools.MlKitTools
import com.kaishantoolbox.app.tools.OfficeTools
import com.kaishantoolbox.app.tools.PdfTools
import com.kaishantoolbox.app.tools.QrTools
import com.kaishantoolbox.app.tools.VideoTools
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.runBlocking
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class DeviceToolsTest {
    private lateinit var context: Context
    private lateinit var workDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        workDir = File(context.cacheDir, "device-test-${System.nanoTime()}").apply { mkdirs() }
    }

    @Test
    fun openCvImagePipelineHandlesEditingCompressionAndFormats() {
        val source = createTestBitmap(480, 360)
        val enhanced = ImageTools.enhance(source)
        assertEquals(source.width, enhanced.width)
        val blackWhite = ImageTools.blackWhite(source)
        assertTrue(blackWhite.width > 0)
        val restored = ImageTools.restoreWorksheet(source)
        assertTrue(restored.width > 0)
        val corrected = ImageTools.detectAndCorrectDocument(source)
        assertTrue(corrected.width >= 100 && corrected.height >= 100)
        val cutout = ImageTools.grabCut(source)
        assertTrue(cutout.width > 0)
        val mosaic = ImageTools.mosaic(source, RectF(0.2f, 0.2f, 0.6f, 0.6f))
        assertTrue(mosaic.width == source.width)
        val blurred = ImageTools.blur(source, RectF(0.2f, 0.2f, 0.6f, 0.6f))
        assertTrue(blurred.width == source.width)
        val watermarked = ImageTools.addWatermark(source, "KAISHAN")
        assertTrue(watermarked.width == source.width)
        val rotated = ImageTools.rotate(source, 90)
        assertEquals(source.height, rotated.width)
        val stitched = ImageTools.stitch(listOf(source, rotated), columns = 2)
        assertTrue(stitched.width >= source.width)
        val split = ImageTools.split(stitched, 2)
        assertTrue(split.size >= 2)
        val idPhoto = ImageTools.makeIdPhoto(source, IdPhotoSpec.ONE_INCH, Color.WHITE)
        assertEquals(295, idPhoto.width)
        assertEquals(413, idPhoto.height)
        val compressed = ImageTools.compressToTarget(source, 80, 800)
        assertTrue(compressed.isNotEmpty())

        val bmp = File(workDir, "sample.bmp").apply { writeBytes(ImageTools.encode(source, ImageFormat.BMP)) }
        val tiff = File(workDir, "sample.tiff").apply { writeBytes(ImageTools.encode(source, ImageFormat.TIFF)) }
        assertEquals(source.width, ImageLoader.fromFile(bmp).width)
        assertEquals(source.width, ImageLoader.fromFile(tiff).width)
    }

    @Test
    fun pdfToolsRoundTripAndSearchableTextWork() {
        val first = createTextBitmap("FIRST PAGE", 720, 1020)
        val second = createTextBitmap("SECOND PAGE", 720, 1020)
        val pdf = PdfTools.imagesToPdf(listOf(first, second), File(workDir, "two.pdf"))
        assertEquals(2, PdfTools.info(pdf).pages)
        assertNotNull(PdfTools.renderPage(pdf, 0, 720))

        val extracted = PdfTools.extractPages(pdf, "2", File(workDir, "extract.pdf"))
        assertEquals(1, PdfTools.info(extracted).pages)
        val rotated = PdfTools.rotateAll(pdf, 90, File(workDir, "rotated.pdf"))
        assertEquals(2, PdfTools.info(rotated).pages)
        val reordered = PdfTools.reorderPages(pdf, "2,1", File(workDir, "reordered.pdf"))
        assertEquals(2, PdfTools.info(reordered).pages)
        val deleted = PdfTools.deletePages(pdf, "1", File(workDir, "deleted.pdf"))
        assertEquals(1, PdfTools.info(deleted).pages)
        val merged = PdfTools.merge(listOf(extracted, deleted), File(workDir, "merged.pdf"))
        assertEquals(2, PdfTools.info(merged).pages)

        val searchable = PdfTools.createSearchablePdf(
            context,
            listOf(first to "KAISHAN_OCR_SEARCH_TOKEN"),
            File(workDir, "searchable.pdf"),
        )
        val extractedText = com.tom_roush.pdfbox.pdmodel.PDDocument.load(searchable).use {
            PDFTextStripper().getText(it)
        }
        assertTrue(extractedText.contains("KAISHAN_OCR_SEARCH_TOKEN"))
    }

    @Test
    fun archiveToolsCreateAndExtractFormatsWithPathProtection() {
        val one = File(workDir, "one.txt").apply { writeText("one") }
        val two = File(workDir, "two.txt").apply { writeText("two") }
        val entries = listOf("one.txt" to one, "folder/two.txt" to two)

        for (format in listOf(ArchiveFormat.ZIP, ArchiveFormat.SEVEN_Z, ArchiveFormat.TAR, ArchiveFormat.TAR_GZ)) {
            val password = if (format == ArchiveFormat.ZIP || format == ArchiveFormat.SEVEN_Z) "kaishan123" else null
            val archive = ArchiveTools.create(entries, File(workDir, "sample.${format.extension}"), format, password)
            val extractDir = File(workDir, "extract-${format.extension}").apply { mkdirs() }
            val count = ArchiveTools.extract(archive, extractDir, password)
            assertEquals(2, count)
            assertEquals("one", File(extractDir, "one.txt").readText())
            assertEquals("two", File(extractDir, "folder/two.txt").readText())
        }

        val single = ArchiveTools.create(
            listOf("single.txt" to one),
            File(workDir, "single.txt.gz"),
            ArchiveFormat.GZIP,
        )
        val singleDir = File(workDir, "extract-gz").apply { mkdirs() }
        assertEquals(1, ArchiveTools.extract(single, singleDir))
        assertEquals("one", File(singleDir, "single.txt").readText())

        val malicious = File(workDir, "malicious.zip")
        ZipOutputStream(malicious.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("../escape.txt"))
            zip.write("bad".toByteArray())
            zip.closeEntry()
        }
        assertTrue(
            runCatching { ArchiveTools.extract(malicious, File(workDir, "bad-extract")) }.isFailure,
        )
    }

    @Test
    fun officeToolsConvertTextHtmlWordExcelAndPowerPoint() {
        val txt = File(workDir, "sample.txt").apply { writeText("TXT_UNIQUE_TOKEN") }
        convertAndAssertContains(txt, "TXT_UNIQUE_TOKEN")

        val html = File(workDir, "sample.html").apply { writeText("<h1>HTML_UNIQUE_TOKEN</h1><p>正文</p>") }
        convertAndAssertContains(html, "HTML_UNIQUE_TOKEN")

        val docx = File(workDir, "sample.docx")
        val word = XWPFDocument()
        try {
            word.createParagraph().createRun().setText("DOCX_UNIQUE_TOKEN")
            docx.outputStream().use { word.write(it) }
        } finally {
            word.close()
        }
        convertAndAssertContains(docx, "DOCX_UNIQUE_TOKEN")

        val xlsx = File(workDir, "sample.xlsx")
        val workbook = XSSFWorkbook()
        try {
            val sheet = workbook.createSheet("测试表")
            sheet.createRow(0).createCell(0).setCellValue("XLSX_UNIQUE_TOKEN")
            xlsx.outputStream().use { workbook.write(it) }
        } finally {
            workbook.close()
        }
        convertAndAssertContains(xlsx, "XLSX_UNIQUE_TOKEN")

        val pptx = File(workDir, "sample.pptx")
        InstrumentationRegistry.getInstrumentation().context.assets.open("sample.pptx").use { asset ->
            pptx.outputStream().use { asset.copyTo(it) }
        }
        convertAndAssertContains(pptx, "TemplateText")
    }

    @Test
    fun media3CompressesSampleVideoToMp4() {
        val input = File(workDir, "sample.mp4")
        InstrumentationRegistry.getInstrumentation().context.assets.open("sample.mp4").use { asset ->
            input.outputStream().use { asset.copyTo(it) }
        }
        val info = VideoTools.inspect(input)
        assertTrue(info.durationMs in 3000..5000)
        val output = File(workDir, "compressed.mp4")
        val result = runBlocking { VideoTools.compress(context, input, 0.45, output) }
        assertTrue(result.sizeBytes > 0)
        val outputInfo = VideoTools.inspect(output)
        assertTrue(outputInfo.durationMs in 3000..5000)
    }

    @Test
    fun mlKitOcrBarcodeAndQrGenerationWork() {
        val ocrBitmap = createTextBitmap("HELLO 123", 900, 300)
        val text = runBlocking { MlKitTools.recognizeText(ocrBitmap) }
        assertTrue(text.contains("HELLO", ignoreCase = true))

        val payload = "https://github.com/MarianaTrench-create/KaishanToolbox"
        val qr = QrTools.generate(payload)
        val decoded = runBlocking { MlKitTools.recognizeBarcode(qr) }
        assertEquals(payload, decoded.value)

        val mask = runBlocking { MlKitTools.portraitMask(createTestBitmap(320, 320)) }
        assertTrue(mask.width > 0 && mask.height > 0)
        assertEquals(mask.width * mask.height, mask.confidence.size)
    }

    @Test
    fun exportStoreWritesReadableDownloadFile() {
        val bytes = "export-check".toByteArray()
        val exported = ExportStore.saveBytes(context, "kaishan_test.txt", "text/plain", bytes)
        try {
            val read = context.contentResolver.openInputStream(exported.uri)?.use { it.readBytes() }
            assertEquals("export-check", read?.toString(Charsets.UTF_8))
        } finally {
            context.contentResolver.delete(exported.uri, null, null)
        }
    }

    private fun convertAndAssertContains(input: File, token: String) {
        val output = File(workDir, "${input.name}.pdf")
        OfficeTools.convert(context, input, input.name, output)
        assertTrue(output.length() > 0)
        val text = com.tom_roush.pdfbox.pdmodel.PDDocument.load(output).use {
            PDFTextStripper().getText(it)
        }
        assertTrue("Expected $token in ${input.name}, got: $text", text.contains(token))
    }

    private fun createTestBitmap(width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(245, 245, 240))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(40, 80, 150)
            textSize = 48f
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawRect(width * 0.2f, height * 0.2f, width * 0.8f, height * 0.8f, paint)
        paint.color = Color.RED
        canvas.drawCircle(width * 0.5f, height * 0.5f, height * 0.15f, paint)
        return bitmap
    }

    private fun createTextBitmap(text: String, width: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = minOf(height * 0.22f, width * 0.18f)
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawText(text, width * 0.08f, height * 0.45f, paint)
        return bitmap
    }
}

