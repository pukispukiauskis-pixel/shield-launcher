import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val resolvedVersionName: String = (project.findProperty("versionName") as String?)
    ?.trim()
    ?.removePrefix("v")
    ?.takeIf { it.isNotEmpty() }
    ?: "1.0.8"

fun computeVersionCode(versionName: String): Int {
    val parts = versionName.substringBefore("-").split(".")
    val major = parts.getOrNull(0)?.toIntOrNull() ?: 1
    val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
    return (major * 10000) + (minor * 100) + patch
}

val resolvedVersionCode: Int = (project.findProperty("versionCode") as String?)
    ?.toIntOrNull()
    ?: computeVersionCode(resolvedVersionName)

android {
    namespace = "com.shieldlauncher.tv"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.shieldlauncher.tv"
        minSdk = 28
        targetSdk = 34
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName

        buildConfigField("String", "GITHUB_OWNER", "\"pukispukiauskis-pixel\"")
        buildConfigField("String", "GITHUB_REPO", "\"shield-launcher\"")
    }

    signingConfigs {
        val keystorePath = System.getenv("SIGNING_STORE_FILE")
            ?: (project.findProperty("SIGNING_STORE_FILE") as String?)
        val storePasswordEnv = System.getenv("SIGNING_STORE_PASSWORD")
            ?: (project.findProperty("SIGNING_STORE_PASSWORD") as String?)
        val keyAliasEnv = System.getenv("SIGNING_KEY_ALIAS")
            ?: (project.findProperty("SIGNING_KEY_ALIAS") as String?)
        val keyPasswordEnv = System.getenv("SIGNING_KEY_PASSWORD")
            ?: (project.findProperty("SIGNING_KEY_PASSWORD") as String?)

        if (!keystorePath.isNullOrBlank() &&
            !storePasswordEnv.isNullOrBlank() &&
            !keyAliasEnv.isNullOrBlank() &&
            !keyPasswordEnv.isNullOrBlank()
        ) {
            create("release") {
                storeFile = File(keystorePath)
                storePassword = storePasswordEnv
                keyAlias = keyAliasEnv
                keyPassword = keyPasswordEnv
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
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

    androidResources {
        noCompress += "mp4"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    // Android TV Watch Next / Preview Programs provider & async poster thumbnails
    implementation("androidx.tvprovider:tvprovider:1.0.0")
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Hardware-accelerated looping video background (Media3 1.4.1 supports compileSdk 34)
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")

    // Pure-Java QR code generator for local browser wallpaper uploader
    implementation("com.google.zxing:core:3.5.3")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
