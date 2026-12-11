package io.github.makolay322.core.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.net.URLEncoder

/**
 * "Report a bug": opens a web form in the browser with app and device facts prefilled.
 * Nothing is sent until the user submits the form; no logs or user content are included.
 */
internal object BugReport {
    private const val FORM =
        "https://docs.google.com/forms/d/e/1FAIpQLSdRxlX8UUYMo-u4RJxFWC7kPireMqiR7kQLdM2uquviR58YZw/viewform"
    private const val FIELD_APP = "entry.1445376830"
    private const val FIELD_INFO = "entry.519069592"

    fun url(app: String, info: String): String =
        "$FORM?usp=pp_url&$FIELD_APP=${encode(app)}&$FIELD_INFO=${encode(info)}"

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")

    /** Returns false when no browser could open the form. */
    @Suppress("DEPRECATION")
    fun open(context: Context): Boolean = runCatching {
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode else pi.versionCode.toLong()
        val label = context.applicationInfo.loadLabel(context.packageManager)
        val info = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}); " +
            "${Build.MANUFACTURER} ${Build.MODEL}; ${context.resources.configuration.locales[0].toLanguageTag()}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url("$label ${pi.versionName} ($code)", info)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }.isSuccess
}
