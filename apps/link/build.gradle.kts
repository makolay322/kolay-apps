plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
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

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core:ui"))
    implementation(libs.androidx.activity.compose)

    testImplementation(libs.junit)
}
