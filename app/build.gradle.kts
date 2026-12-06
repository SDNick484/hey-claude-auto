plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "io.github.sdnick484.heyclaude"
    // androidx.core 1.19 refuses to build against anything older than API 37.
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.sdnick484.heyclaude"
        // The only target is a Pixel 9 Pro XL, and the M0 spike used the same floor.
        minSdk = 34
        targetSdk = 36
        versionCode = 1
        versionName = "m1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        // Robolectric needs the merged manifest and resources.
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(libs.androidx.core)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.mockwebserver3)
}
