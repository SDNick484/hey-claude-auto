plugins {
    alias(libs.plugins.android.application)
}

// Release bundles are signed with Nick's upload key, on his laptop only. The keystore lives outside
// the repo and the password is typed unseen into the shell that builds; CI never builds a release.
val uploadPassword = providers.environmentVariable("HEY_CLAUDE_UPLOAD_PASSWORD")
val uploadKeystore = providers.environmentVariable("HEY_CLAUDE_UPLOAD_KEYSTORE")
    .orElse(providers.systemProperty("user.home").map { "$it/.android/keys/hey-claude-upload.jks" })

// Play refuses a version code it has seen, so each commit on main gets a higher one.
val commitCount = providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
    .standardOutput.asText.map { it.trim().toInt() }

android {
    namespace = "io.github.sdnick484.heyclaude"
    // androidx.core 1.19 refuses to build against anything older than API 37.
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.sdnick484.heyclaude"
        // The only target is a Pixel 9 Pro XL, and the M0 spike used the same floor.
        minSdk = 34
        targetSdk = 36
        versionCode = commitCount.get()
        versionName = "m2"
    }

    signingConfigs {
        create("upload") {
            storeFile = file(uploadKeystore.get())
            storePassword = uploadPassword.orNull
            keyAlias = "upload"
            // A PKCS12 keystore from keytool has one password for the store and the key.
            keyPassword = uploadPassword.orNull
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("upload")
        }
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
    implementation(libs.androidx.car.app)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.mockwebserver3)
    testImplementation(libs.androidx.car.app.testing)
}

// Fail a release build early, with a sentence, rather than in the middle of signing.
val checkUploadSigning by tasks.registering {
    val password = uploadPassword
    doFirst {
        if (!password.isPresent) {
            throw GradleException(
                "Set HEY_CLAUDE_UPLOAD_PASSWORD (and HEY_CLAUDE_UPLOAD_KEYSTORE if the keystore is elsewhere) to build a release.",
            )
        }
    }
}
tasks.configureEach {
    if (name == "validateSigningRelease" || name == "signReleaseBundle") dependsOn(checkUploadSigning)
}
