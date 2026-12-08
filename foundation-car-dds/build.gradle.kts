plugins { alias(libs.plugins.android.library) }

// Optional TOGG DDS transport: vendor JNI bindings (arm64-v8a only) plus the NDK C++ runtime they need.
// Apps that only use VHAL/GNSS signals depend on foundation-car alone and ship no native code.
android {
    namespace = "com.nevaxr.foundation.car.dds"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        minSdk = 29
        consumerProguardFiles("consumer-rules.pro")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

dependencies {
    api(project(":foundation-car"))
    // Exclude this when the app already packages libc++_shared.so (for example through Rive).
    runtimeOnly(project(":foundation-car-runtime"))
}
