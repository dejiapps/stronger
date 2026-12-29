import java.util.Properties

// The watch app: a remote for the workout running on the phone (README, "Watch").
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The phone app's version, read from its build file: a release carries both apps under one number, and
// scripts/release.sh bumps it in that one place. A newer watch app then always installs over an older one.
// Read through a provider, so Gradle's configuration cache notices a bump.
val phoneBuild = providers.fileContents(rootProject.layout.projectDirectory.file("app/build.gradle.kts")).asText.get()
fun phoneVersion(key: String) = Regex("(?m)^ *$key = \"?([^\"\\s]+)\"? *$").find(phoneBuild)?.groupValues?.get(1)
    ?: error("no $key in app/build.gradle.kts")

android {
    namespace = "app.stronger.wear"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        // The phone app's id, build type for build type: the Wearable Data Layer only joins a phone app and
        // a watch app that share their id and their signing key.
        applicationId = "com.dejiapps.stronger"
        // Wear OS 6, the oldest release with the system-wide Material 3 Expressive look this is drawn for.
        minSdk = 36
        targetSdk = 37
        versionCode = phoneVersion("versionCode").toInt()
        versionName = phoneVersion("versionName")
    }

    // The same key as the phone app, found the same way (app/build.gradle.kts).
    val keystoreProps = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { f ->
        Properties().apply { f.inputStream().use { load(it) } }
    }
    signingConfigs {
        if (keystoreProps != null) create("release") {
            storeFile = rootProject.file("app").resolve(keystoreProps.getProperty("storeFile"))
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":wearlink"))
    implementation(libs.play.services.wearable)
    // Heart rate during a workout (HeartRate.kt).
    implementation(libs.androidx.health.services)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.wear.compose.material3)
    implementation(libs.androidx.wear.compose.foundation)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    // scripts/watch-screenshot.sh
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
}

tasks.withType<Test>().configureEach {
    // See app/build.gradle.kts for both.
    if (System.getProperty("os.name").startsWith("Mac")) jvmArgs("-XX:TieredStopAtLevel=1")
    systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
    systemProperty("robolectric.dependency.repo.id", "central-mirror")
}
