package com.kaishantoolbox.app.tools

import android.content.Context
import androidx.core.text.HtmlCompat
import org.apache.poi.xslf.usermodel.XMLSlideShow
import org.apache.poi.xslf.usermodel.XSLFTextShape
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.apache.poi.xwpf.usermodel.XWPFParagraph
import org.apache.poi.xwpf.usermodel.XWPFTable
import org.apache.poi.xwpf.usermodel.XWPFDocument
import java.io.File
import java.nio.charset.Charset
import java.util.Locale

object OfficeTools {
    fun convert(context: Context, input: File, displayName: String, output: File): File {
        val extension = displayName.substringAfterLast('.', "").lowercase()
        when (extension) {
            "txt" -> convertText(context, input, output)
            "html", "htm" -> convertHtml(context, input, output)
            "docx" -> convertDocx(context, input, output)
            "xlsx" -> convertXlsx(context, input, output)
            "pptx" -> convertPptx(context, input, output)
            else -> error("暂不支持 .$extension，支持 TXT、HTML、DOCX、XLSX、PPTX")
        }
        return output
    }

    private fun convertText(context: Context, input: File, output: File) {
        val text = decodeText(input)
        PdfTools.writeTextPdf(context, output) {
            paragraph(text)
        }
    }

    private fun convertHtml(context: Context, input: File, output: File) {
        val html = decodeText(input)
        val plain = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_LEGACY)
            .toString()
            .replace(Regex("\\n{3,}"), "\n\n")
        PdfTools.writeTextPdf(context, output) {
            paragraph(plain)
        }
    }

    private fun convertDocx(context: Context, input: File, output: File) {
        XWPFDocument(input.inputStream()).use { document ->
            PdfTools.writeTextPdf(context, output) {
                document.bodyElements.forEach { element ->
                    when (element) {
                        is XWPFParagraph -> {
                            val text = element.text.trim()
                            if (text.isNotEmpty()) paragraph(text)
                        }
                        is XWPFTable -> {
                            element.rows.forEach { row ->
                                tableRow(row.tableCells.map { it.text.trim() })
                            }
                            paragraph("")
                        }
                    }
                }
            }
        }
    }

    private fun convertXlsx(context: Context, input: File, output: File) {
        XSSFWorkbook(input.inputStream()).use { workbook ->
            val formatter = org.apache.poi.ss.usermodel.DataFormatter(Locale.CHINA)
            PdfTools.writeTextPdf(context, output) {
                for (sheetIndex in 0 until workbook.numberOfSheets) {
                    val sheet = workbook.getSheetAt(sheetIndex)
                    heading("工作表：${sheet.sheetName}")
                    sheet.forEach { row ->
                        val cells = (0 until maxOf(row.lastCellNum.toInt(), 0)).map { column ->
                            val cell = row.getCell(column)
                            cell?.let(formatter::formatCellValue).orEmpty().trim()
                        }
                        if (cells.any { it.isNotEmpty() }) {
                            tableRow(cells.dropLastWhile { it.isEmpty() })
                        }
                    }
                    pageBreak()
                }
            }
        }
    }

    private fun convertPptx(context: Context, input: File, output: File) {
        XMLSlideShow(input.inputStream()).use { slideShow ->
            PdfTools.writeTextPdf(context, output) {
                slideShow.slides.forEachIndexed { index, slide ->
                    heading("幻灯片 ${index + 1}")
                    slide.shapes.filterIsInstance<XSLFTextShape>().forEach { shape ->
                        val text = shape.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            paragraph(text)
                            paragraph("")
                        }
                    }
                    if (index < slideShow.slides.lastIndex) pageBreak()
                }
            }
        }
    }

    private fun decodeText(file: File): String {
        val bytes = file.readBytes()
        if (bytes.isEmpty()) return ""
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        val replacementRatio = utf8.count { it == '\uFFFD' }.toDouble() / utf8.length.coerceAtLeast(1)
        return if (replacementRatio > 0.01) {
            runCatching { String(bytes, Charset.forName("GB18030")) }.getOrDefault(utf8)
        } else {
            utf8
        }
    }
}

