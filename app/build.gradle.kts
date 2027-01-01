plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.perihellauncher"
    // Compose 2026.12 needs Android 17 QPR1 (API 37.1) to compile against.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.perihellauncher"
        minSdk { version = release(31) }
        targetSdk { version = release(36) }
        versionCode = 29
        versionName = "0.9.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Two editions with the same app id and key, so one installs over the other and keeps
    // the layout. "standard" leaves out the permissions that make Play Protect warn about
    // apps from outside the Play Store; "full" adds SMS search and notification badges.
    flavorDimensions += "edition"
    productFlavors {
        create("standard") {
            dimension = "edition"
            isDefault = true
            buildConfigField("boolean", "FULL_EDITION", "false")
        }
        create("full") {
            dimension = "edition"
            buildConfigField("boolean", "FULL_EDITION", "true")
        }
    }

    // Release signing comes from environment variables, so no key or password ever
    // lands in the repository. Without them the release APK is built unsigned.
    val keystoreFile = System.getenv("PERIHEL_KEYSTORE_FILE")
    val releaseSigning = if (!keystoreFile.isNullOrBlank()) {
        signingConfigs.create("release") {
            storeFile = file(keystoreFile)
            storePassword = System.getenv("PERIHEL_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("PERIHEL_KEY_ALIAS")
            keyPassword = System.getenv("PERIHEL_KEY_PASSWORD")
        }
    } else {
        null
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = releaseSigning
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

    // Translations: English is the default, every other language is a values-xx folder.
    androidResources {
        localeFilters += listOf("en", "nl")
        generateLocaleConfig = true
    }

    // The Claude API client (full edition) brings libraries with clashing licence and module files.
    packaging {
        resources {
            excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/DEPENDENCIES", "/META-INF/LICENSE*", "/META-INF/NOTICE*", "/META-INF/versions/*/module-info.class", "/META-INF/INDEX.LIST")
        }
    }

    // A text without its Dutch translation (or the other way round) fails the build.
    lint {
        error += listOf("MissingTranslation", "ExtraTranslation")
    }

    // F-Droid builds without Google's dependency metadata blob.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    // AI sorting of the drawer tabs, full edition only: the standard one stays without internet.
    "fullImplementation"(libs.anthropic.java)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.compose.ui.test.manifest)
}
