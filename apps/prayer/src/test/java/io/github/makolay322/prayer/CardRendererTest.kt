package io.github.makolay322.prayer

import io.github.makolay322.prayer.cards.CardContent
import io.github.makolay322.prayer.cards.CardRenderer
import io.github.makolay322.prayer.cards.Occasion
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "tr-rTR")
class CardRendererTest {
    @Test fun longBilingualCardKeepsLandscapeRatio() {
        val context = RuntimeEnvironment.getApplication()
        val content = CardContent(
            Occasion.KANDIL,
            context.getString(R.string.card_title_kandil_friday),
            "Selâmün aleyküm. ".repeat(60),
            "السلام عليكم ".repeat(45),
            "Kaynak",
            Locale.forLanguageTag("tr"),
        )
        val bitmap = CardRenderer.render(context, content, 0)
        assertEquals(3 * bitmap.height, 2 * bitmap.width)
        val out = File(System.getProperty("kolay.shots.dir") ?: "build/outputs/roborazzi")
        out.mkdirs()
        File(out, "card-long.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
