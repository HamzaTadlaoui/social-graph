package io.github.hamzatadlaoui.socialgraph

import io.github.hamzatadlaoui.socialgraph.export.SealedBackup
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.SecureRandom
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class SealedBackupTest {

    private val password = "correct horse battery".toCharArray()

    /** Few iterations, so the tests run in milliseconds; the header records whatever was used. */
    private fun sealed(plain: ByteArray, with: CharArray = password, iterations: Int = 1_000): ByteArray {
        val out = ByteArrayOutputStream()
        SealedBackup.seal(out, with, SecureRandom(), iterations).use { it.write(plain) }
        return out.toByteArray()
    }

    private fun opened(file: ByteArray, with: CharArray = password): ByteArray =
        SealedBackup.open(ByteArrayInputStream(file), with).use { it.readBytes() }

    private fun bytes(size: Int, seed: Long = size.toLong()) = ByteArray(size).also { Random(seed).nextBytes(it) }

    private fun hex(text: String) = text.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun `pbkdf2 gives the RFC 7914 test vectors`() {
        assertArrayEquals(
            hex(
                "55ac046e56e3089fec1691c22544b605f94185216dde0465e68b9d57c20dacbc" +
                    "49ca9cccf179b645991664b39d77ef317c71b845b1e30bd509112041d3a19783",
            ),
            SealedBackup.pbkdf2("passwd".toByteArray(), "salt".toByteArray(), 1, 64),
        )
        assertArrayEquals(
            hex(
                "4ddcd8f60b98be21830cee5ef22701f9641a4418d04c0414aeff08876b34ab56" +
                    "a1d425a1225833549adb841b51c9b3176a272bdebba1d078478f62b397f33c8d",
            ),
            SealedBackup.pbkdf2("Password".toByteArray(), "NaCl".toByteArray(), 80_000, 64),
        )
    }

    @Test
    fun `pbkdf2 agrees with the JDK's own for ordinary passwords`() {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        for ((i, word) in listOf("a", "hunter22", "correct horse battery staple").withIndex()) {
            val salt = bytes(16, seed = i.toLong())
            val theirs = factory.generateSecret(PBEKeySpec(word.toCharArray(), salt, 4_096, 256)).encoded
            assertArrayEquals(word, theirs, SealedBackup.pbkdf2(word.toByteArray(), salt, 4_096, 32))
        }
    }

    @Test
    fun `every size comes back as it went in, across segment edges`() {
        val s = SealedBackup.SEGMENT
        for (size in listOf(0, 1, 100, s - 1, s, s + 1, 2 * s, 3 * s + 17)) {
            val plain = bytes(size)
            assertArrayEquals("size $size", plain, opened(sealed(plain)))
        }
    }

    @Test
    fun `reading a byte at a time gives the same as reading it whole`() {
        val plain = bytes(SealedBackup.SEGMENT + 300)
        val input = SealedBackup.open(ByteArrayInputStream(sealed(plain)), password)
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) break
            out.write(b)
        }
        assertArrayEquals(plain, out.toByteArray())
    }

    @Test
    fun `a zip goes through whole, the way a backup does`() {
        val zipped = ByteArrayOutputStream()
        ZipOutputStream(SealedBackup.seal(zipped, password, SecureRandom(), 1_000)).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write("""{"version":6}""".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("photos/a.jpg"))
            zip.write(bytes(200_000))
            zip.closeEntry()
        }

        val names = mutableListOf<String>()
        ZipInputStream(SealedBackup.open(ByteArrayInputStream(zipped.toByteArray()), password)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                names += entry.name
                if (entry.name == "photos/a.jpg") assertArrayEquals(bytes(200_000), zip.readBytes())
            }
        }
        assertEquals(listOf("backup.json", "photos/a.jpg"), names)
    }

    @Test
    fun `the wrong password is told apart before anything is read`() {
        val file = sealed(bytes(1_000))
        assertThrows(SealedBackup.WrongPassword::class.java) {
            SealedBackup.open(ByteArrayInputStream(file), "correct horse battery!".toCharArray())
        }
    }

    @Test
    fun `an Arabic password opens it, however its letters were typed`() {
        // The same words, once with waw-hamza as one letter (U+0624) and once
        // as a waw followed by a combining hamza (U+0648 U+0654).
        val composed = "سرّ مؤمن".toCharArray()
        val decomposed = "سرّ مؤمن".toCharArray()
        assertNotEquals(String(composed), String(decomposed))
        val plain = bytes(5_000)
        assertArrayEquals(plain, opened(sealed(plain, with = composed), with = decomposed))
    }

    @Test
    fun `nothing of the zip shows through, and no two seals are alike`() {
        val plain = ByteArray(3 * SealedBackup.SEGMENT) { 'P'.code.toByte() }
        val one = sealed(plain)
        val two = sealed(plain)
        assertFalse(one.contentEquals(two))
        assertFalse(String(one, Charsets.ISO_8859_1).contains("P".repeat(64)))
    }

    @Test
    fun `a changed byte anywhere stops it opening`() {
        val file = sealed(bytes(2 * SealedBackup.SEGMENT + 10))
        // In the middle of the second segment, in the last one's tag, and in the nonce prefix (bytes 29-35).
        for (at in listOf(52 + SealedBackup.SEGMENT + 16 + 500, file.size - 1, 30)) {
            val bent = file.copyOf().also { it[at] = (it[at].toInt() xor 1).toByte() }
            assertThrows("byte $at", SealedBackup.Damaged::class.java) { opened(bent) }
        }
    }

    @Test
    fun `a file cut short at a segment's end, or anywhere, does not open`() {
        val segment = SealedBackup.SEGMENT + 16
        val file = sealed(bytes(3 * SealedBackup.SEGMENT + 10))
        for (keep in listOf(52 + segment, 52 + 2 * segment, file.size - 1, 60)) {
            assertThrows("kept $keep", SealedBackup.Damaged::class.java) { opened(file.copyOf(keep)) }
        }
    }

    @Test
    fun `segments swapped round do not open`() {
        val segment = SealedBackup.SEGMENT + 16
        val file = sealed(bytes(3 * SealedBackup.SEGMENT))
        val swapped = file.copyOf()
        System.arraycopy(file, 52 + segment, swapped, 52, segment)
        System.arraycopy(file, 52, swapped, 52 + segment, segment)
        assertThrows(SealedBackup.Damaged::class.java) { opened(swapped) }
    }

    @Test
    fun `once it has failed it keeps failing`() {
        val file = sealed(bytes(2 * SealedBackup.SEGMENT + 10))
        val bent = file.copyOf().also { it[52 + 10] = (it[52 + 10].toInt() xor 1).toByte() }
        val input = SealedBackup.open(ByteArrayInputStream(bent), password)
        assertThrows(SealedBackup.Damaged::class.java) { input.read(ByteArray(10)) }
        assertThrows(SealedBackup.Damaged::class.java) { input.read(ByteArray(10)) }
    }

    @Test
    fun `a sealed file is recognised without being consumed, and a zip is not taken for one`() {
        val file = sealed(bytes(10))
        val input: InputStream = ByteArrayInputStream(file).buffered()
        assertTrue(SealedBackup.isSealed(input))
        assertArrayEquals(bytes(10), SealedBackup.open(input, password).readBytes())

        val zip = ByteArrayOutputStream().also { ZipOutputStream(it).use { z -> z.putNextEntry(ZipEntry("x")) } }
        val plain = ByteArrayInputStream(zip.toByteArray()).buffered()
        assertFalse(SealedBackup.isSealed(plain))
        assertEquals('P'.code, plain.read())
        assertFalse(SealedBackup.isSealed(ByteArrayInputStream(ByteArray(3)).buffered()))
    }

    @Test
    fun `what is not a sealed backup is refused as such`() {
        assertThrows(SealedBackup.Damaged::class.java) { opened(ByteArray(0)) }
        assertThrows(SealedBackup.Damaged::class.java) { opened(ByteArray(100)) }
        val newer = sealed(bytes(10)).also { it[8] = 2 }
        assertThrows(SealedBackup.Damaged::class.java) { opened(newer) }
    }
}
