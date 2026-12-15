import java.util.Properties
import org.gradle.api.GradleException

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val versionProps = Properties().apply {
    val file = project.file("version.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}
val updatePubKeyB64 = project.file("update_pubkey.pem")
    .readLines()
    .map { it.trim() }
    .filter { it.isNotEmpty() && !it.startsWith("-----") }
    .joinToString("")

val releaseKeystorePath = System.getenv("KEYSTORE_PATH")
val releaseKeystorePass = System.getenv("KEYSTORE_PASSWORD")
    ?: System.getenv("KEYSTORE_PASS_FILE")?.let { p ->
        val f = file(p)
        if (f.exists()) f.readText().trim() else null
    }
val releaseKeyAlias = System.getenv("KEY_ALIAS")

android {
    namespace = "io.github.makolay322.dosyalar"
    compileSdk = 36

    androidResources { localeFilters += listOf("en", "de", "tr") }

    defaultConfig {
        applicationId = "io.github.makolay322.dosyalar"
        minSdk = 26
        targetSdk = 36
        versionCode = versionProps.getProperty("VERSION_CODE", "1").toInt()
        versionName = versionProps.getProperty("VERSION_NAME", "2026.12.01")
        buildConfigField("String", "UPDATE_REPO_OWNER", "\"makolay322\"")
        buildConfigField("String", "UPDATE_REPO_NAME", "\"kolay-apps\"")
        buildConfigField("String", "UPDATE_TAG_PREFIX", "\"files\"")
        buildConfigField("String", "UPDATE_PUBKEY_B64", "\"$updatePubKeyB64\"")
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
            signingConfig = signingConfigs.findByName("releaseCustom")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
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
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion")
    }

    packaging {
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "org/bouncycastle/**", "META-INF/versions/**")
        }
    }
}

dependencies {
    implementation(project(":core:ui"))
    implementation(project(":core:update"))
    // PDF outline navigation in the Toolkit reader.
    implementation("com.tom-roush:pdfbox-android:2.0.27.0") { exclude(group = "org.bouncycastle") }

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation("com.github.junrar:junrar:8.1.2")
    implementation("com.hierynomus:smbj:0.15.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.85.2")
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
