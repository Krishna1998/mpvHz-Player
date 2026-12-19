plugins {
  id("com.android.library")
}

android {
  namespace = "com.decent.usbaudio"
  compileSdk = 37
  ndkVersion = "28.0.13004108"

  defaultConfig {
    minSdk = 26
    externalNativeBuild { cmake { cppFlags("-fno-fast-math") } }
  }

  externalNativeBuild {
    cmake { path("src/main/jni/CMakeLists.txt") }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

kotlin {
  compilerOptions {
    jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
}
