plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release APKs are signed outside Gradle by scripts/sign-release.sh with the owner's key in
// ~/.android/void/ — no signing passwords in any file.

android {
    namespace = "app.voidtv.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.voidtv.launcher"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // Two editions with the SAME applicationId (preferences carry over; the owner installs one or the other).
    // standard: zero permissions, no services. music: additionally declares VoidNotificationListener
    // (src/music/AndroidManifest.xml) so the owner can opt in to Spotify playback info. Still zero uses-permission.
    flavorDimensions += "edition"
    productFlavors {
        create("standard") {
            dimension = "edition"
            isDefault = true
            buildConfigField("boolean", "MUSIC", "false")
        }
        create("music") {
            dimension = "edition"
            versionNameSuffix = "-music"
            buildConfigField("boolean", "MUSIC", "true")
        }
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        checkDependencies = false
        htmlReport = true
        xmlReport = false
        // Versions are pinned deliberately and upgraded as a reviewed change, not on lint's prompt.
        disable += "GradleDependency"
    }

    packaging {
        resources.excludes += setOf("META-INF/*.version", "META-INF/*.kotlin_module", "kotlin/**", "DebugProbesKt.bin")
    }

    // No dependency metadata blob in the APK (smaller, nothing to phone home about).
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    // The only runtime dependency. Brings androidx.core/annotation/collection/customview transitively.
    implementation("androidx.recyclerview:recyclerview:1.3.2")

    testImplementation("junit:junit:4.13.2")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
