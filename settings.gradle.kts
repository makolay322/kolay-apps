pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven {
            url = uri("https://jitpack.io")
            content {
                includeGroup("com.github.adaptech-cz.Tesseract4Android")
            }
        }
    }
}

rootProject.name = "kolay-apps"

include(":core:ui")
include(":core:update")
include(":apps:qr")
include(":apps:scan")
include(":apps:prayer")
include(":apps:dosyalar")
include(":apps:haber")
include(":apps:toolbox")
include(":apps:link")
