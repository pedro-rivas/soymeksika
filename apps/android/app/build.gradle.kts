import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Firebase (phone sign-in, Analytics, Crashlytics, push) turns on when app/google-services.json
// is present (it is not in git). Without it the app runs on the mock backend with no Firebase
// calls, so it still builds and demos anywhere.
val firebaseConfigured = file("google-services.json").exists()
// OAuth "web" client (type 3) from google-services.json: the server client id Sign in with Google needs.
@Suppress("UNCHECKED_CAST")
val webClientId: String = if (!firebaseConfigured) {
    ""
} else {
    val json = groovy.json.JsonSlurper().parse(file("google-services.json")) as Map<String, Any?>
    val clients = (json["client"] as List<Map<String, Any?>>).flatMap { it["oauth_client"] as List<Map<String, Any?>> }
    clients.firstOrNull { it["client_type"] == 3 }?.get("client_id") as String? ?: ""
}

// Debug-only switch to run against the local Firebase emulators (e.g. 10.0.2.2 from the Android emulator).
val emulatorHost: String? = (project.findProperty("soymeksika.emulatorHost") as String?)?.takeIf { it.isNotBlank() }

/** A -Psoymeksika.<name> Gradle property, or the SOYMEKSIKA_<NAME> environment variable (for CI). */
fun setting(name: String): String? =
    ((project.findProperty("soymeksika.$name") as String?)
        ?: System.getenv("SOYMEKSIKA_" + name.replace(Regex("([a-z])([A-Z])"), "$1_$2").uppercase()))
        ?.takeIf { it.isNotBlank() }

// Release signing (upload key). Kept out of git: pass them as properties (e.g. in
// ~/.gradle/gradle.properties) or environment variables:
//   soymeksika.keystore=/path/upload.jks   soymeksika.keystorePassword=…
//   soymeksika.keyAlias=upload             soymeksika.keyPassword=…
val releaseKeystore = setting("keystore")

// Google's published sample IDs for AdMob: they always serve test ads.
val ADMOB_TEST_APP_ID = "ca-app-pub-3940256099942544~3347511713"
val ADMOB_TEST_REWARDED_ID = "ca-app-pub-3940256099942544/5224354917"

if (firebaseConfigured) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
    apply(plugin = libs.plugins.firebase.crashlytics.get().pluginId)
}

android {
    namespace = "com.soymeksika.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.soymeksika.app"
        minSdk = 26
        targetSdk = 36
        // Bump for every upload to Play: -Psoymeksika.versionCode=2 -Psoymeksika.versionName=1.0.1
        versionCode = setting("versionCode")?.toInt() ?: 1
        versionName = setting("versionName") ?: "1.0.0"

        buildConfigField("boolean", "FIREBASE_ENABLED", firebaseConfigured.toString())
        // Phone (SMS) sign-in is built but hidden until the Phone provider is set up in Firebase.
        buildConfigField("boolean", "PHONE_SIGN_IN", "false")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$webClientId\"")
        // The Next.js API on Vercel that scores rounds. Override with -Psoymeksika.apiBaseUrl=…
        // (e.g. a preview deployment or http://10.0.2.2:3000 for a local `next dev`).
        val apiBaseUrl = (project.findProperty("soymeksika.apiBaseUrl") as String?)
            ?: emulatorHost?.let { "http://$it:3000" }
            ?: "https://www.soymeksika.com"
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
        // Local testing: -Psoymeksika.emulatorHost=10.0.2.2 points Firestore and Auth at the
        // Firebase emulators and the API at a local `next dev` (debug builds only; see below).
        buildConfigField("String", "EMULATOR_HOST", "\"\"")

        // AdMob. Defaults are Google's sample IDs, which always serve test ads. Pass the real ones
        // for release with -Psoymeksika.admobAppId=ca-app-pub-…~… -Psoymeksika.admobRewardedId=ca-app-pub-…/…
        val admobAppId = setting("admobAppId") ?: ADMOB_TEST_APP_ID
        val admobRewardedId = setting("admobRewardedId") ?: ADMOB_TEST_REWARDED_ID
        manifestPlaceholders["admobAppId"] = admobAppId
        buildConfigField("String", "ADMOB_REWARDED_ID", "\"$admobRewardedId\"")
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = setting("keystorePassword")
                keyAlias = setting("keyAlias")
                keyPassword = setting("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Never request real ads from a debug build (Google treats that as invalid traffic).
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"$ADMOB_TEST_REWARDED_ID\"")
            buildConfigField("String", "EMULATOR_HOST", "\"${emulatorHost.orEmpty()}\"")
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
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
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

// A release build must be the real thing: Firebase on, real ads, signed, and never pointed at
// the emulators. Fails fast instead of producing an app that quietly runs on mocks or test ads.
val releaseProblems: List<String> = buildList {
    if (!firebaseConfigured) add("app/google-services.json is missing (the app would run on mock data).")
    if (emulatorHost != null) add("soymeksika.emulatorHost is set; release builds must use production Firebase.")
    if (setting("admobAppId") == null) add("Pass -Psoymeksika.admobAppId=ca-app-pub-…~… (AdMob app ID).")
    if (setting("admobRewardedId") == null) add("Pass -Psoymeksika.admobRewardedId=ca-app-pub-…/… (rewarded ad unit).")
    if (releaseKeystore == null) {
        add("Pass the upload key: soymeksika.keystore, keystorePassword, keyAlias, keyPassword.")
    } else if (!file(releaseKeystore).exists()) {
        add("Keystore not found: $releaseKeystore")
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    val problems = releaseProblems
    doFirst {
        if (problems.isNotEmpty()) throw GradleException("Release build not ready:\n - " + problems.joinToString("\n - "))
    }
}

dependencies {
    implementation(projects.core.game)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.installations)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.play.services.ads)
    implementation(libs.ump)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
