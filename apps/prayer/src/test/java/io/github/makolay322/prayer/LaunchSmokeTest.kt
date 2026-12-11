package io.github.makolay322.prayer

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rUS-w360dp-h780dp-xhdpi")
class LaunchSmokeTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    @Config(qualifiers = "ar-rSA-w360dp-h780dp-xhdpi")
    fun everyTabOpensInArabicRtl() = everyTabOpensWithoutCrashing()

    @Test
    fun everyTabOpensWithoutCrashing() {
        val ids = listOf(R.string.nav_hadith, R.string.nav_halal, R.string.nav_cards, R.string.nav_settings, R.string.nav_today)
        for (id in ids) {
            val label = rule.activity.getString(id)
            rule.onAllNodesWithText(label).onFirst().performClick()
            rule.waitForIdle()
        }
    }
}
