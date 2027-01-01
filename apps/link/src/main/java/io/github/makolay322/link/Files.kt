package io.github.makolay322.link

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

object Files {
    const val LIMIT = 64 * 1024 * 1024

    fun validate(name: String, size: Any?): Int {
        if (size !is Int || size < 0 || name.isBlank() || name != name.trim() ||
            name.startsWith('.') || name.endsWith('.') || name.toByteArray().size > 180 ||
            !Charsets.UTF_8.newEncoder().canEncode(name) ||
            name.any { it.isISOControl() || it in "/\\:*?\"<>|" || it.category == CharCategory.FORMAT }) {
            throw Protocol.Failure("bad_message")
        }
        if (size > LIMIT) throw Protocol.Failure("too_large")
        return size
    }

    /** null means an unknown source length. Never read more than one byte past the bound. */
    fun copy(input: InputStream, output: OutputStream, size: Int?, sourceFile: Boolean) {
        val buffer = ByteArray(64 * 1024)
        var left = size ?: LIMIT
        while (left > 0) {
            val n = input.read(buffer, 0, minOf(left, buffer.size))
            if (n < 0 && size == null) return
            if (n <= 0) throw Protocol.Failure("bad_message")
            output.write(buffer, 0, n)
            left -= n
        }
        if (sourceFile && input.read() != -1) throw Protocol.Failure("too_large")
    }

    fun send(context: Context, uri: Uri) {
        if (uri.scheme != "content" || uri.authority.isNullOrBlank()) throw Protocol.Failure("bad_message")
        val peer = Peer.load(context) ?: throw Protocol.Failure("no_peer")
        val resolver = context.contentResolver
        val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val (name, length) = resolver.query(uri, columns, null, null, null)?.use {
            if (!it.moveToFirst()) throw Protocol.Failure("bad_message")
            val index = it.getColumnIndex(OpenableColumns.SIZE)
            it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) to
                if (index < 0 || it.isNull(index)) null else it.getLong(index)
        } ?: throw Protocol.Failure("bad_message")
        if (length != null && length !in 0L..LIMIT.toLong()) throw Protocol.Failure("too_large")
        validate(name, length?.toInt() ?: 0)
        val stream = resolver.openInputStream(uri) ?: throw Protocol.Failure("bad_message")
        stream.use { input ->
            if (length != null) upload(context, peer, name, length.toInt(), input)
            else {
                val temp = File.createTempFile("share", null, context.cacheDir)
                try {
                    temp.outputStream().use { copy(input, it, null, true) }
                    temp.inputStream().use { upload(context, peer, name, temp.length().toInt(), it) }
                } finally {
                    temp.delete()
                }
            }
        }
    }

    private fun upload(context: Context, peer: Peer, name: String, size: Int, input: InputStream) {
        Link.session(context, 180) { c ->
            c.requireFeature("file")
            if (!peer.certificate.contentEquals(c.certificate)) throw Protocol.Failure("unpaired")
            val id = UUID.randomUUID().toString()
            c.send(Connection.message("file").put("id", id).put("filename", name).put("size", size))
            if (c.expect("ready").opt("id") != id) throw Protocol.Failure("bad_message")
            copy(input, c.output, size, true)
            c.send(Connection.message("end").put("id", id))
            if (c.expect("ack").opt("id") != id) throw Protocol.Failure("bad_message")
        }
    }

    fun pull(context: Context): Boolean = Link.session(context, 180) { c ->
        c.requireFeature("file")
        c.send(Connection.message("pull_file"))
        val msg = c.read()
        if (msg.opt("type") == "empty") return@session false
        val id = Protocol.string(msg, "id")
        if (msg.opt("type") != "file" || id.length !in 1..64) throw Protocol.Failure("bad_message")
        val name = Protocol.string(msg, "filename")
        val size = validate(name, msg.opt("size"))
        download(context, name) { out ->
            c.send(Connection.message("ready").put("id", id))
            copy(c.input, out, size, false)
            if (c.expect("end").opt("id") != id ||
                !c.certificate.contentEquals(Peer.load(context)?.certificate)) throw Protocol.Failure("bad_message")
        }
        c.send(Connection.message("ack").put("id", id))
        true
    }

    private fun download(context: Context, name: String, write: (OutputStream) -> Unit) {
        if (Build.VERSION.SDK_INT >= 29) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
            try {
                checkNotNull(resolver.openOutputStream(uri)).use(write)
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                check(resolver.update(uri, values, null, null) == 1)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            dir.mkdirs()
            val file = File(dir, name)
            check(file.canonicalFile.parentFile == dir.canonicalFile && file.createNewFile())
            try {
                file.outputStream().use(write)
            } catch (e: Exception) {
                file.delete()
                throw e
            }
        }
    }
}
