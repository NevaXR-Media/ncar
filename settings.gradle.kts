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

include(":foundation-car-scene")

// A published version explicitly opts out of the local SDK checkout.
// The standard sibling layout works in Android Studio and CLI without additional flags.
if (!providers.gradleProperty("nfoundationVersion").isPresent) {
    val checkout = file(
        providers.gradleProperty("nfoundationAndroidDir").orElse("../nfoundation-android").get()
    )
    check(checkout.resolve("nui-scene/build.gradle.kts").isFile) {
        "Scene SDK modules were not found in $checkout. Check out nfoundation-android beside this " +
            "repository, set nfoundationAndroidDir to its location, or set nfoundationVersion " +
            "to a published SDK release containing nui-scene."
    }
    includeBuild(checkout) {
        dependencySubstitution {
            substitute(module("com.nevaxr:nui-scene")).using(project(":nui-scene"))
        }
    }
}

include(":foundation-car-runtime")
if (providers.gradleProperty("includeNativeSmoke").orNull == "true") include(":native-smoke")
