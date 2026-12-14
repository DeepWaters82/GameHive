import java.util.Properties

plugins {
  id("com.android.application")
}

// Clé de publication facultative, hors du projet : %USERPROFILE%\.android-keys\gameshive.properties
// (storeFile, storePassword, keyAlias, keyPassword). Sans elle, APK signé avec la clé de débogage.
val signingFile = File(System.getProperty("user.home"), ".android-keys/gameshive.properties")
val signing = Properties().apply { if (signingFile.isFile) signingFile.inputStream().use { load(it) } }
val hasKey = signing.getProperty("storeFile")?.let { File(it).isFile } == true
if (!hasKey) logger.warn("Game Hive : pas de clé de publication (${signingFile.path}), APK signé avec la clé de débogage")

android {
  namespace = "io.github.deepwaters82.gameshive"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "io.github.deepwaters82.gameshive"
    minSdk = 29
    targetSdk = 36
    versionCode = 2
    versionName = "0.2.0"
  }

  signingConfigs {
    if (hasKey) create("hive") {
      storeFile = File(signing.getProperty("storeFile"))
      storePassword = signing.getProperty("storePassword")
      keyAlias = signing.getProperty("keyAlias")
      keyPassword = signing.getProperty("keyPassword")
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.findByName("hive") ?: signingConfigs.getByName("debug")
    }
    debug {
      signingConfigs.findByName("hive")?.let { signingConfig = it }
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    buildConfig = false
    resValues = false
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }

  packaging {
    resources.excludes += setOf("META-INF/**", "kotlin/**", "DebugProbesKt.bin")
  }
}
