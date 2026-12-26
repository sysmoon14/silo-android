import com.android.build.api.variant.HasHostTestsBuilder
import com.android.build.api.variant.HostTestBuilder

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

// Silo Kids: a tablet app for one child. It is a separate app from the phone
// and TV clients (its own applicationId, so it installs beside them) built on
// the same :shared and :android-shared code.
//
// The version properties are the ones the phone and TV builds read, so one
// `-PsiloVersionName=…` stamps all three.
val kidsVersionName = providers
    .gradleProperty("siloVersionName")
    .orElse(providers.environmentVariable("SILO_VERSION_NAME"))
    // androidKidsApp/VERSION holds the kids version; the release workflow
    // publishes kids-v<VERSION> when no such release exists yet.
    .orElse(providers.fileContents(layout.projectDirectory.file("VERSION")).asText.map { it.trim() })
    .orElse("0.0.0")

val kidsBuildNumber = providers
    .gradleProperty("siloBuildNumber")
    .orElse(providers.environmentVariable("SILO_BUILD_NUMBER"))
    .map { value ->
        val build = value.toIntOrNull() ?: error("siloBuildNumber must be an integer.")
        require(build in 0..999) { "siloBuildNumber must be between 0 and 999." }
        build.toString()
    }
    .orElse("0")

val kidsUpdateRepo = providers
    .gradleProperty("siloKidsUpdateRepo")
    .orElse("sysmoon14/silo-android")

val kidsVersionCode = providers
    .gradleProperty("siloVersionCode")
    .orElse(providers.environmentVariable("SILO_VERSION_CODE"))
    .map { value ->
        val code = value.toIntOrNull() ?: error("siloVersionCode must be an integer.")
        require(code > 0) { "siloVersionCode must be positive." }
        code
    }
    .orElse(1)

android {
    namespace = "org.siloserver.silo.kids"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }
    // The Kotlin Multiplatform folder names, kept as the other apps keep theirs.
    sourceSets {
        getByName("main").setRoot("src/androidMain")
        getByName("test").setRoot("src/androidUnitTest")
    }
    defaultConfig {
        // Not org.siloserver.silo: this app installs beside the phone app and
        // is not part of its store listing.
        applicationId = "org.siloserver.silo.kids"
        minSdk = 24
        targetSdk = 36
        versionCode = kidsVersionCode.get()
        versionName = kidsVersionName.get()
        buildConfigField("String", "BUILD_NUMBER", "\"${kidsBuildNumber.get()}\"")
        // Where the grown-ups page looks for new versions: GitHub releases
        // tagged kids-vX.Y.Z with a silo-kids-X.Y.Z-CODE.apk attached.
        buildConfigField("String", "UPDATE_REPO", "\"${kidsUpdateRepo.get()}\"")
        // Fire tablets are ARM. Leaving out the emulator-only x86 copies of the
        // native libraries keeps the download for an update about a third smaller.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Same environment variables as the phone and TV builds. Without them a
    // release build is debug-signed only when explicitly opted in.
    val allowDebugReleaseSigning = providers
        .gradleProperty("allowDebugReleaseSigning")
        .orElse(providers.environmentVariable("ALLOW_DEBUG_RELEASE_SIGNING"))
        .map(String::toBoolean)
        .getOrElse(false)
    val releaseKeystorePath = providers.environmentVariable("SILO_RELEASE_KEYSTORE").orNull
    val hasReleaseSigning = !releaseKeystorePath.isNullOrBlank()
    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = providers.environmentVariable("SILO_RELEASE_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("SILO_RELEASE_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("SILO_RELEASE_KEY_PASSWORD").orNull
                    ?.takeIf { it.isNotBlank() }
                    ?: providers.environmentVariable("SILO_RELEASE_KEYSTORE_PASSWORD").orNull
            }
        }
    }
    buildTypes {
        debug {
            buildConfigField("String", "RELEASE_CHANNEL", "\"dev\"")
            // Signed like the release build when a keystore is given, so a
            // debug build installs over a release build and keeps its set-up.
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        release {
            buildConfigField("String", "RELEASE_CHANNEL", "\"sideload\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                rootProject.file("proguard-rules.pro"),
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            } else if (allowDebugReleaseSigning) {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
        isCoreLibraryDesugaringEnabled = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            // SetupScreensTest saves a picture of each screen; Robolectric
            // only draws Compose faithfully through its hardware renderer.
            all { it.systemProperty("robolectric.pixelCopyRenderMode", "hardware") }
        }
    }
    packaging {
        resources {
            // BouncyCastle (via android-shared's LAN pairing) and jspecify each
            // ship this OSGi stub; drop the duplicates so the APK packages.
            excludes += "/META-INF/versions/*/OSGI-INF/MANIFEST.MF"
            // Bouncy Castle's three modules each ship a license file; keep them all, as the phone and TV apps do.
            merges += "/META-INF/LICENSE.md"
        }
    }
    lint {
        checkDependencies = true
        baseline = file("lint-baseline.xml")
        lintConfig = rootProject.file("lint.xml")
        abortOnError = true
        fatal += setOf("NewApi", "InlinedApi")
        // As in the phone and TV apps: shared translations arrive per language
        // and fall back to English at runtime.
        disable += "MissingTranslation"
        checkReleaseBuilds = true
    }
}

// Tests run against the debug build only, as the phone app's do.
androidComponents {
    beforeVariants(selector().withBuildType("release")) { variant ->
        (variant as HasHostTestsBuilder)
            .hostTests[HostTestBuilder.UNIT_TEST_TYPE]
            ?.enable = false
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":android-shared"))
    implementation(libs.kotlinx.serialization.json)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.ui)
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.process)
    implementation(libs.navigation.compose)
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.zxing.core)
    implementation(libs.ktor.client.core)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
    implementation(libs.media3.common.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime.ktx)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    // createComposeRule launches a ComponentActivity declared by this manifest.
    debugImplementation(platform(libs.compose.bom))
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(kotlin("test"))
    testImplementation(kotlin("test-junit"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}
