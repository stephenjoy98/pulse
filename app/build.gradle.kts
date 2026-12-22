plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Firebase (Google sign-in and backup) is only wired up when its config file is present, so the app still builds
// and runs without a Firebase project. CI writes it from the GOOGLE_SERVICES_JSON secret.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// Semantic Versioning (https://semver.org). The version lives in gradle.properties; versionCode is derived
// from it (1.2.3 -> 10203) so it always increases with the version, as Android requires for updates.
val appVersion: String = providers.gradleProperty("appVersion").get()
val semver = Regex("""(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)""").matchEntire(appVersion)
    ?: error("appVersion '$appVersion' must be MAJOR.MINOR.PATCH, see https://semver.org")
val (verMajor, verMinor, verPatch) = semver.destructured.toList().map { it.toInt() }
require(verMinor < 100 && verPatch < 100) { "appVersion minor and patch must stay below 100 to fit versionCode" }

// Bundles CHANGELOG.md into the app (shown as "What's new" after an update and under About), refusing to build
// if it has no entry for the current version.
val changelogDir = layout.buildDirectory.dir("generated/changelog")
val bundleChangelog by tasks.registering(Copy::class) {
    val changelog = rootProject.file("CHANGELOG.md")
    val version = appVersion
    inputs.property("appVersion", version)
    from(changelog)
    into(changelogDir)
    doFirst {
        check(changelog.readText().contains("## [$version]")) {
            "CHANGELOG.md has no \"## [$version]\" entry. Add one before building version $version."
        }
    }
}
tasks.named("preBuild") { dependsOn(bundleChangelog) }

android {
    namespace = "io.github.stephenjoy98.pulse"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.stephenjoy98.pulse"
        minSdk = 26
        targetSdk = 35
        versionCode = verMajor * 10_000 + verMinor * 100 + verPatch
        versionName = appVersion
        // The commit this was built from (set by CI).
        buildConfigField("String", "BUILD_COMMIT", "\"${System.getenv("GITHUB_SHA").orEmpty()}\"")
        // "beta" or "stable" for CI builds (see the workflow), "dev" for builds made anywhere else.
        buildConfigField("String", "CHANNEL", "\"${System.getenv("BUILD_CHANNEL") ?: "dev"}\"")
        buildConfigField("String", "BUILD_NUMBER", "\"${System.getenv("GITHUB_RUN_NUMBER").orEmpty()}\"")
    }

    signingConfigs {
        // A fixed development key, so every build (local or CI) installs over the previous one.
        // Not meant for Play Store releases.
        create("dev") {
            storeFile = file("signing/dev.keystore")
            storeType = "pkcs12"
            storePassword = "pulsedev"
            keyAlias = "dev"
            keyPassword = "pulsedev"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("dev")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("dev")
        }
    }

    sourceSets {
        getByName("main") { assets.srcDir(changelogDir.get().asFile) }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        // ITouchReader.aidl, the interface to the process Shevery/Shizuku starts.
        aidl = true
    }

}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":common"))
    val composeBom = platform("androidx.compose:compose-bom:2025.09.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.2")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // Fetches the counts from the reader every 15 minutes.
    implementation("androidx.work:work-runtime-ktx:2.10.3")

    // Runs our touch reader with ADB's rights, through Shevery or Shizuku.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")

    // Backup: Google sign-in and Firestore (only used when the build has a google-services.json).
    implementation(platform("com.google.firebase:firebase-bom:34.4.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
