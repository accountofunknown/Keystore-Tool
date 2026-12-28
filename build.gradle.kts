// Pinned to a modern verified stack (AGP 9.5.3 / Gradle 9.9.4 / Kotlin 2.5.0 / Compose BOM 2026.11.01).
// AGP 9 includes built-in Kotlin support; the Compose compiler plugin aligns the Kotlin version.
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
