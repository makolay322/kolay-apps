package io.github.makolay322.haber

import androidx.room.Entity
import androidx.room.PrimaryKey
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.IOException

internal const val LABEL = "user/-/label/"
internal const val STATE = "user/-/state/com.google/"
internal const val READ = STATE + "read"
internal const val STAR = STATE + "starred"
internal const val ALL = STATE + "reading-list"
internal enum class Mode { Unread, Everything, Starred }
internal data class Stream(val id: String = ALL, val mode: Mode = Mode.Unread)

@Entity
internal data class Source(@PrimaryKey val id: String, val name: String, val folder: String = "") {
    @get:androidx.room.Ignore val category get() = id.startsWith(LABEL)
}

@Entity
internal data class Article(
    @PrimaryKey val id: String,
    val feed: String,
    val source: String,
    val title: String,
    val published: Long,
    val link: String,
    val image: String?,
    val text: String,
    val read: Boolean,
    val starred: Boolean,
    val dirtyRead: Boolean = false,
    val dirtyStar: Boolean = false,
)

internal data class Page(val articles: List<Article>, val next: String?)
internal fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

internal fun sources(tags: JSONObject, feeds: JSONObject): List<Source> {
    val folders = tags.getJSONArray("tags").objects().filter { it.optString("type") == "folder" }
        .map { it.getString("id") }.filter { it.startsWith(LABEL) }.map { Source(it, it.removePrefix(LABEL)) }
    return folders + feeds.getJSONArray("subscriptions").objects().map {
        Source(it.getString("id"), it.getString("title"),
            it.optJSONArray("categories")?.optJSONObject(0)?.optString("id").orEmpty())
    }
}

internal fun safeLink(raw: String?, https: Boolean = false): String? =
    raw?.toHttpUrlOrNull()?.takeIf {
        (!https || it.isHttps) && it.username.isEmpty() && it.password.isEmpty()
    }?.toString()

internal fun page(json: JSONObject): Page {
    val articles = json.getJSONArray("items").objects().map { item ->
        val origin = item.getJSONObject("origin")
        val tags = item.getJSONArray("categories")
        val states = (0 until tags.length()).map { tags.getString(it) }
        fun link(field: String) = safeLink(item.optJSONArray(field)?.optJSONObject(0)?.optString("href"))
        val url = link("canonical") ?: link("alternate").orEmpty()
        val html = (item.optJSONObject("content") ?: item.optJSONObject("summary"))?.optString("content").orEmpty()
        val document = Jsoup.parseBodyFragment(html.take(400_000), url)
        val picture = item.optJSONArray("enclosure")?.objects()?.firstOrNull {
            it.optString("type").startsWith("image/")
        }?.optString("href")
        val image = safeLink(picture, true) ?: safeLink(document.selectFirst("img[src]")?.absUrl("src"), true)
        document.select("br").after("\n")
        document.select("p,li,h1,h2,h3,blockquote").after("\n\n")
        Article(item.getString("id"), origin.getString("streamId"), origin.optString("title"),
            Parser.unescapeEntities(item.optString("title"), false).take(1000),
            item.optLong("published") * 1000, url, image,
            document.body().wholeText().trim().replace(Regex("\\n{3,}"), "\n\n").take(100_000),
            READ in states, STAR in states)
    }
    return Page(articles, json.optString("continuation").takeIf { it.isNotBlank() && it != "null" })
}

internal data class Edit(val method: String, val fields: Map<String, String>)

internal fun subscription(action: String, id: String, title: String = "", category: String = "") =
    Edit("subscription/edit", buildMap {
        put("ac", action)
        put("s", id)
        if (title.isNotBlank()) put("t", title.trim())
        if (category.isNotEmpty()) put("a", category)
    })

internal fun categoryEdit(old: String?, name: String?): Edit = when {
    // FreshRSS creates 'a' before processing subscriptions. A numeric subscribe
    // target is explicitly skipped, so no feed is added or moved.
    old == null -> subscription("subscribe", "feed/0", category = LABEL + requireNotNull(name))
    name == null -> Edit("disable-tag", mapOf("s" to old))
    else -> Edit("rename-tag", mapOf("s" to old, "dest" to LABEL + name))
}

private fun form(fields: Map<String, String>) = FormBody.Builder().apply {
    fields.forEach { (k, v) -> add(k, v) }
}.build()

internal class ReaderApi(private val connection: Connection, private val account: Account) {
    private var selected: HttpUrl? = null
    private var auth: String? = null
    private var token: String? = null

    private fun route(): HttpUrl = choose(account.urls.dropWhile { selected != null && it != selected }) {
        val pinned = connection.pin(it)
        connection.prove(pinned, account.port, "rss") { account.key }
        val root = pinned.newBuilder().addPathSegments("api/greader.php/").build()
        if (selected != it) {
            val reply = connection.send(root.resolve("accounts/ClientLogin")!!,
                form(mapOf("Email" to account.user, "Passwd" to account.password)))
            auth = reply.lineSequence().firstOrNull { line -> line.startsWith("Auth=") }
                ?.drop(5)?.trim()?.takeIf(String::isNotEmpty) ?: throw IOException()
            selected = it
            connection.prove(pinned, account.port, "rss") { account.key }
        }
        root.resolve("reader/api/0/")!!
    }

    private fun get(path: String, params: Map<String, String> = emptyMap()): JSONObject {
        val url = route().resolve(path)!!.newBuilder().addQueryParameter("output", "json")
        params.forEach { (k, v) -> url.addQueryParameter(k, v) }
        return JSONObject(connection.send(url.build(), auth = auth))
    }

    fun directory() = sources(get("tag/list"), get("subscription/list"))

    fun load(stream: Stream, next: String?): Page = page(get("stream/contents", buildMap {
        put("s", stream.id)
        put("n", "40")
        if (stream.mode == Mode.Unread) put("xt", READ)
        if (stream.mode == Mode.Starred) put("it", STAR)
        if (next != null) put("c", next)
    }))

    fun edit(edit: Edit) {
        if (token == null) token = connection.send(route().resolve("token")!!, auth = auth).trim()
        val uri = route().resolve(edit.method)!!
        val result = connection.send(uri, form(edit.fields + ("T" to checkNotNull(token))), auth)
        if (result.trim() != "OK") throw IOException()
    }

    fun mark(item: Article, state: String, enabled: Boolean) {
        edit(Edit("edit-tag", mapOf("i" to item.id, (if (enabled) "a" else "r") to state)))
    }
}
