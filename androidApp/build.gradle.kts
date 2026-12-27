import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.compose.compiler)
}

val appVersion: String =
  Properties()
    .apply { rootProject.file("version.properties").inputStream().use { load(it) } }
    .getProperty("versionName") ?: error("versionName missing from version.properties")

android {
  namespace = "com.jaygindin.graincraft"
  compileSdk {
    version =
      release(libs.versions.android.compileSdk.get().toInt()) {
        minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
      }
  }

  defaultConfig {
    // Android identifies the app by this, so it can never change once a release is out.
    applicationId = "com.jaygindin.graincraft"
    minSdk = libs.versions.android.minSdk.get().toInt()
    targetSdk = libs.versions.android.targetSdk.get().toInt()
    versionName = appVersion
    versionCode = 1
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

kotlin {
  jvmToolchain(libs.versions.java.get().toInt())
  compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

dependencies {
  implementation(project(":app"))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.process)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.filekit.dialogs.compose)
}
