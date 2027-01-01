plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.mosi.snapforge"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.mosi.snapforge"
        minSdk = 26
        targetSdk = 36
        versionCode = 17
        versionName = "13.0.0"
    }

    // The bundled Python/yt-dlp/FFmpeg native libraries exist for all
    // four ABIs; per-ABI splits keep each download small, plus a
    // universal APK that runs everywhere.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    buildTypes {
        release {
            // v5: R8 + resource shrinking on. Safe keep rules for
            // youtubedl-android/Jackson live in proguard-rules.pro;
            // the release APK still needs a phone test (see review).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        // youtubedl-android executes its bundled python/yt-dlp/ffmpeg
        // from nativeLibraryDir, so the native libs must be extracted
        // on install (extractNativeLibs=true in the manifest).
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.activity.ktx)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.coil.compose)
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)
    testImplementation(libs.junit)
}

// Per-ABI versionCode offsets so splits never collide.
val abiVersionCodes = mapOf(
    "armeabi-v7a" to 1,
    "arm64-v8a" to 2,
    "x86" to 3,
    "x86_64" to 4,
)
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters
                .find { it.filterType == com.android.build.api.variant.FilterConfiguration.FilterType.ABI }
                ?.identifier
            val offset = abiVersionCodes[abi] ?: 0
            output.versionCode.set((output.versionCode.get() ?: 0) * 10 + offset)
        }
    }
}

// v8 opt-in: precompile the bundled yt-dlp zipapp with .pyc files so
// zipimport skips recompiling ~1047 modules on every invocation.
// NOT wired into the default build: the .pyc magic must match the
// Python bundled in youtubedl-android (verify from a built APK's
// libpython.zip.so: lib/python3.X/), and it adds ~5.5 MB per split.
// Run with the matching interpreter, e.g.:
//   ./gradlew :app:precompileYtdlp -PytdlpPython=3.11
// (with python3.11 first on PATH). See tools/precompile_ytdlp.py.
tasks.register<Exec>("precompileYtdlp") {
    group = "build"
    description = "Precompiles res/raw/ytdlp zipapp with .pyc (opt-in, see tools/precompile_ytdlp.py)"
    workingDir = rootProject.projectDir
    val expectPython = providers.gradleProperty("ytdlpPython").orNull
    commandLine(
        buildList {
            add("python3")
            add(rootProject.file("tools/precompile_ytdlp.py").absolutePath)
            add("--in-place")
            if (expectPython != null) {
                add("--expect-python")
                add(expectPython)
            }
        }
    )
}
