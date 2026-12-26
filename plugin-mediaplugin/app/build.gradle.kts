plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
}

android {
  namespace = "video.music.player.mediaplugin"
  compileSdk = 36

  defaultConfig {
    applicationId = "video.music.player.mediaplugin"
    minSdk = 26
    targetSdk = 36
    versionCode = 1
    versionName = "1.0.0"

    ndk {
      abiFilters += listOf("arm64-v8a")
    }
  }

  buildTypes {
    debug {
      applicationIdSuffix = ".debug"
    }
    release {
      isMinifyEnabled = false
      // IMPORTANT: Sign with the exact same keystore as HorizonPlayer so
      // SHA-256 signature verification succeeds in MediaExtractorPluginClient.
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  kotlinOptions {
    jvmTarget = "17"
  }

  packaging {
    jniLibs {
      useLegacyPackaging = true
    }
  }
}

dependencies {
  implementation("io.github.junkfood02.youtubedl-android:library:0.17.4")
  implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.17.4")
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
}
