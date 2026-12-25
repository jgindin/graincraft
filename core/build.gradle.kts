import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.androidMultiplatformLibrary)
  alias(libs.plugins.kotlinMultiplatform)
  alias(libs.plugins.kotlinSerialization)
  alias(libs.plugins.kover)
}

kotlin {
  jvmToolchain(libs.versions.java.get().toInt())
  jvm()
  android {
    namespace = "com.jaygindin.graincraft.core"
    compileSdk {
      version =
        release(libs.versions.android.compileSdk.get().toInt()) {
          minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }
    minSdk = libs.versions.android.minSdk.get().toInt()
    // Android's tools do not read class files as new as the desktop's Java.
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
  }
  wasmJs { nodejs() }

  sourceSets {
    commonMain.dependencies { implementation(libs.kotlinx.serialization.json) }
    commonTest.dependencies { implementation(libs.kotlin.test) }
  }
}

kover { reports { verify { rule { minBound(85) } } } }
