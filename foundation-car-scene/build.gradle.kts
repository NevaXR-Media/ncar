plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.compose)
}

android {
  namespace = "com.nevaxr.foundation.car.scene"
  compileSdk { version = release(37) { minorApiLevel = 2 } }
  defaultConfig { minSdk = 29 }
  buildFeatures { compose = true }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }
}

// settings.gradle.kts selects the local composite unless a published version is requested.
val foundationVersion = providers.gradleProperty("nfoundationVersion").orElse("local").get()

dependencies {
  api(project(":foundation-car"))
  api("com.nevaxr:nui-scene:$foundationVersion")
  implementation(libs.androidx.lifecycle.runtime.compose)
  testImplementation(libs.junit)
}
