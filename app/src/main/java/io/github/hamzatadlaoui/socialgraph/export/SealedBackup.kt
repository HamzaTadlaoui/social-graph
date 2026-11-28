package io.github.hamzatadlaoui.socialgraph.export

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * A backup sealed with a password, for a file that will sit in Downloads, on
 * a cloud drive or in an email - the places the phone's own encryption does
 * not reach once the file has left the app.
 *
 * The zip is cut into [SEGMENT]-byte segments, each sealed with AES-256-GCM,
 * so a backup of any size is written and read in a fixed amount of memory,
 * and nothing is handed on before the segment it came from has been checked.
 * Each segment's nonce carries its number and whether it is the last, so
 * segments cannot be reordered, dropped or cut short without the file
 * refusing to open: the STREAM construction of Hoang, Reyhanitabar, Rogaway
 * and Vizár, as Tink's streaming AEAD and age use it.
 *
 * The key is PBKDF2-HMAC-SHA256 of the password, written out here rather than
 * taken from `SecretKeyFactory`: Android's own implementations have differed
 * over how a non-ASCII password becomes bytes, and a backup sealed with an
 * Arabic password has to open on any phone. The password is NFC-normalised
 * and encoded as UTF-8. Two keys are drawn from the result, one to seal with
 * and one for a short check value kept in the header, which is how a wrong
 * password is told from a damaged file before anything is read.
 *
 * Layout, all integers big-endian:
 *
 *     "SGSEALED"     8 bytes
 *     version        1 byte (1)
 *     iterations     4 bytes
 *     salt          16 bytes
 *     nonce prefix   7 bytes
 *     check         16 bytes
 *     segments       ciphertext and 16-byte tag; all but the last hold exactly SEGMENT bytes
 *
 * The nonce of segment `i` is the prefix, then `i` in four bytes, then 1 for
 * the last segment and 0 otherwise. Every segment is authenticated together
 * with the whole header.
 */
object SealedBackup {

    const val SEGMENT = 64 * 1024

    /** OWASP's figure for PBKDF2-HMAC-SHA256 (2023): about a second on a phone, once per backup. */
    const val ITERATIONS = 600_000

    /** Enforced where the password is chosen; [seal] itself takes any non-empty one. */
    const val MIN_PASSWORD = 8

    /** Past this a file is asking for minutes of work before it can be refused. */
    private const val MAX_ITERATIONS = 10_000_000

    private val MAGIC = "SGSEALED".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    private const val SALT = 16
    private const val PREFIX = 7
    private const val CHECK = 16
    private const val TAG = 16
    private const val HEADER = 8 + 1 + 4 + SALT + PREFIX + CHECK

    /** The password does not open this backup. */
    class WrongPassword : IOException("That password does not open this backup")

    /** Not a sealed backup this app can read, or one that has been cut short or changed. */
    class Damaged(message: String) : IOException(message)

    /**
     * Whether [input] starts the way a sealed backup does. Reads only the
     * first few bytes and puts them back, so the same stream can then be
     * handed to [open] or read as a plain zip.
     */
    fun isSealed(input: InputStream): Boolean {
        require(input.markSupported()) { "isSealed needs a stream that can be rewound" }
        input.mark(MAGIC.size)
        val start = ByteArray(MAGIC.size)
        val read = readUpTo(input, start, 0, start.size)
        input.reset()
        return read == MAGIC.size && start.contentEquals(MAGIC)
    }

    /**
     * A stream that seals whatever is written to it into [out]. Closing it
     * writes the last segment and closes [out]; a backup that is not closed
     * is not finished, and will not open.
     */
    fun seal(
        out: OutputStream,
        password: CharArray,
        random: SecureRandom = SecureRandom(),
        iterations: Int = ITERATIONS,
    ): OutputStream {
        require(password.isNotEmpty()) { "A sealed backup needs a password" }
        require(iterations in 1..MAX_ITERATIONS)
        val salt = ByteArray(SALT).also(random::nextBytes)
        val prefix = ByteArray(PREFIX).also(random::nextBytes)
        val keys = Keys.derive(password, salt, iterations)
        val header = ByteBuffer.allocate(HEADER)
            .put(MAGIC).put(VERSION).putInt(iterations).put(salt).put(prefix).put(keys.check)
            .array()
        out.write(header)
        return Sealing(out, keys.seal, prefix, header)
    }

    /**
     * The backup inside [input], as a stream that checks each segment before
     * handing any of it on. Throws [WrongPassword] straight away when the
     * password does not fit, and [Damaged] - now or while reading - when the
     * file is not a whole, unaltered sealed backup.
     */
    fun open(input: InputStream, password: CharArray): InputStream {
        val header = ByteArray(HEADER)
        if (readUpTo(input, header, 0, HEADER) < HEADER) throw Damaged("Too short to be a sealed backup")
        if (!header.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw Damaged("Not a sealed backup")
        if (header[MAGIC.size] != VERSION) throw Damaged("A sealed backup from a newer version of the app")
        val fields = ByteBuffer.wrap(header, MAGIC.size + 1, HEADER - MAGIC.size - 1)
        val iterations = fields.int
        if (iterations !in 1..MAX_ITERATIONS) throw Damaged("Implausible key strength: $iterations")
        val salt = ByteArray(SALT).also { fields.get(it) }
        val prefix = ByteArray(PREFIX).also { fields.get(it) }
        val check = ByteArray(CHECK).also { fields.get(it) }

        if (password.isEmpty()) throw WrongPassword()
        val keys = Keys.derive(password, salt, iterations)
        if (!MessageDigest.isEqual(keys.check, check)) throw WrongPassword()
        return Opening(input, keys.seal, prefix, header)
    }

    /**
     * PBKDF2-HMAC-SHA256, RFC 8018 section 5.2. Public for its test, which
     * holds it to the RFC 7914 vectors and to the JDK's own implementation.
     */
    fun pbkdf2(password: ByteArray, salt: ByteArray, iterations: Int, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val out = ByteArray(length)
        val u = ByteArray(mac.macLength)
        var block = 1
        var offset = 0
        while (offset < length) {
            mac.update(salt)
            mac.update(ByteBuffer.allocate(4).putInt(block).array())
            mac.doFinal(u, 0)
            val t = u.copyOf()
            for (round in 1 until iterations) {
                mac.update(u)
                mac.doFinal(u, 0)
                for (k in t.indices) t[k] = (t[k].toInt() xor u[k].toInt()).toByte()
            }
            val n = minOf(t.size, length - offset)
            System.arraycopy(t, 0, out, offset, n)
            offset += n
            block++
        }
        return out
    }

    private class Keys(val seal: SecretKeySpec, val check: ByteArray) {
        companion object {
            fun derive(password: CharArray, salt: ByteArray, iterations: Int): Keys {
                val normal = Normalizer.normalize(CharBuffer.wrap(password), Normalizer.Form.NFC)
                val bytes = normal.toByteArray(Charsets.UTF_8)
                val master = pbkdf2(bytes, salt, iterations, 32)
                bytes.fill(0)
                val mac = Mac.getInstance("HmacSHA256")
                mac.init(SecretKeySpec(master, "HmacSHA256"))
                val seal = mac.doFinal("social-graph backup: seal".toByteArray(Charsets.US_ASCII))
                val check = mac.doFinal("social-graph backup: check".toByteArray(Charsets.US_ASCII)).copyOf(CHECK)
                master.fill(0)
                return Keys(SecretKeySpec(seal, "AES"), check)
            }
        }
    }

    private fun nonce(prefix: ByteArray, index: Int, last: Boolean): GCMParameterSpec =
        GCMParameterSpec(
            TAG * 8,
            ByteBuffer.allocate(12).put(prefix).putInt(index).put(if (last) 1.toByte() else 0.toByte()).array(),
        )

    private class Sealing(
        private val out: OutputStream,
        private val key: SecretKeySpec,
        private val prefix: ByteArray,
        private val header: ByteArray,
    ) : OutputStream() {
        private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        private val buffer = ByteArray(SEGMENT)
        private var filled = 0
        private var index = 0
        private var closed = false

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (closed) throw IOException("Sealed backup already closed")
            var from = off
            var left = len
            while (left > 0) {
                // A full segment goes out only once more is known to follow,
                // since whichever segment turns out last is sealed as such.
                if (filled == SEGMENT) emit(last = false)
                val n = minOf(left, SEGMENT - filled)
                System.arraycopy(b, from, buffer, filled, n)
                filled += n
                from += n
                left -= n
            }
        }

        override fun flush() = out.flush()

        override fun close() {
            if (closed) return
            closed = true
            try {
                emit(last = true)
                out.flush()
            } finally {
                out.close()
            }
        }

        private fun emit(last: Boolean) {
            if (index == Int.MAX_VALUE) throw IOException("Backup too large to seal")
            cipher.init(Cipher.ENCRYPT_MODE, key, nonce(prefix, index, last))
            cipher.updateAAD(header)
            out.write(cipher.doFinal(buffer, 0, filled))
            index++
            filled = 0
        }
    }

    private class Opening(
        private val input: InputStream,
        private val key: SecretKeySpec,
        private val prefix: ByteArray,
        private val header: ByteArray,
    ) : InputStream() {
        private val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        private val sealed = ByteArray(SEGMENT + TAG)
        private var plain = ByteArray(0)
        private var pos = 0
        private var index = 0
        private var finished = false

        /** One byte read past a full segment, to learn whether another follows it. */
        private var carried = -1

        /** Once a segment has failed its check, nothing after it is read. */
        private var failure: IOException? = null

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) == -1) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            failure?.let { throw it }
            if (len == 0) return 0
            while (pos == plain.size) {
                if (finished) return -1
                next()
            }
            val n = minOf(len, plain.size - pos)
            System.arraycopy(plain, pos, b, off, n)
            pos += n
            return n
        }

        override fun available(): Int = plain.size - pos

        override fun close() = input.close()

        private fun next() {
            var n = 0
            if (carried >= 0) {
                sealed[0] = carried.toByte()
                carried = -1
                n = 1
            }
            n += readUpTo(input, sealed, n, sealed.size - n)
            val last = n < sealed.size || input.read().also { carried = it } == -1
            if (n < TAG) fail(Damaged("The backup stops partway"))
            plain = try {
                cipher.init(Cipher.DECRYPT_MODE, key, nonce(prefix, index, last))
                cipher.updateAAD(header)
                cipher.doFinal(sealed, 0, n)
            } catch (e: GeneralSecurityException) {
                fail(Damaged("Part ${index + 1} of the backup does not check out"))
            }
            pos = 0
            index++
            finished = last
        }

        private fun fail(e: IOException): Nothing {
            failure = e
            throw e
        }
    }

    private fun readUpTo(input: InputStream, into: ByteArray, off: Int, len: Int): Int {
        var total = 0
        while (total < len) {
            val n = input.read(into, off + total, len - total)
            if (n < 0) break
            total += n
        }
        return total
    }
}
