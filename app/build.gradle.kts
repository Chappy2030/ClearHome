import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.clearhome.launcher"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.clearhome.launcher"
        minSdk = 26
        targetSdk = 37
        // Each build is numbered by the minute it was made (minutes since 1 Jan 2026), so a newer
        // build always counts as an update. GitHub builds pass the number in so the release tag matches.
        val minute = System.getenv("CLEARHOME_VERSION_CODE")?.toIntOrNull()
            ?: (System.currentTimeMillis() / 60_000 - 29_453_760).toInt()
        versionCode = minute
        versionName = LocalDateTime.of(2026, 1, 1, 0, 0).plusMinutes(minute.toLong())
            .format(DateTimeFormatter.ofPattern("yyyy.MM.dd.HHmm"))
        // The GitHub repository updates come from: set automatically on GitHub, or clearHomeRepo in gradle.properties.
        val repo = System.getenv("GITHUB_REPOSITORY") ?: (project.findProperty("clearHomeRepo") as String? ?: "")
        buildConfigField("String", "UPDATE_REPO", "\"$repo\"")
    }

    buildTypes {
        release {
            // Shrinks and optimises the code: much faster on TV hardware than a debug build.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Signed with the debug key so you can sideload it without making a keystore.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        resources.excludes += setOf("META-INF/INDEX.LIST", "META-INF/io.netty.versions.properties", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/*.kotlin_module")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.tv:tv-material:1.1.0")

    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation(project(":airplay"))
    implementation("com.github.tony19:logback-android:3.0.0")
}
