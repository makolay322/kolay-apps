package io.github.makolay322.hub

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InstallQueueTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun app(id: String, code: Long) = CatalogApp(
        id = id, name = "Kolay $id", packageName = "io.github.makolay322.$id", repo = "makolay322/kolay-apps",
        versionName = "2026.12.$code", versionCode = code,
        manifestUrl = "https://github.com/makolay322/kolay-apps/releases/download/$id-latest/manifest.json",
        pubkey = "x",
    )

    private fun persisted(items: List<CatalogApp>, session: Int? = null): InstallQueue {
        val edit = context.getSharedPreferences("kolay_upd", 0).edit().clear()
            .putString("items", Json.encodeToString(items))
        session?.let { edit.putInt("session", it) }
        edit.commit()
        return InstallQueue(context)
    }

    @Test
    fun removedAppsLeaveTheQueueAndOthersTakeTheCurrentEntry() {
        val queue = persisted(listOf(app("fit", 3), app("qr", 2)))
        queue.sync(listOf(app("qr", 4), app("scan", 1)))
        assertEquals(listOf(app("qr", 4)), queue.queued)
        assertEquals("io.github.makolay322.qr", queue.state.value.current)
        // Survives a process restart.
        assertEquals(listOf(app("qr", 4)), InstallQueue(context).queued)
    }

    @Test
    fun emptiedQueueIsIdle() {
        val queue = persisted(listOf(app("fit", 3)))
        queue.sync(listOf(app("qr", 2)))
        assertEquals(emptyList<CatalogApp>(), queue.queued)
        assertEquals(null, queue.state.value.current)
    }

    @Test
    fun committedItemIsNotTouched() {
        val queue = persisted(listOf(app("fit", 3), app("haber", 2)), session = 7)
        queue.sync(listOf(app("qr", 2)))
        assertEquals(listOf(app("fit", 3)), queue.queued)
        assertEquals("io.github.makolay322.fit", queue.state.value.current)
    }
}
