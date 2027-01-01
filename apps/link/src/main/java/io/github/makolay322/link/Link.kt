package io.github.makolay322.link

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.util.Timer
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import kotlin.concurrent.schedule
import kotlin.concurrent.thread

const val DEFAULT_PORT = 47821

data class Address(val host: String, val port: Int) {
    companion object {
        /** `host`, `host:port`, `[v6]:port` or a bare IPv6 address. */
        fun parse(input: String): Address? {
            val text = input.trim()
            val match = Regex("""\[([^\]]+)](?::(\d{1,5}))?|([^:\[\]]+)(?::(\d{1,5}))?""").matchEntire(text)
            val host: String
            val port: String
            if (match != null) {
                host = match.groupValues[1].ifEmpty { match.groupValues[3] }
                port = match.groupValues[2].ifEmpty { match.groupValues[4] }
            } else {
                if (text.count { it == ':' } < 2) return null
                host = text
                port = ""
            }
            val number = if (port.isEmpty()) DEFAULT_PORT else port.toInt()
            return if (host.isBlank() || number !in 1..65535) null else Address(host, number)
        }
    }
}

class Peer(val certificate: ByteArray, val name: String, val address: Address) {
    fun save(context: Context) {
        prefs(context).edit().clear()
            .putString("certificate", Base64.encodeToString(certificate, Base64.NO_WRAP))
            .putString("name", name).putString("host", address.host).putInt("port", address.port).apply()
    }

    companion object {
        fun prefs(context: Context) = context.getSharedPreferences("peer", Context.MODE_PRIVATE)

        fun load(context: Context): Peer? = prefs(context).run {
            val certificate = getString("certificate", null) ?: return null
            Peer(
                Base64.decode(certificate, Base64.NO_WRAP), getString("name", "")!!,
                Address(getString("host", "")!!, getInt("port", DEFAULT_PORT)),
            )
        }

        fun forget(context: Context) = prefs(context).edit().clear().apply()
    }
}

/** One TLS connection; [seconds] caps its whole life so a trickling peer cannot hold it. null: file
 *  transfers, where only each read is limited. */
class Connection(private val pinned: ByteArray?, private val seconds: Long?) : Closeable {
    private val raw = Socket()
    private val watchdog = Timer(true)
    private lateinit var tls: SSLSocket
    lateinit var input: DataInputStream
        private set
    val output get() = tls.outputStream
    private var capabilities = emptySet<String>()

    fun requireFeature(feature: String) {
        if (feature !in capabilities) throw Protocol.Failure("version")
    }

    private var limit = Protocol.PRE_LIMIT
    lateinit var certificate: ByteArray
        private set
    var peerName = ""
        private set

    fun open(address: Address, intent: String): Connection {
        // Pairing and short operations have a hard end; a file may take as long as it takes.
        val cap = watchdog.schedule((seconds ?: 20) * 1000) { runCatching { raw.close() } }
        raw.connect(InetSocketAddress(address.host, address.port), 5000)
        raw.soTimeout = 10_000
        tls = Identity.context(pinned).socketFactory
            .createSocket(raw, address.host, address.port, true) as SSLSocket
        tls.enabledProtocols = tls.supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }.toTypedArray()
        tls.startHandshake()
        certificate = tls.session.peerCertificates[0].encoded
        input = DataInputStream(tls.inputStream)
        send(
            message("hello").put("protocol", Protocol.VERSION)
                .put("capabilities", JSONArray().put("clipboard").put("notification").put("file"))
                .put("name", Build.MODEL.take(64)).put("intent", intent)
        )
        val hello = expect("hello")
        if (hello.opt("protocol") != Protocol.VERSION) {
            send(message("error").put("code", "version"))
            throw Protocol.Failure("version")
        }
        val features = hello.optJSONArray("capabilities") ?: throw Protocol.Failure("bad_message")
        capabilities = (0 until features.length()).map {
            features.opt(it) as? String ?: throw Protocol.Failure("bad_message")
        }.toSet()
        peerName = Protocol.string(hello, "name").filterNot { it.isISOControl() }.take(64)
        if (intent == "session") limit = Protocol.LIMIT
        if (seconds == null) cap.cancel()
        return this
    }

    fun send(message: JSONObject) = Protocol.write(tls.outputStream, message)

    fun read(): JSONObject {
        val message = Protocol.read(input, limit)
        if (message.opt("type") == "error") {
            val code = message.opt("code") as? String
            throw Protocol.Failure(if (code in ERRORS) code!! else "bad_message")
        }
        return message
    }

    fun expect(type: String): JSONObject =
        read().also { if (it.opt("type") != type) throw Protocol.Failure("bad_message") }

    fun readTimeout(millis: Int) {
        raw.soTimeout = millis
    }

    override fun close() {
        watchdog.cancel()
        // Closing the raw socket also unblocks a read on another thread.
        runCatching { raw.close() }
    }

    companion object {
        private val ERRORS = setOf(
            "version", "unpaired", "not_pairing", "busy", "too_large", "bad_message", "rejected", "timeout",
        )

        fun message(type: String): JSONObject = JSONObject().put("type", type)
    }
}

/** Browses `_kolaylink._tcp`. Results are untrusted addresses only. */
class Discovery(context: Context, private val found: (String, Address) -> Unit) : Closeable {
    private val manager = context.getSystemService(NsdManager::class.java)
    private val queue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    private var closed = false

    private val listener = object : NsdManager.DiscoveryListener {
        override fun onServiceFound(info: NsdServiceInfo) {
            synchronized(queue) { if (queue.size < 16) queue.add(info) }
            next()
        }

        override fun onServiceLost(info: NsdServiceInfo) = Unit
        override fun onDiscoveryStarted(type: String) = Unit
        override fun onDiscoveryStopped(type: String) = Unit
        override fun onStartDiscoveryFailed(type: String, error: Int) = Unit
        override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
    }

    init {
        manager.discoverServices("_kolaylink._tcp", NsdManager.PROTOCOL_DNS_SD, listener)
    }

    /** The platform resolves one service at a time. */
    @Suppress("DEPRECATION")
    private fun next() {
        val info = synchronized(queue) {
            if (resolving || closed) return
            queue.removeFirstOrNull()?.also { resolving = true } ?: return
        }
        manager.resolveService(info, object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, error: Int) = done()
            override fun onServiceResolved(info: NsdServiceInfo) {
                val host = info.host?.hostAddress
                if (host != null && !closed) found(info.serviceName.take(64), Address(host, info.port))
                done()
            }

            private fun done() {
                synchronized(queue) { resolving = false }
                next()
            }
        })
    }

    override fun close() {
        synchronized(queue) {
            if (closed) return
            closed = true
        }
        runCatching { manager.stopServiceDiscovery(listener) }
    }
}

/** Paired operations. All block; call off the main thread. */
object Link {
    fun send(context: Context, text: String) {
        if (!Protocol.validText(text)) throw Protocol.Failure("too_large")
        session(context) { connection ->
            connection.requireFeature("clipboard")
            val id = UUID.randomUUID().toString()
            connection.send(Connection.message("clip").put("id", id).put("text", text))
            if (connection.expect("ack").opt("id") != id) throw Protocol.Failure("bad_message")
        }
    }

    /** Returns false when the computer has nothing waiting. [apply] runs before the ack. */
    fun pull(context: Context, apply: (String) -> Unit): Boolean = session(context) { connection ->
        connection.requireFeature("clipboard")
        connection.send(Connection.message("pull"))
        val reply = connection.read()
        when (reply.opt("type")) {
            "empty" -> false
            "clip" -> {
                val id = Protocol.string(reply, "id")
                val text = Protocol.string(reply, "text")
                if (id.length !in 1..64 || !Protocol.validText(text)) throw Protocol.Failure("bad_message")
                apply(text)
                connection.send(Connection.message("ack").put("id", id))
                true
            }
            else -> throw Protocol.Failure("bad_message")
        }
    }

    /** Always forgets the computer; returns false if the computer could not be told. */
    fun unpair(context: Context): Boolean {
        val told = runCatching {
            session(context) { it.send(Connection.message("unpair")); it.expect("ack") }
        }.isSuccess
        Peer.forget(context)
        return told
    }

    fun <T> session(context: Context, seconds: Long? = 20, block: (Connection) -> T): T {
        val peer = Peer.load(context) ?: throw Protocol.Failure("no_peer")
        return connect(context, peer, seconds).use {
            if (!peer.certificate.contentEquals(Peer.load(context)?.certificate)) throw Protocol.Failure("unpaired")
            block(it)
        }
    }

    /** Stored address first, then whatever mDNS offers; only the pinned certificate is accepted. */
    private fun connect(context: Context, peer: Peer, seconds: Long?): Connection {
        var untrusted = false
        fun attempt(address: Address): Connection? {
            val connection = Connection(peer.certificate, seconds)
            try {
                return connection.open(address, "session")
            } catch (e: Protocol.Failure) {
                connection.close()
                throw e
            } catch (e: IOException) {
                // A dropped handshake is also an SSLException; only a certificate refusal is "untrusted".
                if (generateSequence<Throwable>(e) { it.cause }.take(8).any { it is CertificateException }) {
                    untrusted = true
                }
                connection.close()
                return null
            }
        }
        attempt(peer.address)?.let { return it }
        val candidates = CopyOnWriteArrayList<Address>()
        Discovery(context) { _, address -> candidates.add(address) }.use { Thread.sleep(2500) }
        for (address in candidates.distinct().filter { it != peer.address }.take(4)) {
            attempt(address)?.let { return it }
        }
        throw Protocol.Failure(if (untrusted) "untrusted" else "unreachable")
    }
}

/** One pairing attempt. Callbacks arrive on the main thread; nothing is stored until both sides agree. */
class Pairing(
    private val context: Context,
    private val address: Address,
    private val onCode: (String) -> Unit,
    private val onDone: (String?) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val connection = Connection(null, 90)
    private val decided = CountDownLatch(1)
    @Volatile private var accepted = false
    @Volatile private var cancelled = false

    init {
        thread { run() }
    }

    private fun run() {
        val error = try {
            connection.open(address, "pair")
            val own = Protocol.sha(Identity.certificate().encoded)
            val other = Protocol.sha(connection.certificate)
            val nonce = ByteArray(32).also { SecureRandom().nextBytes(it) }
            connection.send(
                Connection.message("pair_commit").put("commit", Protocol.hex(Protocol.commit(own, other, nonce)))
            )
            val theirs = Protocol.unhex32(Protocol.string(connection.expect("pair_nonce"), "nonce"))
            connection.send(Connection.message("pair_reveal").put("nonce", Protocol.hex(nonce)))
            val code = Protocol.code(own, other, nonce, theirs)
            main.post { if (!cancelled) onCode(code) }
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60)
            connection.readTimeout(60_000)
            connection.expect("pair_confirm")
            if (!decided.await(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) {
                throw Protocol.Failure("timeout")
            }
            if (!accepted || cancelled) throw Protocol.Failure("cancelled")
            Peer(connection.certificate, connection.peerName, address).save(context)
            null
        } catch (e: Protocol.Failure) {
            e.code
        } catch (e: java.net.SocketTimeoutException) {
            "timeout"
        } catch (e: Exception) {
            "unreachable"
        }
        connection.close()
        main.post { if (!cancelled) onDone(error) }
    }

    /** The user says both screens show the same code. */
    fun confirm() {
        thread {
            runCatching { connection.send(Connection.message("pair_confirm")) }
                .onSuccess { accepted = true }
            decided.countDown()
        }
    }

    fun cancel() {
        cancelled = true
        thread {
            runCatching { connection.send(Connection.message("error").put("code", "rejected")) }
            connection.close()
            decided.countDown()
        }
    }
}
