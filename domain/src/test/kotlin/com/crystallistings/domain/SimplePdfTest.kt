package com.crystallistings.domain

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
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

/** The PDF writer, read back with PDFBox. */
class SimplePdfTest {

    private fun jpeg(width: Int, height: Int, type: Int = BufferedImage.TYPE_INT_RGB): ByteArray {
        val image = BufferedImage(width, height, type)
        return ByteArrayOutputStream().also { ImageIO.write(image, "jpg", it) }.toByteArray()
    }

    private fun png(): ByteArray =
        ByteArrayOutputStream().also { ImageIO.write(BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", it) }.toByteArray()

    private fun <T> read(pdf: ByteArray, block: (PDDocument) -> T): T = Loader.loadPDF(pdf).use(block)

    private fun text(pdf: ByteArray) = read(pdf) { PDFTextStripper().getText(it) }

    private fun images(doc: PDDocument, page: Int): List<PDImageXObject> {
        val resources = doc.getPage(page).resources
        return resources.xObjectNames.map { resources.getXObject(it) as PDImageXObject }
    }

    @Test
    fun `headings and lines come out as text, in order`() {
        val pdf = simplePdf("Report", listOf(PdfBlock.Heading("Totals"), PdfBlock.Line("Profit $62.70"), PdfBlock.Line("Gross sales $104.50")))

        assertEquals(listOf("Totals", "Profit $62.70", "Gross sales $104.50"), text(pdf).lines().filter { it.isNotBlank() })
    }

    @Test
    fun `the document carries its title`() {
        val pdf = simplePdf("Crystal sales, 2026", listOf(PdfBlock.Line("x")))

        assertEquals("Crystal sales, 2026", read(pdf) { it.documentInformation.title })
    }

    @Test
    fun `pages are US letter`() {
        val pdf = simplePdf("Report", listOf(PdfBlock.Line("x")))

        read(pdf) { doc ->
            assertEquals(612f, doc.getPage(0).mediaBox.width)
            assertEquals(792f, doc.getPage(0).mediaBox.height)
        }
    }

    @Test
    fun `a minus sign, a middle dot and accents survive`() {
        val pdf = simplePdf("Report", listOf(PdfBlock.Line("Profit −$4.00 · café")))

        assertEquals("Profit -$4.00 · café", text(pdf).trim())
    }

    @Test
    fun `brackets and backslashes are written as text, not PDF syntax`() {
        val pdf = simplePdf("Report (draft)", listOf(PdfBlock.Line("Rose (AAA) \\ quartz")))

        assertEquals("Rose (AAA) \\ quartz", text(pdf).trim())
        assertEquals("Report (draft)", read(pdf) { it.documentInformation.title })
    }

    @Test
    fun `a character Helvetica can't draw comes out as a question mark`() {
        val pdf = simplePdf("Report", listOf(PdfBlock.Line("Amethyst 💜")))

        assertEquals("Amethyst ?", text(pdf).trim())
    }

    @Test
    fun `a line too long for the page wraps between words, every piece fitting`() {
        val words = List(40) { "Wide${it}W" }
        val pdf = simplePdf("Report", listOf(PdfBlock.Line(words.joinToString(" "))))

        val lines = text(pdf).lines().filter { it.isNotBlank() }
        val font = PDType1Font(Standard14Fonts.FontName.HELVETICA)
        assertTrue(lines.size > 1, "wrapped onto ${lines.size} lines")
        assertEquals(words, lines.flatMap { it.trim().split(" ") })
        lines.forEach { assertTrue(font.getStringWidth(it.trim()) / 1000 * 11 <= 504, "\"$it\" is wider than the page") }
    }

    @Test
    fun `a word too long for a line is broken across lines`() {
        val word = "W".repeat(100)
        val pdf = simplePdf("Report", listOf(PdfBlock.Line(word)))

        val lines = text(pdf).lines().filter { it.isNotBlank() }.map { it.trim() }
        assertTrue(lines.size > 1)
        assertEquals(word, lines.joinToString(""))
    }

    @Test
    fun `more lines than fit on a page go on to the next`() {
        val pdf = simplePdf("Report", List(120) { PdfBlock.Line("Line $it") })

        read(pdf) { doc ->
            assertTrue(doc.numberOfPages >= 3, "${doc.numberOfPages} pages")
            val stripper = PDFTextStripper().apply { startPage = 1; endPage = 1 }
            val first = stripper.getText(doc).lines().filter { it.isNotBlank() }
            assertTrue(first.size in 40..50, "${first.size} lines on the first page")
        }
        assertEquals(List(120) { "Line $it" }, text(pdf).lines().filter { it.isNotBlank() })
    }

    /** How far down the first page each line of text starts, from the content stream's "x y Td" moves. */
    private fun lineHeights(pdf: ByteArray): List<Float> = read(pdf) { doc ->
        val content = doc.getPage(0).contents.readAllBytes().decodeToString()
        Regex("""[\d.]+ ([\d.]+) Td""").findAll(content).map { it.groupValues[1].toFloat() }.toList()
    }

    @Test
    fun `lines follow each other one line apart, and a gap leaves a blank line`() {
        val pdf = simplePdf("Report", listOf(PdfBlock.Line("a"), PdfBlock.Line("b"), PdfBlock.Gap, PdfBlock.Line("c")))

        val (a, b, c) = lineHeights(pdf)
        assertEquals(15f, a - b, 0.01f)
        assertEquals(30f, b - c, 0.01f)
    }

    @Test
    fun `the first line starts at the top margin`() {
        val (first) = lineHeights(simplePdf("Report", listOf(PdfBlock.Line("a"))))

        assertEquals(792f - 54f - 11f, first, 0.01f)
    }

    @Test
    fun `a picture gets a page of its own, under its caption, as the JPEG it was`() {
        val bytes = jpeg(400, 300)
        val pdf = simplePdf("Report", listOf(PdfBlock.Line("Summary"), PdfBlock.Picture("Receipt: lot 1", checkNotNull(Jpeg.of(bytes)))))

        read(pdf) { doc ->
            assertEquals(2, doc.numberOfPages)
            assertEquals(emptyList<PDImageXObject>(), images(doc, 0))
            val image = images(doc, 1).single()
            assertEquals(400, image.width)
            assertEquals(300, image.height)
            assertArrayEquals(bytes, image.cosObject.createRawInputStream().use { it.readAllBytes() })
            val stripper = PDFTextStripper().apply { startPage = 2; endPage = 2 }
            assertEquals("Receipt: lot 1", stripper.getText(doc).trim())
        }
    }

    @Test
    fun `a picture is drawn as large as fits below its caption, keeping its shape`() {
        val tall = simplePdf("Report", listOf(PdfBlock.Picture("Tall", checkNotNull(Jpeg.of(jpeg(100, 1000))))))
        val wide = simplePdf("Report", listOf(PdfBlock.Picture("Wide", checkNotNull(Jpeg.of(jpeg(1000, 100))))))

        // The content stream draws it with "w 0 0 h x y cm": tall ones are as high as the page allows, wide ones as wide.
        fun drawn(pdf: ByteArray) = read(pdf) { doc ->
            val content = doc.getPage(0).contents.readAllBytes().decodeToString()
            Regex("""([\d.]+) 0 0 ([\d.]+) ([\d.]+) ([\d.]+) cm""").find(content)!!.groupValues.drop(1).map { it.toFloat() }
        }
        val (tallW, tallH, _, tallY) = drawn(tall)
        assertEquals(54f, tallY, 0.5f)
        assertEquals(tallH / 10, tallW, 0.5f)
        assertTrue(tallH in 600f..660f, "drawn $tallH high")
        val (wideW, wideH, wideX) = drawn(wide)
        assertEquals(504f, wideW, 0.5f)
        assertEquals(50.4f, wideH, 0.5f)
        assertEquals(54f, wideX, 0.5f)
    }

    @Test
    fun `a small picture isn't blown up`() {
        val pdf = simplePdf("Report", listOf(PdfBlock.Picture("Small", checkNotNull(Jpeg.of(jpeg(120, 80))))))

        val content = read(pdf) { it.getPage(0).contents.readAllBytes().decodeToString() }
        assertTrue(content.contains(Regex("""120(\.0+)? 0 0 80(\.0+)? """)), content)
    }

    @Test
    fun `a grey JPEG is drawn in grey`() {
        val pdf = simplePdf("Report", listOf(PdfBlock.Picture("Grey", checkNotNull(Jpeg.of(jpeg(10, 10, BufferedImage.TYPE_BYTE_GRAY))))))

        read(pdf) { doc -> assertEquals("DeviceGray", images(doc, 0).single().colorSpace.name) }
    }

    @Test
    fun `a colour JPEG is drawn in colour`() {
        val pdf = simplePdf("Report", listOf(PdfBlock.Picture("Colour", checkNotNull(Jpeg.of(jpeg(10, 10))))))

        read(pdf) { doc -> assertEquals("DeviceRGB", images(doc, 0).single().colorSpace.name) }
    }

    @Test
    fun `a JPEG's size is read from its header`() {
        val jpeg = checkNotNull(Jpeg.of(jpeg(321, 123)))

        assertEquals(321, jpeg.width)
        assertEquals(123, jpeg.height)
        assertEquals(3, jpeg.components)
    }

    @Test
    fun `anything but a whole JPEG isn't one`() {
        assertNull(Jpeg.of(png()))
        assertNull(Jpeg.of(ByteArray(0)))
        assertNull(Jpeg.of(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
        assertNull(Jpeg.of(jpeg(10, 10).copyOf(12)))
        assertNotNull(Jpeg.of(jpeg(10, 10)))
    }
}
