package io.github.makolay322.core.update

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Custom themed confirmation dialog matching the active Kolay 2-theme palette
 * (System light/dark or Takımyıldız). Avoids stock AlertDialog.
 */
internal object UpdateDialogs {
    private data class DialogColors(
        val dark: Boolean,
        val surface: Int,
        val surface2: Int,
        val line: Int,
        val ink: Int,
        val ink2: Int,
        val primary: Int,
        val onPrimary: Int,
    )

    private fun resolveColors(context: Context): DialogColors {
        val prefs = context.applicationContext.getSharedPreferences("kolay_appearance", Context.MODE_PRIVATE)
        val preset = prefs.getString("theme_preset", "system")?.trim()?.lowercase()
        val mode = prefs.getString("dark_mode", "system")?.trim()?.lowercase()
        val systemDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val dark = when (mode) {
            "dark" -> true
            "light" -> false
            else -> systemDark
        }
        return if (preset == "takimyildiz") {
            if (dark) {
                DialogColors(true, 0xFF1C1930.toInt(), 0xFF28233F.toInt(), 0xFF3A3458.toInt(), 0xFFECE9FF.toInt(), 0xFFB7B1D9.toInt(), 0xFFB6A4FF.toInt(), 0xFF17132B.toInt())
            } else {
                DialogColors(false, 0xFFFFFFFF.toInt(), 0xFFE7E4F5.toInt(), 0xFFD5D0EA.toInt(), 0xFF18142E.toInt(), 0xFF484266.toInt(), 0xFF5641B8.toInt(), 0xFFFFFFFF.toInt())
            }
        } else {
            if (dark) {
                DialogColors(true, 0xFF221D19.toInt(), 0xFF2B2520.toInt(), 0xFF3A322B.toInt(), 0xFFF3EDE7.toInt(), 0xFFC2B7AB.toInt(), 0xFFD97757.toInt(), 0xFF1D0F08.toInt())
            } else {
                DialogColors(false, 0xFFFFFDF8.toInt(), 0xFFEFE8DC.toInt(), 0xFFD8CEBF.toInt(), 0xFF2A2119.toInt(), 0xFF5A4F46.toInt(), 0xFFA8481F.toInt(), 0xFFFFFFFF.toInt())
            }
        }
    }

    private fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics).toInt()

    private fun roundedBox(context: Context, fill: Int, radiusDp: Float, stroke: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(context, radiusDp).toFloat()
            if (stroke != 0) setStroke(dp(context, 1f).coerceAtLeast(1), stroke)
        }

    fun showInstallPermissionDialog(
        activity: Activity,
        versionName: String,
        onAllow: () -> Unit,
        onLater: () -> Unit,
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        val c = resolveColors(activity)
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setCanceledOnTouchOutside(true)

        val wrap = FrameLayout(activity).apply {
            setPadding(dp(activity, 20f), 0, dp(activity, 20f), 0)
        }
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 22f), dp(activity, 20f), dp(activity, 22f), dp(activity, 20f))
            background = roundedBox(activity, c.surface, 18f, c.line)
        }

        val title = TextView(activity).apply {
            text = activity.getString(R.string.upd_perm_title, versionName)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(c.ink)
            typeface = Typeface.DEFAULT_BOLD
        }
        card.addView(title)

        val body = TextView(activity).apply {
            text = activity.getString(R.string.upd_perm_body)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(c.ink2)
            setLineSpacing(0f, 1.2f)
        }
        val bodyLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(activity, 8f)
        }
        card.addView(body, bodyLp)

        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val rowLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(activity, 18f)
        }

        fun makeButton(label: String, primary: Boolean): TextView = TextView(activity).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(if (primary) c.onPrimary else c.ink)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minHeight = dp(activity, 44f)
            setPadding(dp(activity, 14f), dp(activity, 10f), dp(activity, 14f), dp(activity, 10f))
            background = roundedBox(activity, if (primary) c.primary else c.surface2, 12f, if (primary) 0 else c.line)
        }

        var handled = false
        val laterBtn = makeButton(activity.getString(R.string.upd_perm_later), primary = false)
        val allowBtn = makeButton(activity.getString(R.string.upd_perm_allow), primary = true)

        laterBtn.setOnClickListener {
            handled = true
            dialog.dismiss()
            onLater()
        }
        allowBtn.setOnClickListener {
            handled = true
            dialog.dismiss()
            onAllow()
        }
        dialog.setOnCancelListener {
            if (!handled) onLater()
        }

        val leftLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(activity, 10f)
        }
        val rightLp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        row.addView(laterBtn, leftLp)
        row.addView(allowBtn, rightLp)
        card.addView(row, rowLp)

        wrap.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        dialog.setContentView(wrap)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.CENTER)
            setDimAmount(if (c.dark) 0.65f else 0.42f)
        }
        runCatching { dialog.show() }
    }
}
