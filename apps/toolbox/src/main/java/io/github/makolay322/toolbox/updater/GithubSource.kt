package io.github.makolay322.toolbox.updater

import io.github.makolay322.core.update.UpdateVerifier
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Locale

/**
 * Updates for the Kolay family come straight from GitHub Releases instead of the web sources. The public catalog is
 * only used to discover which app has which manifest; the signing key is the one built into the app, never one read
 * from the network. Everything here is pure (no Android, no network) so it can be unit tested.
 */
object GithubSource {
    const val CATALOG_URL = "https://raw.githubusercontent.com/makolay322/makolay322/main/catalog.json"
    const val REPO_OWNER = "makolay322"
    const val REPO_NAME = "kolay-apps"
    const val MAX_CATALOG_BYTES = 256 shl 10
    const val MAX_MANIFEST_BYTES = 64 shl 10

    private val TRUSTED_HOSTS = setOf("github.com", "raw.githubusercontent.com", "objects.githubusercontent.com")
    private val MANIFEST_URL = Regex(
        "^https://github\\.com/$REPO_OWNER/$REPO_NAME/releases/download/([a-z0-9]+)-latest/manifest\\.json$",
    )
    private val KOLAY_PREFIX = Regex("^Kolay[\\s\\-–—]+", RegexOption.IGNORE_CASE)
    private val json = Json { ignoreUnknownKeys = true }

    /** One catalog row; the catalog's own `pubkey` field is deliberately not read. */
    data class CatalogApp(
        val id: String,
        val pkg: String,
        val versionName: String,
        val versionCode: Long,
        val manifestUrl: String,
        val name: String = "",
    ) {
        /** Release tag prefix (`qr`, `files`, ...) taken from the validated manifest URL. */
        val tagPrefix: String get() = manifestTag(manifestUrl) ?: ""

        /** Display name with any leading "Kolay"/"Kolay-" stripped. */
        val displayLabel: String get() = displayName(name.ifBlank { id })
    }

    /** Strips a leading "Kolay" or "Kolay-" prefix from an app display name. */
    fun displayName(raw: String): String {
        val trimmed = raw.trim()
        val stripped = KOLAY_PREFIX.replaceFirst(trimmed, "").trim()
        return stripped.ifEmpty { trimmed }
    }

    /** Packages that are always treated as Kolay apps, even before the catalog is read. */
    fun isKolayPackage(pkg: String): Boolean =
        pkg.startsWith("io.github.makolay322.") || pkg.startsWith("app.kolay.")

    fun trustedHost(host: String?): Boolean =
        host != null && host.lowercase(Locale.ROOT) in TRUSTED_HOSTS

    /** Tag prefix of a manifest URL, or null unless it is exactly this repository's `<tag>-latest/manifest.json`. */
    fun manifestTag(url: String?): String? = url?.let { MANIFEST_URL.matchEntire(it)?.groupValues?.get(1) }

    /** Allowed download address prefix for the app whose manifest is at [manifestUrl]. */
    fun downloadPrefix(manifestUrl: String): String? =
        manifestTag(manifestUrl)?.let { UpdateVerifier.allowedDownloadPrefix(REPO_OWNER, REPO_NAME, it) }

    /**
     * Parses `catalog.json` (schema 1). Rows with a missing package, a non-positive versionCode or a manifest URL that
     * is not this repository's are dropped. Throws [IllegalArgumentException] for anything that is not schema 1.
     */
    fun parseCatalog(raw: String): List<CatalogApp> {
        val root: JsonObject = try {
            json.parseToJsonElement(raw).jsonObject
        } catch (e: Exception) {
            throw IllegalArgumentException("Catalog is not valid JSON")
        }
        if (root["schema"]?.jsonPrimitive?.intOrNull != 1) throw IllegalArgumentException("Unsupported catalog schema")
        val apps: JsonArray = try { root["apps"]!!.jsonArray } catch (e: Exception) { throw IllegalArgumentException("Catalog has no apps") }
        val out = ArrayList<CatalogApp>()
        for (el in apps) {
            val o = el as? JsonObject ?: continue
            val pkg = o["package"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val url = o["manifestUrl"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val vc = o["versionCode"]?.jsonPrimitive?.longOrNull ?: 0L
            if (pkg.isEmpty() || vc <= 0L || manifestTag(url) == null) continue
            out += CatalogApp(
                id = o["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                pkg = pkg,
                versionName = o["versionName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                versionCode = vc,
                manifestUrl = url,
                name = o["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
            )
        }
        return out
    }

    fun find(catalog: List<CatalogApp>, pkg: String): CatalogApp? = catalog.firstOrNull { it.pkg == pkg }

    /** An update is offered only when the signed manifest's versionCode is higher than the installed one. */
    fun isNewer(manifestVersionCode: Long, installedVersionCode: Long): Boolean =
        UpdateVerifier.isUpdateNewer(manifestVersionCode, installedVersionCode)
}
