package io.github.makolay322.haber

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    val image: String? = null,
    val keywords: String = searchable("$title $excerpt"),
)

@Entity(primaryKeys = ["source", "identity"], indices = [Index("story")])
internal data class Origin(val source: String, val identity: String, val story: Long)

@Entity
internal data class Summary(@PrimaryKey val digest: String, val text: String)

internal data class Coverage(val name: String, val link: String)

internal data class Headline(
    val id: Long,
    val title: String,
    val published: Long,
    val seen: Boolean,
    val saved: Boolean,
    val publishers: String,
    val category: String,
    val image: String?,
    val excerptLength: Int,
    val link: String,
)

internal val catalogRedirects = mapOf(
    "https://www.yenicaggazetesi.com/rss" to "https://www.yenicaggazetesi.com/export/rss",
    "https://bilimvegelecek.com.tr/index.php/feed/" to "https://bilimvegelecek.com.tr/index.php/feed",
    "https://www.sabah.com.tr/rss/kultur_sanat.xml" to "https://www.sabah.com.tr/rss/kultur-sanat.xml",
    "https://www.sanattanyansimalar.com/rss.xml" to "https://www.sanattanyansimalar.com/rss",
)

@Dao
internal abstract class NewsDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun seed(sources: List<Source>)

    @Query("SELECT * FROM Source")
    protected abstract suspend fun current(): List<Source>

    @Query("UPDATE Source SET name = :name, category = :category WHERE url = :url")
    protected abstract suspend fun rename(url: String, name: String, category: String)

    @Query("""
        UPDATE Source SET url = :target, checked = 0, failed = 0, etag = NULL, modified = NULL
        WHERE url = :old
    """)
    protected abstract suspend fun redirect(old: String, target: String)

    @Query("UPDATE Origin SET source = :target WHERE source = :old")
    protected abstract suspend fun redirectOrigins(old: String, target: String)

    // New catalog entries require opt-in on existing installations.
    @Transaction
    open suspend fun syncCatalog(catalog: List<Source>) {
        val existing = current().associateBy { it.url }.toMutableMap()
        for ((old, target) in catalogRedirects) {
            if (target in existing || catalog.none { it.url == target }) continue
            val source = existing.remove(old) ?: continue
            redirect(old, target)
            redirectOrigins(old, target)
            existing[target] = source
        }
        val added = mutableListOf<Source>()
        for (feed in catalog) {
            val old = existing[feed.url]
            if (old == null) added += feed.copy(enabled = existing.isEmpty() && feed.enabled)
            else if (old.name != feed.name || old.category != feed.category) {
                rename(feed.url, feed.name, feed.category)
            }
        }
        if (added.isNotEmpty()) seed(added)
    }

    @Query("SELECT * FROM Source ORDER BY rowid")
    abstract fun sources(): Flow<List<Source>>

    @Query("SELECT * FROM Source WHERE enabled = 1")
    abstract suspend fun enabled(): List<Source>

    @Query("SELECT EXISTS(SELECT 1 FROM Source WHERE url = :url AND enabled)")
    abstract suspend fun isEnabled(url: String): Boolean

    @Query("UPDATE Source SET enabled = :enabled WHERE url = :url")
    abstract suspend fun select(url: String, enabled: Boolean)

    @Query("UPDATE Source SET enabled = :enabled WHERE category = :category")
    abstract suspend fun selectGroup(category: String, enabled: Boolean)

    @Query("""
        SELECT s.id, s.title, s.published, s.seen, s.saved, s.link, s.image,
               length(s.excerpt) AS excerptLength, GROUP_CONCAT(DISTINCT f.name) AS publishers,
               MIN(f.category) AS category
        FROM Story s JOIN Origin o ON o.story = s.id JOIN Source f ON f.url = o.source
        WHERE (CASE WHEN :favorites THEN s.saved ELSE f.enabled END)
          AND (:category = '' OR f.category = :category)
          AND (NOT :unread OR NOT s.seen)
          AND (:query = '' OR instr(s.keywords, :query) OR instr(lower(replace(replace(replace(replace(replace(replace(replace(f.name,
              'İ', 'i'), 'ı', 'i'), 'Ç', 'ç'), 'Ğ', 'ğ'), 'Ö', 'ö'), 'Ş', 'ş'), 'Ü', 'ü')), :query))
        GROUP BY s.id ORDER BY s.published DESC, s.id DESC
    """)
    abstract fun headlines(favorites: Boolean, category: String, unread: Boolean, query: String): Flow<List<Headline>>

    @Query("SELECT * FROM Story WHERE id = :id")
    abstract fun story(id: Long): Flow<Story?>

    @Query("""
        SELECT DISTINCT f.name, s.link FROM Story s
        JOIN Origin o ON o.story = s.id JOIN Source f ON f.url = o.source
        WHERE s.id IN (:ids) AND (:saved OR f.enabled) ORDER BY f.name
    """)
    abstract fun coverage(ids: List<Long>, saved: Boolean): Flow<List<Coverage>>

    @Query("SELECT title FROM Story WHERE id = :id")
    abstract suspend fun publicTitle(id: Long): String?

    @Query("UPDATE Story SET saved = NOT saved WHERE id = :id")
    abstract suspend fun favorite(id: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM Story WHERE id IN (:ids) AND saved)")
    abstract fun anySaved(ids: List<Long>): Flow<Boolean>

    @Query("UPDATE Story SET saved = 0 WHERE saved AND id IN (:ids)")
    protected abstract suspend fun unsave(ids: List<Long>): Int

    // A grouped headline is pinned if any member is: unpin them all, else pin the first (shown) one.
    @Transaction
    open suspend fun toggleSaved(ids: List<Long>) {
        if (ids.isEmpty()) return
        if (unsave(ids.take(900)) == 0) favorite(ids.first())
    }

    @Query("UPDATE Story SET seen = :seen WHERE id = :id")
    abstract suspend fun read(id: Long, seen: Boolean)

    @Query("UPDATE Story SET seen = :seen WHERE id IN (:ids)")
    abstract suspend fun readGroup(ids: List<Long>, seen: Boolean)

    @Query("UPDATE Story SET image = :image WHERE id = :id AND image IS NULL")
    protected abstract suspend fun addImage(id: Long, image: String)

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
            val previous = byIdentity(source.url, identity)
            val known = previous ?: byLink(entry.canonical)
            if (known != null && entry.image != null) addImage(known, entry.image)
            if (previous != null) continue
            val id = known ?: insert(
                Story(
                    canonical = entry.canonical, link = entry.link,
                    title = entry.title, excerpt = entry.excerpt, image = entry.image,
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

@Database(entities = [Source::class, Story::class, Origin::class, Summary::class], version = 2, exportSchema = false)
internal abstract class NewsDatabase : RoomDatabase() {
    abstract fun news(): NewsDao

    companion object {
        val FROM_1 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Story ADD COLUMN image TEXT")
            }
        }
    }
}
