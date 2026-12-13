package io.github.makolay322.hub

import io.github.makolay322.core.update.UpdateVerifier
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

const val CATALOG_URL = "https://raw.githubusercontent.com/makolay322/makolay322/main/catalog.json"
const val CATALOG_SCHEMA = 1
const val ICON_URL_PREFIX = "https://raw.githubusercontent.com/"

@Serializable
data class CatalogApp(
    val id: String,
    val name: String,
    @SerialName("package") val packageName: String,
    /** `owner/repo` that hosts the releases. */
    val repo: String,
    val description: String = "",
    val versionName: String,
    val versionCode: Long,
    val manifestUrl: String,
    /** Pinned ECDSA P-256 public key (X.509 DER, base64) for this app's release signatures. */
    val pubkey: String,
    val minSdk: Int = 1,
    /** Optional 512 px PNG icon URL (added to the catalog later; older catalogs and Hubs ignore it). */
    val icon: String = "",
) {
    val repoBase: String get() = "https://github.com/$repo"

    /** The icon URL if it is a plausible raw.githubusercontent.com HTTPS URL, else null. */
    val iconUrl: String? get() = icon.takeIf { it.length <= 300 && it.startsWith(ICON_URL_PREFIX) }
}

@Serializable
data class CatalogFile(
    val schema: Int,
    val apps: List<CatalogApp> = emptyList(),
)

data class ParsedCatalog(val apps: List<CatalogApp>, val skipped: Int)

enum class AppStatus { NOT_INSTALLED, UP_TO_DATE, UPDATE_AVAILABLE }

object Catalog {
    private val json = Json { ignoreUnknownKeys = true }
    private val PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
    private val REPO = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]*/[A-Za-z0-9_.-]+$")
    private val ID = Regex("^[a-z0-9][a-z0-9-]*$")

    /** Throws on malformed JSON or unsupported schema; drops individual entries that fail validation. */
    fun parse(raw: String): ParsedCatalog {
        val file = json.decodeFromString<CatalogFile>(raw)
        if (file.schema != CATALOG_SCHEMA) throw IllegalArgumentException("Unsupported catalog schema ${file.schema}")
        val valid = file.apps.filter(::isValid).distinctBy { it.packageName }
        return ParsedCatalog(valid, file.apps.size - valid.size)
    }

    fun isValid(a: CatalogApp): Boolean =
        ID.matches(a.id) &&
            a.name.isNotBlank() &&
            PACKAGE.matches(a.packageName) &&
            REPO.matches(a.repo) &&
            a.versionCode > 0 &&
            a.versionName.isNotBlank() &&
            a.manifestUrl.startsWith("https://github.com/${a.repo}/releases/") &&
            keyLooksValid(a.pubkey)

    private val P256_PREFIX = UpdateVerifier.decodeBase64("MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE")

    private fun keyLooksValid(b64: String): Boolean = try {
        val der = UpdateVerifier.decodeBase64(b64)
        // X.509 id-ecPublicKey + prime256v1, followed by an uncompressed EC point.
        der.size == 91 && der.copyOfRange(0, P256_PREFIX.size).contentEquals(P256_PREFIX)
    } catch (_: IllegalArgumentException) {
        false
    }

    fun status(installedVersionCode: Long?, latestVersionCode: Long): AppStatus = when {
        installedVersionCode == null -> AppStatus.NOT_INSTALLED
        UpdateVerifier.isUpdateNewer(latestVersionCode, installedVersionCode) -> AppStatus.UPDATE_AVAILABLE
        else -> AppStatus.UP_TO_DATE
    }
}

object AutoUpdatePolicy {
    const val INTERVAL_MS = 24L * 60 * 60 * 1000

    fun due(now: Long, lastCheck: Long): Boolean =
        lastCheck <= 0L || now < lastCheck || now - lastCheck >= INTERVAL_MS

    fun updates(apps: List<CatalogApp>, self: String, sdk: Int, installed: (String) -> Long?) =
        apps.filter { it.minSdk <= sdk && Catalog.status(installed(it.packageName), it.versionCode) == AppStatus.UPDATE_AVAILABLE }
            .sortedWith(compareBy<CatalogApp> { it.packageName == self }.thenBy { it.packageName })

    fun versions(apps: List<CatalogApp>) = apps.map { "${it.packageName}:${it.versionCode}" }.sorted().joinToString(",")
}
