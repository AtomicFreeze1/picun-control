import java.util.Properties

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
    versionCode = 4
    versionName = "1.3"
  }

  // Two distributions from one source tree:
  //  - github: built-in updater (INTERNET only for GitHub release checks and downloads)
  //  - fdroid: no updater and no network permission; F-Droid delivers updates itself
  flavorDimensions += "distribution"
  productFlavors {
    create("github") {
      dimension = "distribution"
      buildConfigField("String", "UPDATE_REPO", "\"AtomicFreeze1/picun-control\"")
    }
    create("fdroid") {
      dimension = "distribution"
    }
  }

  // Release signing with the developer's own key, read from a local, git-ignored
  // `keystore.properties` in the project root (see README > Release signing).
  // Without that file the release build stays unsigned, which is what F-Droid expects:
  // F-Droid builds from source and signs with its own key.
  val keystoreProps = rootProject.file("keystore.properties")
  val releaseSigning = if (keystoreProps.exists()) {
    val props = Properties().apply { keystoreProps.inputStream().use { load(it) } }
    signingConfigs.create("release") {
      storeFile = rootProject.file(props.getProperty("storeFile"))
      storePassword = props.getProperty("storePassword")
      keyAlias = props.getProperty("keyAlias")
      keyPassword = props.getProperty("keyPassword")
    }
  } else {
    null
  }

  buildTypes {
    release {
      // R8 shrinks the Compose/icon/serialization code to a fraction of the debug size.
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      if (releaseSigning != null) signingConfig = releaseSigning
    }
  }

  // F-Droid: no Google-signed dependency metadata block in the APK (it breaks
  // reproducible builds and is flagged by F-Droid's scanner).
  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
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
