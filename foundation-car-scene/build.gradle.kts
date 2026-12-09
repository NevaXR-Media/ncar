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

dependencies {
  api(project(":foundation-car"))
  api("com.nevaxr:nui-scene:local") // substituted by the nfoundation-android composite
  implementation(libs.androidx.lifecycle.runtime.compose)
  testImplementation(libs.junit)
}
