package io.github.makolay322.link

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService
import android.widget.Toast
import java.util.concurrent.FutureTask
import kotlin.concurrent.thread

/** The user-triggered transfers, shared by the screen, the tiles and the share sheet. */
object Transfers {
    private val main = Handler(Looper.getMainLooper())

    /** Needs window focus, or Android returns nothing. */
    fun clipboardText(context: Context): String? = context.getSystemService(ClipboardManager::class.java)
        .primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()

    fun send(context: Context, text: String?, done: () -> Unit) = run(context, done) {
        if (text.isNullOrEmpty()) {
            context.getString(R.string.nothing_to_send)
        } else {
            Link.send(context, text)
            context.getString(R.string.sent, text.length)
        }
    }

    fun pull(context: Context, done: () -> Unit) = run(context, done) {
        var length = 0
        val received = Link.pull(context) { text ->
            // The clipboard and the clearing service belong to the main thread.
            val task = FutureTask { ClearService.receive(context, text) }
            main.post(task)
            task.get()
            length = text.length
        }
        if (received) context.getString(R.string.received, length) else context.getString(R.string.nothing_waiting)
    }

    fun file(context: Context, uri: android.net.Uri, done: () -> Unit) = run(context, done) {
        Files.send(context, uri)
        context.getString(R.string.file_sent)
    }

    fun receiveFile(context: Context) = run(context, {}) {
        context.getString(if (Files.pull(context)) R.string.saved else R.string.no_file)
    }

    fun unpair(context: Context, done: () -> Unit) = run(context, done) {
        context.getString(if (Link.unpair(context)) R.string.unpaired else R.string.unpaired_locally)
    }

    private fun run(context: Context, done: () -> Unit, work: () -> String) {
        val app = context.applicationContext
        thread {
            // Only status text leaves this block; exceptions may carry content and are not logged.
            val result = try {
                work()
            } catch (e: Protocol.Failure) {
                app.getString(message(e.code))
            } catch (e: Exception) {
                app.getString(R.string.error_generic)
            }
            main.post {
                MainActivity.record(app, result)
                Toast.makeText(app, result, Toast.LENGTH_SHORT).show()
                done()
            }
        }
    }

    fun message(code: String) = when (code) {
        "no_peer" -> R.string.error_no_peer
        "unreachable" -> R.string.error_unreachable
        "untrusted" -> R.string.error_untrusted
        "unpaired" -> R.string.error_unpaired
        "not_pairing" -> R.string.error_not_pairing
        "busy" -> R.string.error_busy
        "version" -> R.string.error_version
        "too_large" -> R.string.error_too_large
        "rejected" -> R.string.error_rejected
        "cancelled" -> R.string.error_cancelled
        "timeout" -> R.string.error_timeout
        else -> R.string.error_generic
    }
}

/** Invisible activity behind the tiles: Android gives the clipboard only to a focused window. */
class ReadActivity : Activity() {
    private var started = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.decorView.postDelayed({
            if (!started && !isFinishing && !isDestroyed) {
                MainActivity.record(this, getString(R.string.no_focus))
                finish()
            }
        }, 3000)
    }

    override fun onWindowFocusChanged(focused: Boolean) {
        super.onWindowFocusChanged(focused)
        if (!focused || started || isFinishing) return
        started = true
        if (intent.action == PULL) Transfers.pull(this, ::finish)
        else Transfers.send(this, Transfers.clipboardText(this), ::finish)
    }

    companion object {
        const val PULL = "io.github.makolay322.link.PULL"
    }
}

class ShareActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (intent.action != Intent.ACTION_SEND || state != null) return finish()
        if (intent.hasExtra(Intent.EXTRA_STREAM)) {
            @Suppress("DEPRECATION")
            val uri = runCatching { intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM) }.getOrNull()
            if (uri == null) return finish()
            Transfers.file(this, uri, ::finish)
            return
        }
        val text = if (intent.type == "text/plain") {
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        } else null
        Transfers.send(this, text, ::finish)
    }
}

abstract class ActionTile(private val action: String?) : TileService() {
    override fun onClick() {
        if (isLocked) unlockAndRun(::open) else open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun open() {
        val intent = Intent(this, ReadActivity::class.java).setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            )
        } else {
            startActivityAndCollapse(intent)
        }
    }
}

class SendTile : ActionTile(null)

class PullTile : ActionTile(ReadActivity.PULL)
