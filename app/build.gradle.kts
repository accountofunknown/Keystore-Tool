import com.android.build.gradle.internal.api.BaseVariantOutputImpl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val bcVersion = "1.87"

// Static release version defaults (deterministic for F-Droid and local builds; overridable via -P).
val defaultVersionName = "0.0.150"
val defaultVersionCode = 150

val appVersionName: String = (
    project.findProperty("versionName")?.toString()?.trim()?.removePrefix("v")
        ?.takeIf { it.isNotEmpty() }
        ?: defaultVersionName
)
val appVersionCode: Int = (
    project.findProperty("versionCode")?.toString()?.toIntOrNull()
        ?: defaultVersionCode
).coerceAtLeast(1)
val allowDebugScreenshots: Boolean =
    project.findProperty("allowDebugScreenshots")?.toString()?.toBoolean() == true

android {
    namespace = "spc.keystore.tool"
    compileSdk = 36

    defaultConfig {
        applicationId = "spc.keystore.tool"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // CI passes a real keystore through env vars (see .github/workflows/Keystore-Tool.yml).
    // Never silently fall back to the debug key on release builds.
    val ciKeystore = System.getenv("KEYSTORE_PATH").orEmpty()
    val hasCiSigning = ciKeystore.isNotEmpty()
    signingConfigs {
        if (hasCiSigning) {
            create("ci") {
                storeFile = file(ciKeystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD") ?: System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            versionNameSuffix = "-debug.$appVersionCode"
            buildConfigField("boolean", "ALLOW_SCREENSHOTS", allowDebugScreenshots.toString())
        }
        release {
            buildConfigField("boolean", "ALLOW_SCREENSHOTS", "false")
            isMinifyEnabled = !project.hasProperty("noMinify")
            isShrinkResources = isMinifyEnabled
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasCiSigning) {
                signingConfig = signingConfigs.getByName("ci")
            }
        }
    }

    applicationVariants.all {
        val buildTypeName = buildType.name
        val vName = appVersionName
        val vCode = appVersionCode
        outputs.all {
            val out = this as? BaseVariantOutputImpl
            out?.outputFileName = "KeystoreTool-v${vName}-build${vCode}-${buildTypeName}.apk"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    // One source of truth: the engine is compiled into the app AND tested by its own scripts under /engine.
    sourceSets {
        getByName("main").java.srcDir("../engine/src/main/java")
        getByName("test").java.srcDir("../engine/src/test/java")
    }
    testOptions { unitTests.all { it.useJUnitPlatform() } }

    packaging {
        resources.excludes += setOf(
            "META-INF/versions/*/OSGI-INF/MANIFEST.MF",
            "META-INF/{AL2.0,LGPL2.1}",
            "META-INF/LICENSE*",
            "META-INF/NOTICE*",
            "META-INF/DEPENDENCIES",
        )
    }
    // Keeps the APK free of Google's signed dependency blob (F-Droid reproducibility).
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    implementation("org.bouncycastle:bcprov-jdk18on:$bcVersion")
    implementation("org.bouncycastle:bcpkix-jdk18on:$bcVersion")
    implementation("org.bouncycastle:bcutil-jdk18on:$bcVersion")

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")

    androidTestImplementation(platform("androidx.compose:compose-bom:2025.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
