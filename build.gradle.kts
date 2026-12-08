import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPublication
import java.util.Properties

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.android.library) apply false
}
val releaseProperties = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
group = "com.nevaxr"
version = listOf("VERSION_MAJOR", "VERSION_MINOR", "VERSION_PATCH")
    .joinToString(".") { releaseProperties.getProperty(it) }

subprojects {
    group = rootProject.group
    version = rootProject.version
    plugins.withId("com.android.library") {
        apply(plugin = "maven-publish")
        extensions.configure<LibraryExtension> {
            publishing { singleVariant("release") { withSourcesJar() } }
        }
        afterEvaluate {
            extensions.configure<PublishingExtension> {
                publications {
                    create<MavenPublication>("release") {
                        from(components["release"])
                        artifactId = project.name
                    }
                }
                repositories {
                    maven {
                        name = "GitHubPackages"
                        url = uri("https://maven.pkg.github.com/NevaXR-Media/ncar")
                        credentials {
                            username = System.getenv("GITHUB_ACTOR") ?: ""
                            password = System.getenv("GITHUB_TOKEN") ?: ""
                        }
                    }
                }
            }
        }
    }
}

// Never upload a POM whose scene dependency is the local composite placeholder.
subprojects {
    plugins.withId("maven-publish") {
        val publishedFoundation = providers.gradleProperty("nfoundationVersion")
        tasks.withType<org.gradle.api.publish.maven.tasks.PublishToMavenRepository>().configureEach {
            doFirst {
                require(publishedFoundation.orNull?.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+")) == true) {
                    "Publishing requires -PnfoundationVersion=<published semantic version>"
                }
            }
        }
        tasks.withType<org.gradle.api.publish.maven.tasks.GenerateMavenPom>().configureEach {
            doFirst {
                if (project.name == "foundation-car-scene") require(
                    publishedFoundation.orNull?.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+")) == true
                ) { "The scene POM requires a published Foundation version, not local" }
            }
        }
    }
}
