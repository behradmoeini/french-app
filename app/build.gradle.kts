import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

// Version comes from CI (GitHub run number) so every release build is strictly newer.
val ciVersionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
val ciVersionName = System.getenv("VERSION_NAME") ?: "0.0.0-dev"
val githubRepo = System.getenv("GITHUB_REPOSITORY") ?: "behradmoeini/french-app"

// Google Play build: its own version line (the store, not GitHub, delivers updates).
val playVersionCode = (findProperty("playVersionCode") as String? ?: "100").toInt()
val playVersionName = findProperty("playVersionName") as String? ?: System.getenv("VERSION_NAME") ?: "1.0"

// AdMob ids: environment variable, else Gradle property (-P, ~/.gradle/gradle.properties, then
// this project's gradle.properties, which holds Google's test ids).
fun admob(name: String, env: String): String =
    System.getenv(env)?.takeIf { it.isNotBlank() } ?: (findProperty(name) as String?)
        ?: error("Missing AdMob setting $name")
val admobAppId = admob("admobAppId", "ADMOB_APP_ID")
val admobBannerId = admob("admobBannerId", "ADMOB_BANNER_ID")
val admobInterstitialId = admob("admobInterstitialId", "ADMOB_INTERSTITIAL_ID")

// The Play upload key lives outside the repository (never commit it):
// ~/.play-upload-keys/cap-tef-upload.properties with storeFile, storePassword, keyAlias, keyPassword.
val playUploadProps: File = file(
    System.getenv("PLAY_UPLOAD_PROPERTIES") ?: (findProperty("playUploadProperties") as String?)
        ?: "${System.getProperty("user.home")}/.play-upload-keys/cap-tef-upload.properties"
)

android {
    namespace = "app.captef"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.captef"
        minSdk = 26
        targetSdk = 36
        versionCode = ciVersionCode
        versionName = ciVersionName
        buildConfigField("String", "GITHUB_REPO", "\"$githubRepo\"")
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        create("release") {
            // CI can override with its own keystore through env vars; otherwise the
            // repo keystore is used so that every build is signed with the same key
            // (required for in-app updates to install over the previous version).
            val envStore = System.getenv("SIGNING_KEYSTORE_FILE")
            if (!envStore.isNullOrBlank() && file(envStore).exists()) {
                storeFile = file(envStore)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            } else {
                storeFile = rootProject.file("keystore/release.jks")
                storePassword = "captef-release"
                keyAlias = "captef"
                keyPassword = "captef-release"
            }
        }
        if (playUploadProps.isFile) {
            val props = Properties().apply { playUploadProps.inputStream().use { load(it) } }
            create("playUpload") {
                val store = File(props.getProperty("storeFile"))
                storeFile = if (store.isAbsolute) store else File(playUploadProps.parentFile, store.path)
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    flavorDimensions += "store"
    productFlavors {
        // The GitHub-release APK: updates itself from GitHub releases, no ads.
        create("sideload") {
            dimension = "store"
            buildConfigField("boolean", "SELF_UPDATE", "true")
            signingConfig = signingConfigs.getByName("release")
        }
        // Google Play: no self-update, AdMob ads, signed with the upload key.
        create("play") {
            dimension = "store"
            versionCode = playVersionCode
            versionName = playVersionName
            buildConfigField("boolean", "SELF_UPDATE", "false")
            buildConfigField("String", "ADMOB_BANNER_ID", "\"$admobBannerId\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"$admobInterstitialId\"")
            manifestPlaceholders["admobAppId"] = admobAppId
            signingConfig = signingConfigs.findByName("playUpload")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signing comes from the flavor: keystore/release.jks (sideload) or the Play upload key.
        }
        debug {
            // Same key as release so a debug build can be upgraded by a release build.
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
            all {
                it.maxHeapSize = "2g"
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                // Optional mirror for Robolectric's Android jars (used in sandboxes where Maven Central is throttled).
                System.getenv("ROBOLECTRIC_REPO_URL")?.let { url -> it.systemProperty("robolectric.dependency.repo.url", url) }
            }
        }
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.work.runtime)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.ktor.client.core)
    implementation(libs.okio)
    implementation(libs.jb.lifecycle.runtime.compose)
    "playImplementation"(libs.play.services.ads)
    "playImplementation"(libs.ump)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}

// A Play release must be signed with the upload key; fail early instead of producing an unsigned bundle.
gradle.taskGraph.whenReady {
    if (!playUploadProps.isFile && allTasks.any { it.project == project && it.name.contains("PlayRelease") }) {
        throw GradleException("Play upload key not found: $playUploadProps (see README, \"Google Play build\").")
    }
}

// A Play bundle needs its own "what's new" lines: stop before building if the app changed and release-notes.md did not.
fun releaseNotesTool(vararg args: String): Pair<Int, String> {
    val p = ProcessBuilder("python3", rootProject.file("tools/check_release_notes.py").path, *args).redirectErrorStream(true).start()
    val out = p.inputStream.bufferedReader().readText().trim()
    return p.waitFor() to out
}
gradle.taskGraph.whenReady {
    if (allTasks.none { it.project == project && it.name == "bundlePlayRelease" }) return@whenReady
    val (code, message) = releaseNotesTool("--play", "$playVersionCode")
    if (code != 0) throw GradleException("$message (README, \"What's new\")")
}
tasks.matching { it.name == "bundlePlayRelease" }.configureEach { doLast { releaseNotesTool("--built", "$playVersionCode") } }
