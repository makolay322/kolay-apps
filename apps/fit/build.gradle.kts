import java.io.File
import java.util.Properties
import org.gradle.api.GradleException

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val versionProps = Properties().apply {
    val file = project.file("version.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val releaseKeystorePath = System.getenv("KEYSTORE_PATH")
val releaseKeystorePass = System.getenv("KEYSTORE_PASSWORD")
    ?: System.getenv("KEYSTORE_PASS_FILE")?.let { p ->
        val f = file(p)
        if (f.exists()) f.readText().trim() else null
    }
val releaseKeyAlias = System.getenv("KEY_ALIAS")

android {
    namespace = "app.kolay.fit"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.kolay.fit"
        minSdk = 26
        targetSdk = 34
        versionCode = versionProps.getProperty("VERSION_CODE", "1").toInt()
        versionName = versionProps.getProperty("VERSION_NAME", "1.0.0")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (!releaseKeystorePath.isNullOrBlank()) {
            val ksFile = file(releaseKeystorePath)
            if (!ksFile.exists() || releaseKeystorePass.isNullOrBlank() || releaseKeyAlias.isNullOrBlank()) {
                throw GradleException("KEYSTORE_PATH is set but keystore file, password, or KEY_ALIAS is missing/unreadable")
            }
            create("releaseCustom") {
                storeFile = ksFile
                storePassword = releaseKeystorePass
                keyAlias = releaseKeyAlias
                keyPassword = System.getenv("KEY_PASSWORD") ?: releaseKeystorePass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("releaseCustom") ?: signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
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
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core:ui"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation(libs.kotlinx.serialization.json)

    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
