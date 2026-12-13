package app.kolay.fit

import app.kolay.fit.model.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class LanguageTest {
    @Test fun firstLaunchUsesSupportedDeviceLanguageOrEnglish() {
        assertEquals(AppLanguage.TR, AppLanguage.forDevice(Locale.forLanguageTag("tr-TR")))
        assertEquals(AppLanguage.EN, AppLanguage.forDevice(Locale.GERMAN))
        assertEquals(AppLanguage.EN, AppLanguage.forDevice(Locale.US))
    }
}
