import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// SemVer tek yerde: versionCode = MAJOR*10000 + MINOR*100 + PATCH
val appVersion = "0.4.0"
val (major, minor, patch) = appVersion.split(".").map { it.toInt() }

android {
    namespace = "com.lyldz.ab"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.lyldz.ab"
        minSdk = 26
        targetSdk = 34
        versionCode = major * 10000 + minor * 100 + patch
        versionName = appVersion
    }

    signingConfigs {
        System.getenv("KEYSTORE_FILE")?.let { file ->
            create("release") {
                storeFile = File(file)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true // ana ekrandaki sürüm etiketi VERSION_NAME okur
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

// Robolectric duman testi ağırdır (düşük RAM'li makinede çöker): yalnızca CI'da ya da AB_SMOKE=1 ile çalışır.
tasks.withType<Test>().configureEach {
    maxHeapSize = "2g" // üç Robolectric kum havuzu (SDK 31/33/34) varsayılan 512 MB yığına sığmaz (OOM)
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    if (System.getenv("CI") != "true" && System.getenv("AB_SMOKE") == null) {
        filter.excludeTestsMatching("*SmokeTest")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// KSP 2.0.21 serialization 1.6.3 ile gelir; Room 2.8 şema JSON'unu okurken 1.8.1 ister (yoksa AbstractMethodError).
configurations.configureEach {
    resolutionStrategy.force(
        "org.jetbrains.kotlinx:kotlinx-serialization-core:1.8.1",
        "org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1",
    )
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.glance.appwidget)
    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.androidx.compose.ui.test.junit4)
}
