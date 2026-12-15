import java.util.Properties
import org.gradle.api.GradleException

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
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
    namespace = "io.github.makolay322.scan"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.makolay322.scan"
        minSdk = 26
        targetSdk = 36
        versionCode = versionProps.getProperty("VERSION_CODE", "1").toInt()
        versionName = versionProps.getProperty("VERSION_NAME", "1.0.0")
        buildConfigField("String", "UPDATE_REPO_OWNER", "\"makolay322\"")
        buildConfigField("String", "UPDATE_REPO_NAME", "\"kolay-apps\"")
        buildConfigField("String", "UPDATE_TAG_PREFIX", "\"scan\"")
        buildConfigField("String", "UPDATE_PUBKEY_B64", "\"$updatePubKeyB64\"")
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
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
                "proguard-rules.pro",
            )
            optimization {
                keepRules {
                    ignoreFrom("com.tom-roush:pdfbox-android")
                }
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    // Strip unused PdfBox-Android assets (CJK CMaps, AFM metrics, LiberationSans, glyph lists; ~1.6 MB).
    // PdfEditorEngine performs page-level operations only and never loads PdfBox fonts or CMaps.
    // Also keep .tflite uncompressed so AssetFileDescriptor / FileChannel.map can memory-map it directly.
    androidResources {
        ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:<dir>_*:!CVS:!thumbs.db:!picasa.ini:!*~:<dir>tom_roush"
        noCompress += listOf("tflite")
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
            isReturnDefaultValues = true
            all {
                System.getProperty("kolay.shots.dir")?.let { dir ->
                    it.systemProperty("kolay.shots.dir", dir)
                }
            }
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion")
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        dex {
            useLegacyPackaging = true
        }
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/versions/**",
                "org/bouncycastle/**",
            )
        }
    }
}

dependencies {
    implementation(project(":core:ui"))
    implementation(project(":core:update"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.exifinterface)

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    implementation(libs.litert)
    implementation(libs.tesseract4android)
    implementation(libs.pdfbox.android) {
        exclude(group = "org.bouncycastle")
    }

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation("org.apache.pdfbox:pdfbox:2.0.32")
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.test.espresso.core)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
