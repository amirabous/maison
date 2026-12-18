// The build settings shared by the whole Android project (only one module: app).
plugins {
    alias(libs.plugins.android.application) apply false
    // Kotlin 2.4 (newer than the one built into the Android plugin), needed by Firebase Auth 25.
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
