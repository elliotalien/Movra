import java.util.Properties

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val apiIdValue = localProps.getProperty("api.id", "0")
val apiHashValue = localProps.getProperty("api.hash", "")
val hasSigning = localProps.getProperty("signing.storeFile") != null

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.movra.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.movra.android"
        minSdk = 29
        targetSdk = 35
        versionCode = 18
        versionName = "2.2.16"

        buildConfigField("int", "API_ID", apiIdValue)
        buildConfigField("String", "API_HASH", "\"$apiHashValue\"")
    }

    signingConfigs {
        if (hasSigning) {
            create("release") {
                storeFile = file(localProps.getProperty("signing.storeFile") ?: "")
                storePassword = localProps.getProperty("signing.storePassword")
                keyAlias = localProps.getProperty("signing.keyAlias")
                keyPassword = localProps.getProperty("signing.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasSigning) {
                signingConfig = signingConfigs.getByName("release")
            } else {
                signingConfig = signingConfigs.getByName("debug")
            }
            ndk {
                abiFilters.addAll(listOf("arm64-v8a"))
            }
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
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    // Renders Telegram's animated TGS (gzipped Lottie) stickers
    implementation("com.airbnb.android:lottie-compose:6.6.2")
    // Pinned prebuilt TDLib (1.8.72) from Maven Central; see gradle/tdlib.version
    implementation("io.github.tdlib-android:core:0.1.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    // In-process video decoding/playback (MediaCodec + AudioTrack). Avoids the
    // phone's shared MediaPlayerService, which can wedge after MediaPlayer
    // release and make videos freeze or play silently in other apps too.
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-datasource:1.5.1")
    // Image memory + disk caching, preview reuse and safe eviction.
    implementation("io.coil-kt:coil-compose:2.7.0")
    // Scheduled temporary-cache maintenance.
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
