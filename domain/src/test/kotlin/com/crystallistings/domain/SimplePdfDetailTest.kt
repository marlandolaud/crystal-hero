package com.crystallistings.domain

import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/**
 * The PDF writer's details: a file laid out as the PDF standard has it (PDFBox would repair one that isn't, but
 * stricter readers won't), JPEG headers read byte by byte, and text in Helvetica's encoding and widths.
 */
class SimplePdfDetailTest {

    private fun ints(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

    /** A frame header segment: [marker], length, precision, height, width, components (none of their tables). */
    private fun frame(marker: Int = 0xC0, width: Int = 3, height: Int = 2, components: Int = 3, bits: Int = 8) =
        ints(0xFF, marker, 0x00, 0x11, bits, height shr 8, height and 0xFF, width shr 8, width and 0xFF, components)

    private val start = ints(0xFF, 0xD8)

    private fun realJpeg(): ByteArray =
        ByteArrayOutputStream().also { ImageIO.write(BufferedImage(30, 20, BufferedImage.TYPE_INT_RGB), "jpg", it) }.toByteArray()

    // A PDF's layout, checked against the standard (ISO 32000-1, 7.5).

    private val pdf = simplePdf(
        "Report",
        listOf(PdfBlock.Heading("Totals"), PdfBlock.Line("Profit $1.00"), PdfBlock.Picture("Receipt", checkNotNull(Jpeg.of(realJpeg())))),
    )
    private val text = String(pdf, Charsets.ISO_8859_1)

    @Test
    fun `it starts with the version and a line of high bytes, marking it binary`() {
        assertTrue(text.startsWith("%PDF-1.4\n%"))
        assertTrue(text.lines()[1].drop(1).all { it.code > 127 } && text.lines()[1].length == 5, text.lines()[1])
    }

    @Test
    fun `it ends with where its cross-reference table starts`() {
        val startxref = Regex("""startxref\n(\d+)\n%%EOF\n$""").find(text)
        assertNotNull(startxref, text.takeLast(60))
        assertTrue(text.startsWith("xref\n", startxref!!.groupValues[1].toInt()))
    }

    @Test
    fun `every object is where the cross-reference table says, and their count is the trailer's size`() {
        val size = Regex("""/Size (\d+)""").find(text)!!.groupValues[1].toInt()
        val table = text.substring(text.lastIndexOf("\nxref\n") + 1)
        assertTrue(table.startsWith("xref\n0 $size\n0000000000 65535 f \n"))
        val offsets = Regex("""(\d{10}) 00000 n \n""").findAll(table).map { it.groupValues[1].toInt() }.toList()
        assertEquals(size - 1, offsets.size)
        offsets.forEachIndexed { i, offset -> assertTrue(text.startsWith("${i + 1} 0 obj\n", offset), "object ${i + 1}") }
    }

    @Test
    fun `every object is closed, and every stream is as long as it says`() {
        assertEquals(Regex("""\d+ 0 obj\n""").findAll(text).count(), Regex("""\nendobj\n""").findAll(text).count())
        val streams = Regex("""/Length (\d+) >>\nstream\n""").findAll(text).toList()
        assertEquals(3, streams.size)
        streams.forEach {
            val end = it.range.last + 1 + it.groupValues[1].toInt()
            assertTrue(text.startsWith("\nendstream\nendobj\n", end), "stream at ${it.range.first}")
        }
    }

    @Test
    fun `the catalog points at the page tree, which lists every page`() {
        assertTrue(text.contains("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n"))
        val kids = Regex("""2 0 obj\n<< /Type /Pages /Kids \[((?:\d+ 0 R ?)+)] /Count 2 >>""").find(text)
        assertNotNull(kids)
        kids!!.groupValues[1].trim().split(" 0 R").filter { it.isNotBlank() }.forEach { page ->
            assertTrue(text.contains("${page.trim()} 0 obj\n<< /Type /Page /Parent 2 0 R"), "page $page")
        }
    }

    @Test
    fun `a JPEG is drawn with the bits per channel its header gives`() {
        assertTrue(text.contains("/BitsPerComponent 8 /Filter /DCTDecode"))
        assertEquals(8, Jpeg.of(realJpeg())!!.bits)
    }

    @Test
    fun `text after a picture starts a new page`() {
        val pdf = simplePdf("Report", listOf(PdfBlock.Picture("Receipt", checkNotNull(Jpeg.of(realJpeg()))), PdfBlock.Line("After")))

        Loader.loadPDF(pdf).use { doc ->
            assertEquals(2, doc.numberOfPages)
            assertEquals("After", PDFTextStripper().apply { startPage = 2; endPage = 2 }.getText(doc).trim())
        }
    }

    // JPEG headers.

    @Test
    fun `the frame header gives the size and channels`() {
        val jpeg = Jpeg.of(start + frame(width = 300, height = 513, components = 1))!!

        assertEquals(listOf(300, 513, 1, 8), listOf(jpeg.width, jpeg.height, jpeg.components, jpeg.bits))
    }

    @Test
    fun `a JPEG a PDF can't hold as it is isn't one to place, so the app converts it`() {
        // PDF's DCTDecode takes 8 bits a channel; four-channel (CMYK) JPEGs are often stored inverted.
        assertNull(Jpeg.of(start + frame(bits = 12)))
        assertNull(Jpeg.of(start + frame(components = 4)))
    }

    @Test
    fun `a header cut off before its channel count isn't a JPEG`() {
        assertNull(Jpeg.of(start + frame().copyOf(9)))
    }

    @Test
    fun `fill bytes before a marker are passed over`() {
        assertNotNull(Jpeg.of(start + ints(0xFF) + frame()))
    }

    @Test
    fun `markers with nothing after them are passed over`() {
        listOf(0x01, 0xD0, 0xD7).forEach { marker ->
            assertNotNull(Jpeg.of(start + ints(0xFF, marker) + frame()), "marker %02X".format(marker))
        }
    }

    @Test
    fun `other segments are skipped by their length`() {
        listOf(0xE0, 0xC4, 0xC8, 0xCC, 0xBF, 0xD8).forEach { marker ->
            val jpeg = Jpeg.of(start + ints(0xFF, marker, 0x00, 0x04, 0x07, 0x07) + frame(width = 9))
            assertEquals(9, jpeg?.width, "marker %02X".format(marker))
        }
    }

    @Test
    fun `every frame header from SOF0 to SOF15 is read`() {
        listOf(0xC0, 0xC2, 0xCF).forEach { marker ->
            assertNotNull(Jpeg.of(start + frame(marker)), "marker %02X".format(marker))
        }
    }

    @Test
    fun `image data or the end before any frame header isn't a JPEG to place`() {
        assertNull(Jpeg.of(start + ints(0xFF, 0xDA, 0x00, 0x02) + frame()))
        assertNull(Jpeg.of(start + ints(0xFF, 0xD9) + frame()))
    }

    @Test
    fun `a byte that isn't a marker where one should be isn't a JPEG`() {
        assertNull(Jpeg.of(start + ints(0x00) + frame()))
    }

    @Test
    fun `an image with no width, no height, or two channels can't be placed`() {
        assertNull(Jpeg.of(start + frame(width = 0)))
        assertNull(Jpeg.of(start + frame(height = 0)))
        assertNull(Jpeg.of(start + frame(components = 2)))
    }

    // Text.

    @Test
    fun `printable Latin-1 is kept, control characters and what Windows-1252 lacks become question marks`() {
        assertArrayEquals(
            ints(0x20, 0x7E, 0xA0, 0xFF, '?'.code, '?'.code, '?'.code, '?'.code),
            winAnsi(" ~\u00A0\u00FF\u001F\u007F\u009F\u0100"),
        )
    }

    @Test
    fun `typographic marks have Windows-1252's codes, and a minus sign is a hyphen`() {
        assertArrayEquals(ints(0x80, 0x92, 0x96, 0x97, 0x95, '-'.code), winAnsi("€’–—•−"))
    }

    @Test
    fun `a character beyond the basic plane is one question mark, a broken one too`() {
        assertArrayEquals("a?b".encodeToByteArray(), winAnsi("a💜b"))
        assertArrayEquals("a?".encodeToByteArray(), winAnsi("a\uD83D"))
        assertArrayEquals("?a".encodeToByteArray(), winAnsi("\uD83Da"))
    }

    @Test
    fun `text is as wide as Helvetica draws it at eleven points`() {
        assertEquals(278 * 11 / 1000f, width(" "), 0.001f)
        assertEquals(584 * 11 / 1000f, width("~"), 0.001f)
        assertEquals((667 + 556) * 11 / 1000f, width("Aé"), 0.001f)
    }

    @Test
    fun `a line that fits isn't wrapped`() {
        assertEquals(listOf("Profit, year to date: $62.70"), wrap("Profit, year to date: $62.70"))
        assertEquals(listOf(""), wrap(""))
    }

    @Test
    fun `a word too wide for a line starts on the first line, never after a blank one`() {
        val lines = wrap("W".repeat(100))

        assertEquals(48, lines[0].length)
        assertTrue(lines.none { it.isEmpty() })
        assertEquals("W".repeat(100), lines.joinToString(""))
    }

    @Test
    fun `a word too wide after others starts its own line`() {
        val lines = wrap("Quartz " + "W".repeat(60))

        assertEquals("Quartz", lines[0])
        assertEquals("W".repeat(48), lines[1])
        assertEquals("W".repeat(12), lines[2])
    }
}
