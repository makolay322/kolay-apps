package io.github.makolay322.haber

import android.annotation.SuppressLint
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal class Vault(context: Context) {
    private val prefs = context.getSharedPreferences("account", Context.MODE_PRIVATE)
    val configured get() = prefs.contains("data")
    private val alias = "haber.reader.v1"
    private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setKeySize(256)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }

    @SuppressLint("UseKtx")
    fun store(account: Account?) {
        val editor = prefs.edit().clear()
        if (account != null) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secret())
            val bytes = cipher.iv + cipher.doFinal(account.json.toString().toByteArray())
            editor.putString("data", Base64.getEncoder().encodeToString(bytes))
        }
        check(editor.commit())
    }

    fun read(): Account {
        val data = Base64.getDecoder().decode(checkNotNull(prefs.getString("data", null)))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, data, 0, 12))
        return Account(JSONObject(String(cipher.doFinal(data, 12, data.size - 12), Charsets.UTF_8)))
    }
}

@Dao
internal abstract class Cache {
    @Query("SELECT * FROM Source ORDER BY rowid") abstract fun directory(): Flow<List<Source>>
    @Query("SELECT * FROM Article ORDER BY id DESC") abstract fun items(): Flow<List<Article>>
    @Query("SELECT * FROM Article WHERE dirtyRead OR dirtyStar") abstract suspend fun pending(): List<Article>
    @Query("SELECT id FROM Article") abstract suspend fun ids(): List<String>
    @Query("DELETE FROM Source") abstract suspend fun clearDirectory()
    @Query("DELETE FROM Article WHERE feed NOT IN (SELECT id FROM Source)") abstract suspend fun clean()
    @Insert abstract suspend fun insertDirectory(rows: List<Source>)
    @Upsert abstract suspend fun save(items: List<Article>)
    @Query("UPDATE Article SET starred=:value, dirtyStar=1 WHERE id=:id")
    abstract suspend fun star(id: String, value: Boolean)
    @Query("UPDATE Article SET read=:value, dirtyRead=1 WHERE id=:id")
    abstract suspend fun read(id: String, value: Boolean)
    @Query("UPDATE Article SET dirtyRead=0 WHERE id=:id AND read=:value")
    abstract suspend fun sentRead(id: String, value: Boolean)
    @Query("UPDATE Article SET dirtyStar=0 WHERE id=:id AND starred=:value")
    abstract suspend fun sentStar(id: String, value: Boolean)
    @Query("DELETE FROM Article WHERE id NOT IN (SELECT id FROM Article ORDER BY id DESC LIMIT 800) AND NOT starred AND NOT dirtyRead AND NOT dirtyStar AND id NOT IN (:page)")
    abstract suspend fun prune(page: List<String>)

    @Query("""UPDATE Article SET read=1 WHERE dirtyRead=0 AND id>=:lower AND
        (:scope=:all OR feed=:scope OR feed IN (SELECT id FROM Source WHERE folder=:scope))""")
    abstract suspend fun markMissingRead(scope: String, all: String, lower: String)
    @Query("""UPDATE Article SET starred=0 WHERE dirtyStar=0 AND id>=:lower AND
        (:scope=:all OR feed=:scope OR feed IN (SELECT id FROM Source WHERE folder=:scope))""")
    abstract suspend fun clearMissingStars(scope: String, all: String, lower: String)

    // FreshRSS returns fixed-width hex IDs, newest first. Only reconcile the
    // window returned by the server, leaving unread older pages and local edits intact.
    @Transaction
    open suspend fun accept(stream: Stream, response: Page, first: Boolean) {
        if (first) {
            val lower = if (response.next == null) "" else response.articles.lastOrNull()?.id
            if (lower != null) when (stream.mode) {
                Mode.Unread -> markMissingRead(stream.id, ALL, lower)
                Mode.Starred -> clearMissingStars(stream.id, ALL, lower)
                Mode.Everything -> Unit
            }
            prune(response.articles.map { it.id })
        }
        merge(response.articles)
    }

    @Transaction
    open suspend fun replace(rows: List<Source>) {
        clearDirectory()
        insertDirectory(rows)
        clean()
    }

    @Transaction
    open suspend fun merge(page: List<Article>) {
        val dirty = pending().associateBy { it.id }
        save(page.map { remote ->
            val local = dirty[remote.id] ?: return@map remote
            remote.copy(read = if (local.dirtyRead) local.read else remote.read,
                starred = if (local.dirtyStar) local.starred else remote.starred,
                dirtyRead = local.dirtyRead, dirtyStar = local.dirtyStar)
        })
    }
}

@Database(entities = [Article::class, Source::class], version = 1, exportSchema = false)
internal abstract class ReaderDatabase : RoomDatabase() {
    abstract fun cache(): Cache
}
