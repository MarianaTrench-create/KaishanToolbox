package com.kaishantoolbox.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessContractsTest {
    @Test
    fun `fitWithin preserves aspect ratio for landscape and portrait images`() {
        assertEquals(CompressionMath.Size(2000, 1500), CompressionMath.fitWithin(4000, 3000, 2000))
        assertEquals(CompressionMath.Size(400, 2000), CompressionMath.fitWithin(1000, 5000, 2000))
        assertEquals(CompressionMath.Size(800, 600), CompressionMath.fitWithin(800, 600, 2000))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `fitWithin rejects invalid dimensions`() {
        CompressionMath.fitWithin(0, 100, 200)
    }

    @Test
    fun `video bitrate reserves audio and safety headroom`() {
        assertEquals(698, VideoBitrateCalculator.videoBitrateKbps(60_000, 6.0, 96))
        assertEquals(150, VideoBitrateCalculator.videoBitrateKbps(120_000, 1.0, 96))
        assertEquals(8000, VideoBitrateCalculator.videoBitrateKbps(10_000, 100.0, 96))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `video bitrate rejects zero duration`() {
        VideoBitrateCalculator.videoBitrateKbps(0, 6.0, 96)
    }

    @Test
    fun `standard ID photo sizes convert millimeters to pixels at 300 dpi`() {
        assertEquals(CompressionMath.Size(295, 413), IdPhotoSpec.ONE_INCH.pixelsAt(300))
        assertEquals(CompressionMath.Size(413, 579), IdPhotoSpec.TWO_INCH.pixelsAt(300))
        assertEquals(CompressionMath.Size(260, 378), IdPhotoSpec.SMALL_ONE_INCH.pixelsAt(300))
    }

    @Test
    fun `page range parser preserves requested order and deduplicates`() {
        assertEquals(listOf(3, 1, 2), PageRangeParser.parse("3,1-2", 3))
        assertEquals(listOf(2, 3, 4), PageRangeParser.parse("2-4", 5))
        assertEquals(listOf(1, 2), PageRangeParser.parse("1,1,2", 3))
    }

    @Test
    fun `page range parser rejects invalid pages and reversed ranges`() {
        assertTrue(runCatching { PageRangeParser.parse("0", 3) }.isFailure)
        assertTrue(runCatching { PageRangeParser.parse("3-1", 3) }.isFailure)
        assertTrue(runCatching { PageRangeParser.parse("1,4", 3) }.isFailure)
        assertTrue(runCatching { PageRangeParser.parse("abc", 3) }.isFailure)
    }

    @Test
    fun `archive policy accepts nested relative paths and rejects traversal`() {
        assertEquals("folder/note.txt", ArchivePathPolicy.sanitize("folder\\note.txt"))
        assertTrue(ArchivePathPolicy.isSafe("a/b.txt"))
        assertFalse(ArchivePathPolicy.isSafe("../secret.txt"))
    }

    @Test
    fun `archive policy rejects absolute and drive-qualified paths`() {
        assertNull(ArchivePathPolicy.sanitize("/etc/passwd"))
        assertNull(ArchivePathPolicy.sanitize("C:\\Windows\\system.ini"))
        assertNull(ArchivePathPolicy.sanitize("..\\escape.txt"))
        assertNull(ArchivePathPolicy.sanitize("folder/../../escape.txt"))
    }

    @Test
    fun `batch namer pads sequence and sanitizes extension`() {
        assertEquals(
            listOf("作业_01.jpg", "作业_02.jpg", "作业_03.jpg"),
            BatchNamer.names("作业", ".jpg", 3),
        )
        assertEquals(
            listOf("scan_07.png", "scan_08.png"),
            BatchNamer.names("scan", "png", 2, start = 7),
        )
    }

    @Test
    fun `formula normalizer converts common symbols and superscripts to latex`() {
        assertEquals(
            """x^{2} + \alpha \times \beta^{3}""",
            FormulaNormalizer.toLatex("x² + α × β³"),
        )
        assertEquals(
            """\sqrt{x} \le \gamma""",
            FormulaNormalizer.toLatex("√x ≤ γ"),
        )
    }

    @Test
    fun `formula plain text preserves readable variables`() {
        assertEquals("x^2 + α/β", FormulaNormalizer.toPlainText("x² + α/β"))
    }

    @Test
    fun `document geometry orders corners clockwise from top-left`() {
        val corners = listOf(
            DocumentGeometry.Point(300f, 400f),
            DocumentGeometry.Point(0f, 0f),
            DocumentGeometry.Point(0f, 400f),
            DocumentGeometry.Point(300f, 0f),
        )
        assertEquals(
            listOf(
                DocumentGeometry.Point(0f, 0f),
                DocumentGeometry.Point(300f, 0f),
                DocumentGeometry.Point(300f, 400f),
                DocumentGeometry.Point(0f, 400f),
            ),
            DocumentGeometry.orderCorners(corners),
        )
        assertEquals(300 to 400, DocumentGeometry.targetSize(DocumentGeometry.orderCorners(corners)))
    }
}

