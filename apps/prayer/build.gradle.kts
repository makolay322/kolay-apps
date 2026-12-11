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

val updatePubKeyPemEscaped: String = project.file("update_pubkey.pem")
    .takeIf { it.exists() }
    ?.readText(Charsets.UTF_8)
    ?.replace("\\", "\\\\")
    ?.replace("\"", "\\\"")
    ?.replace("\r", "")
    ?.replace("\n", "\\n")
    ?: ""

val releaseKeystorePath = System.getenv("KEYSTORE_PATH")
val releaseKeystorePass = System.getenv("KEYSTORE_PASSWORD")
    ?: System.getenv("KEYSTORE_PASS_FILE")?.let { p ->
        val f = file(p)
        if (f.exists()) f.readText().trim() else null
    }
val releaseKeyAlias = System.getenv("KEY_ALIAS")

android {
    namespace = "io.github.makolay322.prayer"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.makolay322.prayer"
        minSdk = 26
        targetSdk = 36
        versionCode = versionProps.getProperty("VERSION_CODE", "1").toInt()
        versionName = versionProps.getProperty("VERSION_NAME", "1.0.0")
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("github") {
            dimension = "distribution"
            buildConfigField("boolean", "HAS_UPDATER", "true")
            buildConfigField("String", "UPDATE_PUBKEY_PEM", "\"$updatePubKeyPemEscaped\"")
        }
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "HAS_UPDATER", "false")
            buildConfigField("String", "UPDATE_PUBKEY_PEM", "\"\"")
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
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core:ui"))
    "githubImplementation"(project(":core:update"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    implementation(libs.zxing.core)
    implementation(libs.androidx.exifinterface)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.test.espresso.core)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
