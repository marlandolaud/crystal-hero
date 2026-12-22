package com.crystallistings.domain

import java.io.ByteArrayOutputStream
import java.math.BigDecimal
import java.math.RoundingMode

/** What a [simplePdf] is made of, top to bottom. */
internal sealed interface PdfBlock {
    /** A heading, in bold; never wrapped. */
    data class Heading(val text: String) : PdfBlock

    /** A line of text, wrapped between words to fit the page. */
    data class Line(val text: String) : PdfBlock

    /** A blank line. */
    data object Gap : PdfBlock

    /** A picture on a page of its own, under its [caption], as large as fits but never larger than it is. */
    data class Picture(val caption: String, val jpeg: Jpeg) : PdfBlock
}

private const val PAGE_WIDTH = 612f
private const val PAGE_HEIGHT = 792f
private const val MARGIN = 54f
private const val TEXT_SIZE = 11f
private const val HEADING_SIZE = 13f
private const val LEADING = 15f
private const val TEXT_WIDTH = PAGE_WIDTH - 2 * MARGIN
private const val TOP = PAGE_HEIGHT - MARGIN - TEXT_SIZE

/** Helvetica's widths, in thousandths of the type size, for the printable ASCII characters (space to ~). */
private val HELVETICA_WIDTHS = intArrayOf(
    278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278,
    556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556,
    1015, 667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778,
    667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556,
    333, 556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556,
    556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584,
)

/** Characters outside Latin-1 that Windows' code page 1252 (PDF's WinAnsiEncoding) has, and their codes. */
private val WIN_ANSI_EXTRA = mapOf(
    '€' to 0x80, '‚' to 0x82, 'ƒ' to 0x83, '„' to 0x84, '…' to 0x85, '†' to 0x86, '‡' to 0x87, 'ˆ' to 0x88,
    '‰' to 0x89, 'Š' to 0x8A, '‹' to 0x8B, 'Œ' to 0x8C, 'Ž' to 0x8E, '‘' to 0x91, '’' to 0x92, '“' to 0x93,
    '”' to 0x94, '•' to 0x95, '–' to 0x96, '—' to 0x97, '˜' to 0x98, '™' to 0x99, 'š' to 0x9A, '›' to 0x9B,
    'œ' to 0x9C, 'ž' to 0x9E, 'Ÿ' to 0x9F,
    // Not in the code page: the money minus sign the screens use, drawn as a hyphen.
    '−' to '-'.code,
)

/** [text] in WinAnsiEncoding, with a question mark for each character it hasn't got. */
internal fun winAnsi(text: String): ByteArray {
    val codes = ArrayList<Int>(text.length)
    var i = 0
    while (i < text.length) {
        val c = text[i]
        codes += when {
            c.code in 0x20..0x7E || c.code in 0xA0..0xFF -> c.code
            else -> WIN_ANSI_EXTRA[c] ?: '?'.code
        }
        // A character beyond the basic plane (most emoji) is two chars, but one question mark.
        i += if (c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) 2 else 1
    }
    return ByteArray(codes.size) { codes[it].toByte() }
}

private fun widthOf(code: Int): Int = if (code in 0x20..0x7E) HELVETICA_WIDTHS[code - 0x20] else 556

/** How wide [text] is in Helvetica at the text size, in points. */
internal fun width(text: String): Float = winAnsi(text).sumOf { widthOf(it.toInt() and 0xFF) } * TEXT_SIZE / 1000

/** [text] split into lines that fit the page: between words where it can be, mid-word where a word is too wide. */
internal fun wrap(text: String): List<String> {
    val lines = mutableListOf<String>()
    var line = ""
    for (word in text.split(' ')) {
        val joined = if (line.isEmpty()) word else "$line $word"
        if (width(joined) <= TEXT_WIDTH) {
            line = joined
            continue
        }
        if (line.isNotEmpty()) lines += line
        line = word
        while (width(line) > TEXT_WIDTH) {
            val fits = (1 until line.length).last { width(line.substring(0, it)) <= TEXT_WIDTH }
            lines += line.substring(0, fits)
            line = line.substring(fits)
        }
    }
    return lines + line
}

/** A number as a PDF has it: at most two places, no trailing zeros. */
private fun num(value: Float): String =
    BigDecimal(value.toDouble()).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

private fun hex(bytes: ByteArray) = bytes.joinToString("", "<", ">") { "%02X".format(it.toInt() and 0xFF) }

/** One page as it is laid out: its content stream, and the images it draws, by name. */
private class Page {
    val content = StringBuilder()
    val images = mutableListOf<Pair<String, Jpeg>>()
    var y = TOP
    val empty get() = content.isEmpty()
}

/**
 * A PDF of [blocks], on US letter pages with one-inch margins, in Helvetica, entitled [title]. Text flows on to a new
 * page when a page is full; each picture has a page of its own.
 */
internal fun simplePdf(title: String, blocks: List<PdfBlock>): ByteArray {
    val pages = mutableListOf(Page())
    var imageCount = 0
    fun page() = pages.last()
    fun newPage() = Page().also { pages += it }
    fun text(line: String, font: String, size: Float) {
        if (page().y < MARGIN) newPage()
        page().content.append("BT /$font ${num(size)} Tf ${num(MARGIN)} ${num(page().y)} Td ${hex(winAnsi(line))} Tj ET\n")
        page().y -= LEADING
    }
    var afterPicture = false
    for (block in blocks) {
        if (afterPicture && block !is PdfBlock.Picture) newPage()
        afterPicture = false
        when (block) {
            is PdfBlock.Heading -> text(block.text, "F2", HEADING_SIZE)
            is PdfBlock.Line -> wrap(block.text).forEach { text(it, "F1", TEXT_SIZE) }
            PdfBlock.Gap -> page().y -= LEADING
            is PdfBlock.Picture -> {
                val page = if (page().empty) page() else newPage()
                wrap(block.caption).forEach { text(it, "F1", TEXT_SIZE) }
                val top = page.y
                val jpeg = block.jpeg
                val scale = minOf(1f, TEXT_WIDTH / jpeg.width, (top - MARGIN) / jpeg.height)
                val w = jpeg.width * scale
                val h = jpeg.height * scale
                val name = "Im${++imageCount}"
                page.images += name to jpeg
                page.content.append("q ${num(w)} 0 0 ${num(h)} ${num(MARGIN)} ${num(top - h)} cm /$name Do Q\n")
                afterPicture = true
            }
        }
    }
    return PdfFile().write(title, pages)
}

/** Writes the objects of a PDF one after another, keeping where each starts for the cross-reference table. */
private class PdfFile {
    private val out = ByteArrayOutputStream()
    private val offsets = mutableListOf<Int>()

    private fun put(text: String) = out.write(text.encodeToByteArray())

    /** Writes the next object, numbered from 1, and returns its number. */
    private fun obj(body: String, stream: ByteArray? = null): Int {
        offsets += out.size()
        val number = offsets.size
        put("$number 0 obj\n$body\n")
        if (stream != null) {
            put("stream\n")
            out.write(stream)
            put("\nendstream\n")
        }
        put("endobj\n")
        return number
    }

    fun write(title: String, pages: List<Page>): ByteArray {
        put("%PDF-1.4\n%")
        // Four bytes above 127 on the second line, as the standard advises, so it is taken for binary.
        out.write(byteArrayOf(0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte()))
        put("\n")
        // The catalog and page tree are written last but numbered first, 1 and 2.
        val catalog = 1
        val tree = 2
        offsets += listOf(0, 0)
        val regular = obj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>")
        val bold = obj("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>")
        val titleUtf16 = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + title.toByteArray(Charsets.UTF_16BE)
        val info = obj("<< /Title ${hex(titleUtf16)} /Producer (Crystal listings) >>")
        val kids = pages.map { page ->
            val images = page.images.joinToString(" ") { (name, jpeg) ->
                val space = if (jpeg.components == 1) "/DeviceGray" else "/DeviceRGB"
                val image = obj(
                    "<< /Type /XObject /Subtype /Image /Width ${jpeg.width} /Height ${jpeg.height} /ColorSpace $space " +
                        "/BitsPerComponent ${jpeg.bits} /Filter /DCTDecode /Length ${jpeg.bytes.size} >>",
                    jpeg.bytes,
                )
                "/$name $image 0 R"
            }
            val content = page.content.toString().encodeToByteArray()
            val stream = obj("<< /Length ${content.size} >>", content)
            obj(
                "<< /Type /Page /Parent $tree 0 R /MediaBox [0 0 ${num(PAGE_WIDTH)} ${num(PAGE_HEIGHT)}] " +
                    "/Resources << /Font << /F1 $regular 0 R /F2 $bold 0 R >> /XObject << $images >> >> /Contents $stream 0 R >>",
            )
        }
        offsets[catalog - 1] = out.size()
        put("$catalog 0 obj\n<< /Type /Catalog /Pages $tree 0 R >>\nendobj\n")
        offsets[tree - 1] = out.size()
        put("$tree 0 obj\n<< /Type /Pages /Kids [${kids.joinToString(" ") { "$it 0 R" }}] /Count ${kids.size} >>\nendobj\n")
        val xref = out.size()
        put("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { put("%010d 00000 n \n".format(it)) }
        put("trailer\n<< /Size ${offsets.size + 1} /Root $catalog 0 R /Info $info 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return out.toByteArray()
    }
}
