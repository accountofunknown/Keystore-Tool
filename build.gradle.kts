// Pinned to a stack verified to work together (AGP 8.13 / Gradle 8.13 / Kotlin 2.2.20 / Compose BOM 2025.12.00).
// AGP 9.x is current, but changes how Kotlin is configured; upgrade deliberately, not by accident.
plugins {
    id("com.android.application") version "8.13.0" apply false
    id("org.jetbrains.kotlin.android") version "2.2.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.20" apply false
}
