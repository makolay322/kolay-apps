package io.github.makolay322.haber

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity
internal data class Source(
    @PrimaryKey val url: String,
    val name: String,
    val category: String,
    val enabled: Boolean = true,
    val checked: Long = 0,
    val failed: Boolean = false,
    val etag: String? = null,
    val modified: String? = null,
)

internal fun searchable(text: String) = text.lowercase().replace("i\u0307", "i").replace('ı', 'i')

@Entity(indices = [Index("canonical", unique = true)])
internal data class Story(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val canonical: String,
    val link: String,
    val title: String,
    val excerpt: String,
    val published: Long,
    val seen: Boolean = false,
    val saved: Boolean = false,
    val keywords: String = searchable("$title $excerpt"),
)

@Entity(primaryKeys = ["source", "identity"], indices = [Index("story")])
internal data class Origin(val source: String, val identity: String, val story: Long)

@Entity
internal data class Summary(@PrimaryKey val digest: String, val text: String)

internal data class PublicArticle(val title: String, val excerpt: String)

internal data class Headline(
    val id: Long,
    val title: String,
    val published: Long,
    val seen: Boolean,
    val saved: Boolean,
    val publisher: String,
)

@Dao
internal abstract class NewsDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun seed(sources: List<Source>)

    @Query("SELECT * FROM Source ORDER BY rowid")
    abstract fun sources(): Flow<List<Source>>

    @Query("SELECT * FROM Source WHERE enabled = 1")
    abstract suspend fun enabled(): List<Source>

    @Query("UPDATE Source SET enabled = :enabled WHERE url = :url")
    abstract suspend fun select(url: String, enabled: Boolean)

    @Query("""
        SELECT s.id, s.title, s.published, s.seen, s.saved, MIN(f.name) AS publisher
        FROM Story s JOIN Origin o ON o.story = s.id JOIN Source f ON f.url = o.source
        WHERE (CASE WHEN :favorites THEN s.saved ELSE f.enabled END)
          AND (:category = '' OR f.category = :category)
          AND (NOT :unread OR NOT s.seen)
          AND (:query = '' OR instr(s.keywords, :query) OR instr(lower(f.name), :query))
        GROUP BY s.id ORDER BY s.published DESC, s.id DESC
    """)
    abstract fun headlines(favorites: Boolean, category: String, unread: Boolean, query: String): Flow<List<Headline>>

    @Query("SELECT * FROM Story WHERE id = :id")
    abstract fun story(id: Long): Flow<Story?>

    @Query("SELECT title, excerpt FROM Story WHERE id = :id")
    abstract suspend fun publicArticle(id: Long): PublicArticle?

    @Query("UPDATE Story SET saved = NOT saved WHERE id = :id")
    abstract suspend fun favorite(id: Long)

    @Query("UPDATE Story SET seen = :seen WHERE id = :id")
    abstract suspend fun read(id: Long, seen: Boolean)

    @Query("SELECT text FROM Summary WHERE digest = :digest")
    abstract suspend fun summary(digest: String): String?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun store(summary: Summary)

    @Query("UPDATE Source SET checked = :time, failed = 1 WHERE url = :url")
    abstract suspend fun failed(url: String, time: Long)

    @Query("UPDATE Source SET checked = :time, failed = 0, etag = :etag, modified = :modified WHERE url = :url")
    protected abstract suspend fun success(url: String, time: Long, etag: String?, modified: String?)

    @Query("SELECT story FROM Origin WHERE source = :source AND identity = :identity")
    protected abstract suspend fun byIdentity(source: String, identity: String): Long?

    @Query("SELECT id FROM Story WHERE canonical = :canonical")
    protected abstract suspend fun byLink(canonical: String): Long?

    @Insert
    protected abstract suspend fun insert(story: Story): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun attach(origin: Origin)

    @Query("""
        DELETE FROM Origin WHERE source = :source AND story IN (
            SELECT DISTINCT s.id FROM Story s JOIN Origin o ON o.story = s.id
            WHERE o.source = :source AND NOT s.saved ORDER BY s.published DESC, s.id DESC LIMIT -1 OFFSET 150
        )
    """)
    protected abstract suspend fun trim(source: String)

    @Query("DELETE FROM Story WHERE NOT saved AND NOT EXISTS (SELECT 1 FROM Origin WHERE story = Story.id)")
    abstract suspend fun prune()

    // Validators and articles are committed together. A 304 has no entries.
    @Transaction
    open suspend fun accept(source: Source, batch: Batch, now: Long): Int {
        var added = 0
        for (entry in batch.entries.asReversed()) {
            val identity = entry.guid?.let { "id:$it" } ?: "link:" + entry.canonical
            if (byIdentity(source.url, identity) != null) continue
            val id = byLink(entry.canonical) ?: insert(
                Story(
                    canonical = entry.canonical, link = entry.link,
                    title = entry.title, excerpt = entry.excerpt,
                    published = entry.published?.coerceAtMost(now) ?: now,
                )
            ).also { added++ }
            attach(Origin(source.url, identity, id))
        }
        if (batch.entries.isNotEmpty()) trim(source.url)
        success(source.url, now, batch.etag, batch.modified)
        return added
    }
}

@Database(entities = [Source::class, Story::class, Origin::class, Summary::class], version = 1, exportSchema = false)
internal abstract class NewsDatabase : RoomDatabase() {
    abstract fun news(): NewsDao
}
