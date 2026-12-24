plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "io.github.makolay322.link"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.makolay322.link"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "deneme"
    }
}
