package app.kolay.fit.data

import android.content.Context
import app.kolay.fit.model.AppLanguage
import app.kolay.fit.model.AppState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object StateStorage {
    private const val FILE_NAME = "kolay_fit_state.json"
    private const val BAK_NAME = "kolay_fit_state.json.bak"
    private const val TMP_NAME = "kolay_fit_state.json.tmp"

    private val lock = Any()

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun load(context: Context): AppState {
        synchronized(lock) {
            val mainFile = File(context.filesDir, FILE_NAME)
            val bakFile = File(context.filesDir, BAK_NAME)
            return decodeFile(mainFile) ?: decodeFile(bakFile) ?: AppState(
                language = AppLanguage.forDevice(context.resources.configuration.locales[0]),
            )
        }
    }

    fun save(context: Context, state: AppState) {
        synchronized(lock) {
            val dir = context.filesDir
            if (!dir.exists()) dir.mkdirs()

            val mainFile = File(dir, FILE_NAME)
            val bakFile = File(dir, BAK_NAME)
            val tmpFile = File(dir, TMP_NAME)

            val encoded = json.encodeToString(state)
            tmpFile.writeText(encoded, Charsets.UTF_8)

            if (mainFile.exists()) {
                runCatching { mainFile.copyTo(bakFile, overwrite = true) }
            }
            if (!tmpFile.renameTo(mainFile)) {
                mainFile.writeText(encoded, Charsets.UTF_8)
                tmpFile.delete()
            }
        }
    }

    private fun decodeFile(file: File): AppState? {
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) null else json.decodeFromString<AppState>(raw)
        }.getOrNull()
    }
}
