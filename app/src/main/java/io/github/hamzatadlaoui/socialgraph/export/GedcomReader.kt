package io.github.hamzatadlaoui.socialgraph.export

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.Normalizer

/**
 * One line of a GEDCOM file and the lines under it: `1 BIRT` with its
 * `2 DATE 12 MAR 1974` as a child.
 */
class GedcomNode(val level: Int, val xref: String?, val tag: String, val value: String) {

    val children = mutableListOf<GedcomNode>()

    fun first(tag: String): GedcomNode? = children.firstOrNull { it.tag == tag }

    fun all(tag: String): List<GedcomNode> = children.filter { it.tag == tag }

    /** The value of the first [tag] under this one, or "" when there is none. */
    fun valueOf(tag: String): String = first(tag)?.value.orEmpty()

    /** The value as a pointer to another record - `@I1@` - or null when it is plain text. */
    val pointer: String? get() = value.takeIf { POINTER.matches(it) }

    /**
     * The value with its continuation lines put back: CONC joins straight
     * on, CONT starts a new line. Long notes are split this way to keep
     * every line of the file short.
     */
    fun text(): String = buildString {
        append(value)
        for (child in children) {
            when (child.tag) {
                "CONC" -> append(child.value)
                "CONT" -> append('\n').append(child.value)
            }
        }
    }

    companion object {
        private val POINTER = Regex("@[^@#][^@]*@")
    }
}

/**
 * Reads a GEDCOM file into its records, whatever it was saved in: UTF-8
 * (with or without a byte order mark), UTF-16, the Windows code page, or
 * ANSEL, the library character set older genealogy programs still write.
 */
object GedcomReader {

    /** The top-level records - `0 HEAD`, `0 @I1@ INDI`, `0 @F1@ FAM`, ... - in file order. */
    fun read(input: InputStream): List<GedcomNode> = parse(decode(input.readBytes()))

    fun parse(text: String): List<GedcomNode> {
        val records = mutableListOf<GedcomNode>()
        val open = ArrayDeque<GedcomNode>()

        for (raw in text.lineSequence()) {
            val line = raw.trimEnd('\r', '\n').trimStart()
            if (line.isEmpty()) continue
            val match = LINE.matchEntire(line)
            if (match == null) {
                // Not a GEDCOM line: some programs wrap a long note without
                // marking it. Keep the words with the line they belong to.
                open.lastOrNull { it.tag != "CONC" && it.tag != "CONT" }?.let { owner ->
                    owner.children += GedcomNode(owner.level + 1, null, "CONT", line)
                }
                continue
            }
            val level = match.groupValues[1].toIntOrNull() ?: continue
            val xref = match.groupValues[2].ifEmpty { null }
            val tag = match.groupValues[3].uppercase()
            val value = match.groupValues[4].let { if (NOT_POINTER.matches(it)) it.replace("@@", "@") else it }
            val node = GedcomNode(level, xref, tag, value)

            while (open.isNotEmpty() && open.last().level >= level) open.removeLast()
            val parent = open.lastOrNull()
            if (parent == null) {
                if (level == 0) records += node else continue
            } else {
                parent.children += node
            }
            open.addLast(node)
        }
        return records
    }

    /** Works out the character set and decodes the whole file with it. */
    fun decode(bytes: ByteArray): String {
        fun startsWith(vararg prefix: Int) =
            bytes.size >= prefix.size && prefix.indices.all { bytes[it].toInt() and 0xFF == prefix[it] }

        when {
            startsWith(0xEF, 0xBB, 0xBF) -> return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            startsWith(0xFF, 0xFE) -> return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            startsWith(0xFE, 0xFF) -> return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            // "0 HEAD" in UTF-16 with no mark: every other byte is a zero.
            bytes.size >= 2 && bytes[0].toInt() == '0'.code && bytes[1].toInt() == 0 ->
                return String(bytes, Charsets.UTF_16LE)
            bytes.size >= 2 && bytes[0].toInt() == 0 && bytes[1].toInt() == '0'.code ->
                return String(bytes, Charsets.UTF_16BE)
        }

        // The header names the character set; it is plain ASCII whatever the rest is.
        val head = String(bytes, 0, minOf(bytes.size, HEADER_BYTES), Charsets.ISO_8859_1)
        val declared = Regex("(?m)^\\s*1\\s+CHAR\\s+(.+?)\\s*$").find(head)?.groupValues?.get(1)?.uppercase()

        return when (declared) {
            "ANSEL" -> Ansel.decode(bytes)
            "ANSI", "WINDOWS-1252", "IBM WINDOWS", "CP1252" -> String(bytes, charset("windows-1252"))
            "ISO-8859-1", "ISO8859-1", "LATIN1" -> String(bytes, Charsets.ISO_8859_1)
            "IBMPC", "IBM DOS", "CP437" -> String(bytes, charset("IBM437"))
            // UTF-8, ASCII, or nothing said: UTF-8 if it reads as UTF-8,
            // otherwise the Windows code page most old files really are in.
            else -> strictUtf8(bytes) ?: String(bytes, charset("windows-1252"))
        }
    }

    private fun charset(name: String): Charset =
        runCatching { Charset.forName(name) }.getOrDefault(Charsets.ISO_8859_1)

    private fun strictUtf8(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        null
    }

    private const val HEADER_BYTES = 4096

    /** `level [@xref@] TAG [value]`, the value after exactly one space. */
    private val LINE = Regex("(\\d{1,2})\\s+(?:(@[^@]+@)\\s+)?([A-Za-z0-9_]+)(?: (.*))?")

    /** A value that is not a lone pointer, where "@@" is an escaped "@". */
    private val NOT_POINTER = Regex("(?!@[^@#][^@]*@$).*")
}

/**
 * ANSEL (ANSI Z39.47), the character set of MARC library records and of
 * GEDCOM before UTF-8 took over. ASCII below 0x80; above it a few dozen
 * letters of its own, and accents that come *before* the letter they sit
 * on - the opposite of Unicode's combining marks, which come after.
 */
internal object Ansel {

    fun decode(bytes: ByteArray): String {
        val out = StringBuilder(bytes.size)
        val accents = StringBuilder()
        for (byte in bytes) {
            val b = byte.toInt() and 0xFF
            val combining = COMBINING[b]
            if (combining != null) {
                accents.append(combining)
                continue
            }
            out.append(if (b < 0x80) b.toChar() else SPACING[b] ?: REPLACEMENT)
            if (accents.isNotEmpty()) {
                out.append(accents)
                accents.clear()
            }
        }
        out.append(accents)
        return Normalizer.normalize(out, Normalizer.Form.NFC)
    }

    private val SPACING: Map<Int, Char> = mapOf(
        0xA1 to 'Ł', 0xA2 to 'Ø', 0xA3 to 'Đ', 0xA4 to 'Þ', 0xA5 to 'Æ', 0xA6 to 'Œ',
        0xA7 to 'ʹ', 0xA8 to '·', 0xA9 to '♭', 0xAA to '®', 0xAB to '±', 0xAC to 'Ơ',
        0xAD to 'Ư', 0xAE to 'ʼ', 0xB0 to 'ʻ', 0xB1 to 'ł', 0xB2 to 'ø', 0xB3 to 'đ',
        0xB4 to 'þ', 0xB5 to 'æ', 0xB6 to 'œ', 0xB7 to 'ʺ', 0xB8 to 'ı', 0xB9 to '£',
        0xBA to 'ð', 0xBC to 'ơ', 0xBD to 'ư', 0xBE to '□', 0xBF to '■', 0xC0 to '°',
        0xC1 to 'ℓ', 0xC2 to '℗', 0xC3 to '©', 0xC4 to '♯', 0xC5 to '¿', 0xC6 to '¡',
        0xC7 to 'ß', 0xC8 to '€', 0xCF to 'ß',
    )

    /** Each accent's byte, and the Unicode combining mark it stands for. */
    private val COMBINING: Map<Int, Char> = mapOf(
        0xE0 to 0x0309, 0xE1 to 0x0300, 0xE2 to 0x0301, 0xE3 to 0x0302, 0xE4 to 0x0303,
        0xE5 to 0x0304, 0xE6 to 0x0306, 0xE7 to 0x0307, 0xE8 to 0x0308, 0xE9 to 0x030C,
        0xEA to 0x030A, 0xEB to 0xFE20, 0xEC to 0xFE21, 0xED to 0x0315, 0xEE to 0x030B,
        0xEF to 0x0310, 0xF0 to 0x0327, 0xF1 to 0x0328, 0xF2 to 0x0323, 0xF3 to 0x0324,
        0xF4 to 0x0325, 0xF5 to 0x0333, 0xF6 to 0x0332, 0xF7 to 0x0326, 0xF8 to 0x031C,
        0xF9 to 0x032E, 0xFA to 0xFE22, 0xFB to 0xFE23, 0xFE to 0x0313,
    ).mapValues { Char(it.value) }

    /** What a byte ANSEL has no letter for reads as. */
    private val REPLACEMENT = Char(0xFFFD)
}
