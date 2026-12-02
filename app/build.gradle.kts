plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.killer"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.killer"
        // Android 13+ is the supported device baseline.
        minSdk = 33
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
        resourceConfigurations += listOf("en")
    }

    // Signature lock (Slice 9, user order): every CI debug build signs with
    // the SAME debug keystore, so a new build installs as an update instead
    // of forcing an uninstall (which wipes accessibility / usage-access /
    // overlay permissions). The keystore itself is NEVER in the tree
    // (.gitignore: "Signing material — never in the tree"); CI restores it
    // from the repo secret DEBUG_KEYSTORE_BASE64 (see android.yml). It is a
    // debug-only keystore with the standard public "android" passwords, never
    // a release key. When the keystore file is absent (fresh clone, no secret
    // yet), Gradle falls back to its default ephemeral debug keystore.
    signingConfigs {
        getByName("debug") {
            val keystoreFile = file("../keystore/debug.keystore")
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; aidl = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
    testOptions {
        // JVM unit tests must not die on incidental android.jar stubs.
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")
    // Explicit: the overlay window runs outside an Activity, so its ComposeView
    // needs its own lifecycle + saved-state owners (Slice 5 crash fix).
    implementation("androidx.lifecycle:lifecycle-runtime:2.8.2")
    implementation("androidx.savedstate:savedstate:1.2.1")
    // Slice 12: Shizuku fast close. `newProcess` is deprecated (Shizuku-API
    // 13.1.1); the fast path binds a UserService instead (see
    // engine/ShizukuForceStop.kt). The provider publishes Shizuku's binder
    // to this app (see AndroidManifest.xml).
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
