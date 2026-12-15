package com.kaishantoolbox.app.core

import kotlin.math.min
import kotlin.math.roundToInt

object CompressionMath {
    data class Size(val width: Int, val height: Int)

    fun fitWithin(width: Int, height: Int, maxDimension: Int): Size {
        require(width > 0 && height > 0 && maxDimension > 0) {
            "图片尺寸和目标边长必须为正数"
        }
        val scale = min(1f, maxDimension.toFloat() / maxOf(width, height))
        return Size(
            width = (width * scale).roundToInt().coerceAtLeast(1),
            height = (height * scale).roundToInt().coerceAtLeast(1),
        )
    }
}

object VideoBitrateCalculator {
    fun videoBitrateKbps(
        durationMs: Long,
        targetMb: Double,
        audioKbps: Int = 96,
    ): Int {
        require(durationMs > 0) { "视频时长必须大于 0" }
        require(targetMb > 0.0) { "目标体积必须大于 0" }
        require(audioKbps >= 0) { "音频码率不能为负数" }

        val totalKbps = targetMb * 1024.0 * 1024.0 * 8.0 / (durationMs / 1000.0) / 1000.0
        val usableVideoKbps = (totalKbps - audioKbps) * 0.94
        return usableVideoKbps.toInt().coerceIn(150, 8000)
    }
}

enum class IdPhotoSpec(
    val label: String,
    val widthMm: Double,
    val heightMm: Double,
) {
    ONE_INCH("一寸 25×35 mm", 25.0, 35.0),
    SMALL_ONE_INCH("小一寸 22×32 mm", 22.0, 32.0),
    LARGE_ONE_INCH("大一寸 33×48 mm", 33.0, 48.0),
    TWO_INCH("二寸 35×49 mm", 35.0, 49.0),
    SMALL_TWO_INCH("小二寸 35×45 mm", 35.0, 45.0),
    ;

    fun pixelsAt(dpi: Int): CompressionMath.Size {
        require(dpi > 0) { "DPI 必须为正数" }
        val pxPerMm = dpi / 25.4
        return CompressionMath.Size(
            width = Math.round(widthMm * pxPerMm).toInt(),
            height = Math.round(heightMm * pxPerMm).toInt(),
        )
    }
}

object PageRangeParser {
    fun parse(expression: String, pageCount: Int): List<Int> {
        require(pageCount > 0) { "页数必须大于 0" }
        require(expression.isNotBlank()) { "页码不能为空" }
        val result = linkedSetOf<Int>()
        expression.split(',').forEach { rawPart ->
            val part = rawPart.trim()
            require(part.isNotEmpty()) { "页码格式不正确：$part" }
            val bounds = part.split('-')
            require(bounds.size in 1..2) { "页码格式不正确：$part" }
            val first = bounds[0].trim().toIntOrNull()
                ?: throw IllegalArgumentException("页码格式不正确：$part")
            val last = if (bounds.size == 2) {
                bounds[1].trim().toIntOrNull()
                    ?: throw IllegalArgumentException("页码格式不正确：$part")
            } else {
                first
            }
            require(first in 1..pageCount && last in 1..pageCount && first <= last) {
                "页码超出范围或区间倒置：$part，总页数 $pageCount"
            }
            for (page in first..last) {
                result += page
            }
        }
        return result.toList()
    }
}

object ArchivePathPolicy {
    fun isSafe(entryName: String): Boolean = sanitize(entryName) != null

    fun sanitize(entryName: String): String? {
        if (entryName.isBlank() || '\u0000' in entryName) return null
        val normalized = entryName.replace('\\', '/').trim()
        if (normalized.startsWith('/')) return null
        if (Regex("^[A-Za-z]:").containsMatchIn(normalized)) return null

        val safeParts = normalized.split('/')
            .filter { it.isNotEmpty() && it != "." }
            .onEach { if (it == "..") return null }
        if (safeParts.isEmpty()) return null
        return safeParts.joinToString("/")
    }
}

object BatchNamer {
    private val invalidChars = Regex("""[\\/:*?"<>|]""")

    fun names(
        prefix: String,
        extension: String,
        count: Int,
        start: Int = 1,
    ): List<String> {
        require(count > 0) { "数量必须大于 0" }
        require(start > 0) { "起始序号必须大于 0" }
        val cleanPrefix = prefix.replace(invalidChars, "_").trim().ifBlank { "file" }
        val cleanExtension = extension.trim().trimStart('.').lowercase()
        require(cleanExtension.isNotEmpty()) { "扩展名不能为空" }
        val lastNumber = start + count - 1
        val width = maxOf(2, lastNumber.toString().length)
        return (start..lastNumber).map { number ->
            "${cleanPrefix}_${number.toString().padStart(width, '0')}.$cleanExtension"
        }
    }
}

object FormulaNormalizer {
    private val superscripts = mapOf(
        '⁰' to '0',
        '¹' to '1',
        '²' to '2',
        '³' to '3',
        '⁴' to '4',
        '⁵' to '5',
        '⁶' to '6',
        '⁷' to '7',
        '⁸' to '8',
        '⁹' to '9',
    )

    private val greek = mapOf(
        'α' to "\\alpha",
        'β' to "\\beta",
        'γ' to "\\gamma",
        'δ' to "\\delta",
        'ε' to "\\epsilon",
        'θ' to "\\theta",
        'λ' to "\\lambda",
        'μ' to "\\mu",
        'π' to "\\pi",
        'ρ' to "\\rho",
        'σ' to "\\sigma",
        'φ' to "\\phi",
        'ω' to "\\omega",
        'Δ' to "\\Delta",
        'Σ' to "\\Sigma",
        'Ω' to "\\Omega",
    )

    private val latexSymbols = mapOf(
        '×' to "\\times",
        '÷' to "\\div",
        '±' to "\\pm",
        '≤' to "\\le",
        '≥' to "\\ge",
        '≠' to "\\ne",
        '∞' to "\\infty",
        '→' to "\\to",
        '≈' to "\\approx",
    )

    fun toPlainText(raw: String): String {
        val out = StringBuilder()
        var index = 0
        while (index < raw.length) {
            val ch = raw[index]
            if (ch in superscripts) {
                val digits = StringBuilder()
                while (index < raw.length && raw[index] in superscripts) {
                    digits.append(superscripts.getValue(raw[index]))
                    index++
                }
                out.append('^').append(digits)
            } else {
                out.append(ch)
                index++
            }
        }
        return out.toString()
    }

    fun toLatex(raw: String): String {
        val out = StringBuilder()
        var index = 0
        while (index < raw.length) {
            val ch = raw[index]
            when {
                ch in superscripts -> {
                    val digits = StringBuilder()
                    while (index < raw.length && raw[index] in superscripts) {
                        digits.append(superscripts.getValue(raw[index]))
                        index++
                    }
                    out.append("^{").append(digits).append('}')
                }
                ch == '√' -> {
                    index++
                    val atom = readAtom(raw, index)
                    if (atom.isEmpty()) {
                        out.append("\\sqrt{}")
                    } else {
                        out.append("\\sqrt{").append(toLatex(atom)).append('}')
                        index += atom.length
                    }
                }
                ch in greek -> {
                    out.append(greek.getValue(ch))
                    index++
                }
                ch in latexSymbols -> {
                    out.append(latexSymbols.getValue(ch))
                    index++
                }
                else -> {
                    out.append(ch)
                    index++
                }
            }
        }
        return out.toString()
    }

    private fun readAtom(raw: String, start: Int): String {
        if (start >= raw.length) return ""
        if (raw[start] == '(') {
            var depth = 0
            var index = start
            while (index < raw.length) {
                if (raw[index] == '(') depth++
                if (raw[index] == ')') {
                    depth--
                    if (depth == 0) return raw.substring(start + 1, index)
                }
                index++
            }
            return raw.substring(start + 1)
        }
        if (raw[start].isLetterOrDigit() || raw[start] in greek) {
            return raw[start].toString()
        }
        return raw[start].toString()
    }
}

object DocumentGeometry {
    data class Point(val x: Float, val y: Float)

    fun orderCorners(points: List<Point>): List<Point> {
        require(points.size == 4) { "需要四个角点" }
        val topLeft = points.minBy { it.x + it.y }
        val bottomRight = points.maxBy { it.x + it.y }
        val remaining = points.filter { it != topLeft && it != bottomRight }
        require(remaining.size == 2) { "角点不能重复" }
        val topRight = remaining.minBy { it.y }
        val bottomLeft = remaining.maxBy { it.y }
        return listOf(topLeft, topRight, bottomRight, bottomLeft)
    }

    fun targetSize(corners: List<Point>): Pair<Int, Int> {
        require(corners.size == 4) { "需要四个角点" }
        val (tl, tr, br, bl) = corners
        val width = maxOf(distance(tl, tr), distance(bl, br))
        val height = maxOf(distance(tl, bl), distance(tr, br))
        return width.coerceAtLeast(1) to height.coerceAtLeast(1)
    }

    private fun distance(a: Point, b: Point): Int {
        val dx = a.x - b.x
        val dy = a.y - b.y
        return kotlin.math.sqrt(dx * dx + dy * dy).toInt()
    }
}

