package io.github.makolay322.qr.domain

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri

data class ResolvedAppTarget(
    val appLabel: String?,
    val packageName: String?,
    val canOpenInApp: Boolean,
    val playStorePackage: String? = null,
)

/**
 * Resolves whether a scanned WebLink or AppLink can be handled by an installed non-browser app,
 * or offers Google Play Store fallback when the target package is not installed.
 * Always enforces Intent.CATEGORY_BROWSABLE and never uses un-sanitized components/selectors/flags.
 */
object AppLinkResolver {

    fun resolveWebLinkApp(context: Context, url: String): ResolvedAppTarget {
        val pm = context.packageManager
        val browserPkgs = browserPackages(pm)
        val uri = url.toUri()
        val intent = safeViewIntent(uri)
        val handlers = queryActivities(pm, intent)
        val nonBrowser = handlers.firstOrNull { info ->
            val pkg = info.activityInfo?.packageName
            pkg != null && pkg != context.packageName && pkg !in browserPkgs
        }
        return if (nonBrowser != null) {
            val pkg = nonBrowser.activityInfo.packageName
            val label = runCatching { nonBrowser.loadLabel(pm).toString() }.getOrNull()
            ResolvedAppTarget(appLabel = label, packageName = pkg, canOpenInApp = true)
        } else {
            ResolvedAppTarget(appLabel = null, packageName = null, canOpenInApp = false)
        }
    }

    fun resolveAppLink(context: Context, link: QrContent.AppLink): ResolvedAppTarget {
        val pm = context.packageManager
        if (link.isPlayStoreLink && link.packageName != null) {
            return ResolvedAppTarget(
                appLabel = null,
                packageName = null,
                canOpenInApp = false,
                playStorePackage = link.packageName,
            )
        }
        val uri = link.destinationUri.toUri()
        val intent = safeViewIntent(uri).apply {
            if (link.packageName != null) setPackage(link.packageName)
        }
        val resolved = resolveActivity(pm, intent)
        if (resolved != null && resolved.activityInfo?.packageName != context.packageName) {
            val pkg = resolved.activityInfo.packageName
            val label = runCatching { resolved.loadLabel(pm).toString() }.getOrNull()
            return ResolvedAppTarget(
                appLabel = label,
                packageName = pkg,
                canOpenInApp = true,
                playStorePackage = link.packageName,
            )
        }
        return ResolvedAppTarget(
            appLabel = null,
            packageName = link.packageName,
            canOpenInApp = false,
            playStorePackage = link.packageName,
        )
    }

    fun openInApp(context: Context, uriString: String, targetPackage: String? = null): Boolean {
        val intent = safeViewIntent(uriString.toUri()).apply {
            if (targetPackage != null) setPackage(targetPackage)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && targetPackage == null) {
                addFlags(Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
            }
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    fun openInBrowser(context: Context, url: String): Boolean {
        val intent = safeViewIntent(url.toUri()).apply {
            // Resolve as a plain web page so a verified app link does not reopen the app.
            selector = safeViewIntent(Uri.fromParts("http", "", null))
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun openPlayStore(context: Context, packageName: String): Boolean {
        val market = safeViewIntent("market://details?id=$packageName".toUri())
        return try {
            context.startActivity(market)
            true
        } catch (_: ActivityNotFoundException) {
            openInBrowser(context, "https://play.google.com/store/apps/details?id=$packageName")
        }
    }

    fun safeViewIntent(uri: Uri): Intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        component = null
        selector = null
        flags = 0
    }

    private fun browserPackages(pm: PackageManager): Set<String> {
        val probe = safeViewIntent("https://example.com".toUri())
        return queryActivities(pm, probe)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()
    }

    @Suppress("DEPRECATION")
    private fun queryActivities(pm: PackageManager, intent: Intent) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }

    @Suppress("DEPRECATION")
    private fun resolveActivity(pm: PackageManager, intent: Intent) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
}
