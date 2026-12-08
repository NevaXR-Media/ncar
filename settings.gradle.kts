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
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        if (providers.gradleProperty("nfoundationVersion").isPresent) {
            maven {
                url = uri("https://maven.pkg.github.com/NevaXR-Media/nfoundation-android")
                credentials {
                    username = System.getenv("PACKAGES_USERNAME") ?: System.getenv("GITHUB_ACTOR") ?: ""
                    password = System.getenv("PACKAGES_KEY") ?: System.getenv("GITHUB_TOKEN") ?: ""
                }
            }
        }
    }
}

rootProject.name = "nfoundation-car"
// Consumers of the SDK do not need the signed vehicle demo.
if (providers.gradleProperty("includeDemo").orNull == "true") include(":app")
include(":foundation-car")

include(":foundation-car-dds")

// The scene module needs nui-scene from nfoundation-android: either a published version
// (-PnfoundationVersion) or a local checkout (sibling by default, or -PnfoundationAndroidDir).
// Without either, the core car modules still build and the scene module is skipped.
val nfoundationCheckout = file(
    providers.gradleProperty("nfoundationAndroidDir").orElse("../nfoundation-android").get()
)
when {
    providers.gradleProperty("nfoundationVersion").isPresent -> include(":foundation-car-scene")
    nfoundationCheckout.resolve("nui-scene/build.gradle.kts").isFile -> {
        include(":foundation-car-scene")
        includeBuild(nfoundationCheckout) {
            dependencySubstitution {
                substitute(module("com.nevaxr:nui-scene")).using(project(":nui-scene"))
            }
        }
    }
    else -> logger.warn(
        "ncar: nfoundation-android was not found at $nfoundationCheckout; skipping :foundation-car-scene. " +
            "Set nfoundationAndroidDir or nfoundationVersion to build it."
    )
}

include(":foundation-car-runtime")
if (providers.gradleProperty("includeNativeSmoke").orNull == "true") include(":native-smoke")
