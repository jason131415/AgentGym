// Root build file: only declares plugin versions (shared via Version Catalog).
// Note: AGP 9.x has built-in Kotlin, but KSP is incompatible with it
// (android.builtInKotlin=false in gradle.properties), so the classic Kotlin
// Android plugin is applied as usual.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}
