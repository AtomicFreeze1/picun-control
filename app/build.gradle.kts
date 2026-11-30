plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

android {
  namespace = "io.github.picuncontrol"
  compileSdk = 37
  defaultConfig {
    applicationId = "io.github.picuncontrol"
    minSdk = 26
    targetSdk = 37
    versionCode = 3
    versionName = "1.2"
  }

  buildTypes {
    release {
      // R8 shrinks the Compose/icon/serialization code to a fraction of the debug size.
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
    aidl = false
    buildConfig = true
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)

  // Android / lifecycle
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose UI
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.material3)
  // Rounded icon set for the glass UI (includes the core icons); R8 strips unused icons.
  implementation(libs.androidx.compose.material.icons.extended)

  // Bundled model catalogue (JSON asset)
  implementation(libs.kotlinx.serialization.json)

  // JVM unit tests (protocol, parsers, catalogue, EQ maths)
  testImplementation(libs.junit)
}
