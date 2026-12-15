package io.github.makolay322.scan.ocr

import java.util.Locale

enum class OcrQualityMode(val id: String) {
    AUTO("auto"),
    FAST("fast"),
    ;

    companion object {
        fun fromId(id: String?): OcrQualityMode = when (id?.trim()?.lowercase(Locale.ROOT)) {
            FAST.id -> FAST
            else -> AUTO
        }
    }
}

data class OcrLanguage(
    val code: String,
    val appLocalePrefix: String,
    val nativeName: String,
    val sizeBytes: Long,
    val sha256: String,
) {
    val downloadUrl: String
        get() = "$BASE_URL/$code.traineddata"

    companion object {
        const val TESSDATA_TAG = "4.1.0"
        const val TESSDATA_COMMIT = "65727574dfcd264acbb0c3e07860e4e9e9b22185"
        const val BASE_URL =
            "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/$TESSDATA_COMMIT"

        val catalog: List<OcrLanguage> = listOf(
            OcrLanguage(
                code = "eng",
                appLocalePrefix = "en",
                nativeName = "English",
                sizeBytes = 4_113_088L,
                sha256 = "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2",
            ),
            OcrLanguage(
                code = "tur",
                appLocalePrefix = "tr",
                nativeName = "Türkçe",
                sizeBytes = 4_550_554L,
                sha256 = "7393381111e1152420fc4092cb44eef4237580d21b92bf30d7d221aad192c6b7",
            ),
            OcrLanguage(
                code = "spa",
                appLocalePrefix = "es",
                nativeName = "Español",
                sizeBytes = 2_294_433L,
                sha256 = "6f2e04d02774a18f01bed44b1111f2cd7f3ba7ac9dc4373cd3f898a40ea6b464",
            ),
            OcrLanguage(
                code = "por",
                appLocalePrefix = "pt",
                nativeName = "Português",
                sizeBytes = 1_982_756L,
                sha256 = "c4932b937207a9514b7514d518b931a99938c02a28a5a5a553f8599ed58b7deb",
            ),
            OcrLanguage(
                code = "deu",
                appLocalePrefix = "de",
                nativeName = "Deutsch",
                sizeBytes = 1_525_436L,
                sha256 = "19d219bbb6672c869d20a9636c6816a81eb9a71796cb93ebe0cb1530e2cdb22d",
            ),
            OcrLanguage(
                code = "fra",
                appLocalePrefix = "fr",
                nativeName = "Français",
                sizeBytes = 1_130_365L,
                sha256 = "ced037562e8c80c13122dece28dd477d399af80911a28791a66a63ac1e3445ca",
            ),
            OcrLanguage(
                code = "rus",
                appLocalePrefix = "ru",
                nativeName = "Русский",
                sizeBytes = 3_861_738L,
                sha256 = "e16e5e036cce1d9ec2b00063cf8b54472625b9e14d893a169e2b0dedeb4df225",
            ),
            OcrLanguage(
                code = "ara",
                appLocalePrefix = "ar",
                nativeName = "العربية",
                sizeBytes = 1_432_056L,
                sha256 = "e3206d3dc87fd50c24a0fb9f01838615911d25168f4e64415244b67d2bb3e729",
            ),
            OcrLanguage(
                code = "hin",
                appLocalePrefix = "hi",
                nativeName = "हिन्दी",
                sizeBytes = 1_122_751L,
                sha256 = "4c73ffc59d497c186b19d1e90f5d721d678ea6b2e277b719bee4e2af12271825",
            ),
            OcrLanguage(
                code = "ind",
                appLocalePrefix = "id",
                nativeName = "Bahasa Indonesia",
                sizeBytes = 1_122_661L,
                sha256 = "69786901da87ab8766c1ea7fbb10b28f2110c14da3f6c8f2735df131fba95d88",
            ),
            OcrLanguage(
                code = "chi_sim",
                appLocalePrefix = "zh",
                nativeName = "简体中文",
                sizeBytes = 2_469_156L,
                sha256 = "a5fcb6f0db1e1d6d8522f39db4e848f05984669172e584e8d76b6b3141e1f730",
            ),
            OcrLanguage(
                code = "jpn",
                appLocalePrefix = "ja",
                nativeName = "日本語",
                sizeBytes = 2_471_260L,
                sha256 = "1f5de9236d2e85f5fdf4b3c500f2d4926f8d9449f28f5394472d9e8d83b91b4d",
            ),
        )

        fun byCode(code: String): OcrLanguage? = catalog.firstOrNull { it.code == code }

        fun suggestForLocale(locale: Locale = Locale.getDefault()): OcrLanguage {
            val lang = locale.language.lowercase(Locale.ROOT).let { if (it == "in") "id" else it }
            return catalog.firstOrNull { it.appLocalePrefix == lang } ?: catalog.first()
        }
    }
}
