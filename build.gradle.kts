plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.android.library) apply false
}

// Composite consumers substitute and exclude these modules by com.nevaxr coordinates.
subprojects { group = "com.nevaxr" }
