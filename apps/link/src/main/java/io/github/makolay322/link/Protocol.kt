package io.github.makolay322.link

import org.json.JSONObject
import org.json.JSONTokener
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest

/** Wire format of docs/link/PROTOCOL.md. Everything read here is hostile input. */
object Protocol {
    const val VERSION = 1
    const val PRE_LIMIT = 4096
    const val LIMIT = 2 * 1024 * 1024
    const val TEXT_LIMIT = 262_144
    private const val DEPTH = 4

    class Failure(val code: String) : IOException(code)

    fun sha(vararg parts: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").run { parts.forEach { update(it) }; digest() }

    fun commit(fpPhone: ByteArray, fpDesktop: ByteArray, noncePhone: ByteArray) =
        sha("kolaylink-commit-v1".toByteArray(), fpPhone, fpDesktop, noncePhone)

    fun code(fpPhone: ByteArray, fpDesktop: ByteArray, noncePhone: ByteArray, nonceDesktop: ByteArray): String {
        val digest = sha("kolaylink-code-v1".toByteArray(), fpPhone, fpDesktop, noncePhone, nonceDesktop)
        val value = java.lang.Long.remainderUnsigned(ByteBuffer.wrap(digest).long, 1_000_000L)
        return value.toString().padStart(6, '0')
    }

    fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    fun unhex32(value: String): ByteArray {
        if (!Regex("[0-9a-f]{64}").matches(value)) throw Failure("bad_message")
        return ByteArray(32) { value.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    fun validText(text: String) = text.isNotEmpty() && text.length <= TEXT_LIMIT &&
        text.toByteArray().size <= TEXT_LIMIT

    fun string(message: JSONObject, key: String): String =
        message.opt(key) as? String ?: throw Failure("bad_message")

    fun write(out: OutputStream, message: JSONObject) {
        val body = message.toString().toByteArray()
        out.write(ByteBuffer.allocate(4 + body.size).putInt(body.size).put(body).array())
        out.flush()
    }

    fun read(input: DataInputStream, limit: Int): JSONObject {
        val length = input.readInt()
        if (length <= 0) throw Failure("bad_message")
        if (length > limit) throw Failure("too_large")
        val body = ByteArray(length)
        input.readFully(body)
        return parse(body)
    }

    private fun parse(body: ByteArray): JSONObject {
        try {
            val text = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(body)).toString()
            checkDepth(text)
            val tokener = JSONTokener(text)
            val message = tokener.nextValue() as? JSONObject ?: throw Failure("bad_message")
            if (tokener.nextClean() != 0.toChar() || message.opt("type") !is String) {
                throw Failure("bad_message")
            }
            return message
        } catch (e: Failure) {
            throw e
        } catch (e: Exception) {
            // Parser messages can quote the input, so they are dropped here.
            throw Failure("bad_message")
        }
    }

    /** org.json recurses per level; refuse deep nesting before it can overflow the stack. */
    fun checkDepth(text: String) {
        var depth = 0
        var quote = ' '
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (quote != ' ') {
                if (c == '\\') i++ else if (c == quote) quote = ' '
            } else when (c) {
                '"', '\'' -> quote = c
                '{', '[' -> if (++depth > DEPTH) throw Failure("bad_message")
                '}', ']' -> depth--
                // org.json also skips comments, which could hide brackets from this scan.
                '/', '#' -> throw Failure("bad_message")
            }
            i++
        }
    }
}
