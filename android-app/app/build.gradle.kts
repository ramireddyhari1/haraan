import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.services)
}

// Release signing config, loaded from the git-ignored keystore.properties (see that
// file). Absent on machines that only build debug, so guard every use on its presence —
// a debug-only build must still work without the keystore.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

android {
    namespace = "com.haraan.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.haraan.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 114
        versionName = "1.0.113"
        // Without this, `connectedDebugAndroidTest` builds the androidTest APK and then runs
        // nothing — the androidTest deps below are inert until a runner is named.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Points at the deployed server over HTTPS (nginx TLS -> Laravel) for production.
        // For local dev in debug builds, defaults to http://127.0.0.1:8000 + adb reverse.
        buildConfigField("String", "API_BASE_URL", "\"https://haraan.app\"")
        // Demo District/State boards for checking the UI. OFF unless built with
        // -PdemoBoards=true: the public APK is a debug build, so BuildConfig.DEBUG alone
        // would have shown invented players to everyone.
        buildConfigField("boolean", "DEMO_BOARDS", (project.findProperty("demoBoards") ?: "false").toString())
        // Google Sign-In: the OAuth **Web application** client ID (serverClientId) from the
        // Google Cloud Console. The backend uses the same value as the token audience. Empty
        // until configured — the "Continue with Google" button hides itself when blank.
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${project.findProperty("GOOGLE_WEB_CLIENT_ID") ?: ""}\"")
        // Google Maps key for the event-detail venue map preview (Static Maps + Geocoding).
        // Blank hides the map card gracefully.
        buildConfigField("String", "GOOGLE_MAPS_API_KEY", "\"${project.findProperty("GOOGLE_MAPS_API_KEY") ?: ""}\"")
        // AdMob app ID for opted-in rewarded videos (post-match rewards). Google requires it in
        // the manifest, so it can't come from /control; the ad UNIT is server-configured. Defaults
        // to Google's public TEST app ID — set ADMOB_APP_ID in gradle.properties for release.
        manifestPlaceholders["admobAppId"] = project.findProperty("ADMOB_APP_ID") ?: "ca-app-pub-3940256099942544~3347511713"
    }

    signingConfigs {
        create("release") {
            if (keystorePropsFile.exists()) {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", "\"${project.findProperty("DEV_API_BASE_URL") ?: "https://haraan.app"}\"")
        }
        release {
            // -PRELEASE_API_BASE_URL=http://127.0.0.1:8000 tests a release-signed build on a phone
            // against a local server (over `adb reverse`) without uninstalling the Play install.
            // Never set it for a build that is uploaded.
            buildConfigField("String", "API_BASE_URL", "\"${project.findProperty("RELEASE_API_BASE_URL") ?: "https://haraan.app"}\"")
            // R8 is OFF for now (2026-12-19). It was on for 1.0.109 (110), but R8 broke the
            // tracking code there (PitchGround VerifyError) and Play's "0% DEX obfuscation"
            // notice isn't due until Feb 2027. To turn it back on: set this true, keep the rules
            // in proguard-rules.pro, and smoke-test a release build on a phone (Bowling
            // sessions camera included) before uploading. Resource shrinking stays OFF:
            // badge/medal art is looked up by name with getIdentifier().
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Sign with the release key when the keystore is present (Play upload). Without
            // it the release build is unsigned — fine for local checks, rejected by Play.
            if (keystorePropsFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
      compose = true
      aidl = false
      buildConfig = true
      shaders = false
    }

    packaging {
      resources {
        excludes += "/META-INF/{AL2.0,LGPL2.1}"
      }
    }

    /*
     * ABI SPLITS — forced by OpenCV.
     *
     * The OpenCV Android AAR is about 112MB because it carries a native library for four
     * architectures. Packaged universally on top of a 44.5MB app, every phone in India
     * would download three architectures it can never execute.
     *
     * Splitting produces one APK per ABI, so a device fetches only its own slice. Play
     * serves the right one automatically from an AAB; for sideloading and CI the universal
     * APK is still built, and it is the big one by design.
     *
     * x86_64 is here for the emulator, not for phones — dropping it would make the whole
     * vision pipeline untestable on a development machine.
     */
    splits {
      abi {
        isEnable = true
        reset()
        include("arm64-v8a", "armeabi-v7a", "x86_64")
        isUniversalApk = true
      }
    }
}

kotlin {
    jvmToolchain(17)
}

/*
 * THE AI RUNTIME'S x86_64 LIBRARY STAYS OUT OF RELEASE BUILDS (2026-12-19).
 *
 * LiteRT 1.0.1 ships lib/x86_64/libtensorflowlite_jni.so with 4 KB-aligned segments, and Play
 * refuses a bundle whose 64-bit libraries do not support 16 KB pages (it blocked build 82 for
 * the same reason, 2026-11-29). Phones are arm64, whose copy is aligned. On an x86_64 device
 * (emulators, a few Chromebooks) the detector then fails to load — BallCheck.sync catches it —
 * and tracking runs motion-only, as before the AI. Debug builds keep it for the emulator.
 * Drop this once a LiteRT release aligns its x86_64 library.
 */
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.packaging.jniLibs.excludes.add("lib/x86_64/libtensorflowlite_jni.so")
    }
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  // Backports the Android 12 splash-screen API to minSdk, so the branded launch
  // moment is identical on every device instead of only on 12+.
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Fused location (fresh GPS fix instead of the flaky LocationManager last-known)
  implementation("com.google.android.gms:play-services-location:21.3.0")
  // In-app updates for phones that installed from Google Play (appupdate/PlayStoreTransport).
  implementation("com.google.android.play:app-update-ktx:2.1.0")

  // Google code scanner — the ActionBoard Join sheet's "Scan QR". Runs in Play services'
  // own UI, so the app needs no CAMERA permission for it.
  implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

  // "Continue with Google" — Credential Manager + Sign in with Google
  implementation("androidx.credentials:credentials:1.3.0")
  implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
  implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

  // Razorpay Standard Checkout (native) — opens the payment sheet; the host Activity
  // receives the result via PaymentResultWithDataListener.
  implementation("com.razorpay:checkout:1.6.40")

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.coil.compose)
  implementation(libs.coil.video)
  // QR code generation (attendee ticket QRs, and the match-device pairing code)
  implementation("com.google.zxing:core:3.5.3")

  /*
   * OpenCV — classical computer vision for ball tracking, at capture time.
   *
   * Chosen over MLKit/TFLite because no trained cricket-ball model exists to run on them,
   * and classical motion detection needs no training data at all. The cost is size: this
   * is by far the largest dependency in the app, which is why ABI splits above are not
   * optional.
   *
   * Nothing outside com.haraan.app.vision may import org.opencv. The engine sits behind
   * CricketVisionEngine so this can be swapped for a trained detector later without
   * touching the delivery pipeline.
   */
  implementation("org.opencv:opencv:4.12.0")

  // ML Kit Pose Detection (fast real-time on-device skeleton tracking)
  implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
  // Face finder for framing player photos (MVP award cards, star tiles). The Play-services
  // build: the model comes with Google Play services, so it adds next to nothing to the APK.
  implementation("com.google.android.gms:play-services-mlkit-face-detection:17.1.0")

  // The trained ball detector (scripts/ball-detector) and its runtime, in every build since
  // 2026-12-19: release builds run the AI ball tracker unless /control's "ai_ball_tracking"
  // flag is switched off (BallCheck.isOn).
  implementation("com.google.ai.edge.litert:litert:1.0.1")

  // CameraX — a paired phone acting as a match camera records short clips around a
  // delivery. video + view only; no image analysis pipeline is pulled in, because
  // nothing on-device is analysing frames.
  implementation("androidx.camera:camera-core:1.4.2")
  implementation("androidx.camera:camera-camera2:1.4.2")
  implementation("androidx.camera:camera-lifecycle:1.4.2")
  implementation("androidx.camera:camera-video:1.4.2")
  implementation("androidx.camera:camera-view:1.4.2")
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  /*
   * A real org.json on the unit-test classpath.
   *
   * Android's android.jar ships STUBS: every org.json method throws
   * "not mocked" under a plain JVM test. The session/export layer is deliberately
   * Android-free so it can be tested off-device — and it serialises JSON — so without
   * this the only tests that can run for the vision package are the ones that do not
   * touch its output, which is most of what matters.
   *
   * Test scope only; the app itself uses the platform implementation at runtime.
   */
  testImplementation("org.json:json:20240303")
  testImplementation(libs.kotlinx.coroutines.test)
  /*
   * OpenCV with DESKTOP natives, for the unit tests only.
   *
   * The Android AAR carries .so files for phones and nothing a JVM on a laptop can load,
   * so until now every test of the stump detector stopped at the pure-Kotlin half and the
   * whole-frame search — the very first thing that runs when the camera opens — was never
   * exercised off a device. This jar bundles Windows/Linux/macOS natives exporting the same
   * org.opencv JNI entry points the detector calls (threshold, morphology, contours,
   * resize, rotate), so OpenCvStumpDetector runs unchanged on synthetic frames in a test.
   * Test scope only; the app ships the AAR.
   */
  testImplementation("org.openpnp:opencv:4.9.0-0")

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)

  // Navigation
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)
  // Security crypto for EncryptedSharedPreferences
  implementation("androidx.security:security-crypto:1.1.0")
  // WebSocket client for realtime content updates (Reverb / Pusher protocol)
  implementation("com.squareup.okhttp3:okhttp:4.12.0")
  // Live commentary: the scorer's voice to everyone on the match screen (WebRTC via LiveKit).
  implementation("io.livekit:livekit-android:2.10.0")
  // YouTube Live: the phone streams camera + mic straight to the scorer's YouTube channel over
  // RTMPS (RootEncoder, Apache-2.0); viewers watch it in the match screen (IFrame player).
  // Connecting the channel uses Google's AuthorizationClient from play-services-auth.
  implementation("com.github.pedroSG94.RootEncoder:library:2.6.1")
  implementation("com.pierfrancescosoffritti.androidyoutubeplayer:core:13.0.0")
  implementation("com.google.android.gms:play-services-auth:21.3.0")
  // Typed HTTP for new endpoints (first: campaign section themes). Rides the same OkHttp
  // as the realtime socket; kotlinx-serialization because the plugin is already applied.
  implementation(libs.retrofit)
  implementation(libs.retrofit.converter.kotlinx.serialization)
  implementation(libs.kotlinx.serialization.json)
  // Durable, main-safe cache for server-driven UI state that must survive a cold start offline.
  implementation(libs.androidx.datastore.preferences)
  // Animated campaign decorations (lights, garlands) uploaded as Lottie .json from /control.
  implementation(libs.lottie.compose)
  // Rewarded videos a player CHOOSES to watch to unlock a post-match reward. Verified by
  // Google's server-side callback, never by the app. Initialised lazily on the first tap —
  // never at launch, and never for members whose plan has no ads.
  implementation("com.google.android.gms:play-services-ads:24.4.0")
  // Consent (UMP) before the first ad request.
  implementation("com.google.android.ump:user-messaging-platform:3.2.0")

  // Firebase — BoM keeps product versions aligned; add products without pinning versions.
  // Cloud Messaging (FCM) powers push notifications (see the notifications inbox work).
  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.messaging)
  // Phone-number sign-in (SMS OTP), matching the website's login options.
  implementation(libs.firebase.auth)
}
