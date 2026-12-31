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

/**
 * The number Android compares to tell an update from an older version: 0.95 is 95 and 1.0 is 1000.
 */
fun versionCodeOf(version: String): Int {
  val (major, minor) =
    Regex("""(\d+)\.(\d{1,3})""").matchEntire(version)?.destructured
      ?: error("versionName must look like 0.95, with a minor version up to 999: $version")
  return major.toInt() * 1000 + minor.toInt()
}

/** A signing property from ~/.gradle/gradle.properties, shared with the owner's other apps. */
fun signing(name: String): String? =
  providers.gradleProperty("gindin.signing.$name").orNull?.ifBlank { null }

// The owner's keystore is never in the repository. Its key is the upload key: Google Play knows a
// release bundle by it, and then signs what people install with a key that Google keeps. So Google
// sign-in has to know both fingerprints, this key's for test builds and Google's for the app from
// Play, and neither of those installs over the other. Without the keystore a test build has
// Android's debug key, and there is no release build, so nobody mistakes an unsigned one for a
// release.
val ownKeystore: String? = signing("storeFile")

android {
  namespace = "com.gindin.graincraft"
  compileSdk {
    version =
      release(libs.versions.android.compileSdk.get().toInt()) {
        minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
      }
  }

  defaultConfig {
    // Android identifies the app by this, so it can never change once a release is out.
    applicationId = "com.gindin.graincraft"
    minSdk = libs.versions.android.minSdk.get().toInt()
    targetSdk = libs.versions.android.targetSdk.get().toInt()
    versionName = appVersion
    versionCode = versionCodeOf(appVersion)
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  if (ownKeystore != null) {
    val own =
      signingConfigs.create("own") {
        storeFile = file(ownKeystore)
        storePassword = signing("storePassword")
        keyAlias = "graincraft"
        keyPassword = signing("keyPassword")
      }
    for (type in listOf("debug", "release")) buildTypes.getByName(type).signingConfig = own
  }

  buildTypes.getByName("release") {
    isMinifyEnabled = true
    isShrinkResources = true
    proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
  }

  // The emulator tests run in an app of their own: Android's test runner uninstalls the app it
  // tests, which on a phone in use would erase its boards and rack. It is shrunk as the release is,
  // so code that R8 wrongly removes fails a test, and keeps only what the tests themselves call.
  buildTypes.create("uiTest") {
    initWith(buildTypes.getByName("release"))
    applicationIdSuffix = ".uitest"
    signingConfig = buildTypes.getByName("debug").signingConfig
    matchingFallbacks += "release"
    proguardFile("proguard-androidTest-app.pro")
    testProguardFile("proguard-androidTest.pro")
  }
  testBuildType = "uiTest"
  // An image with Google's apps has the print screen that the smaller test images leave out.
  testOptions.managedDevices.localDevices.create("phone") {
    device = "Pixel 6"
    apiLevel = 34
    // Without Google's apps: they update themselves just after the start, and Android then closes
    // the app under test along with Google Play services.
    systemImageSource = "aosp"
    testedAbi = "x86_64"
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

androidComponents {
  beforeVariants(selector().withBuildType("release")) { it.enable = ownKeystore != null }
}

val checkVersionCode by tasks.registering {
  description = "Checks how versionCode is worked out from versionName."
  doLast {
    for ((name, code) in listOf("0.95" to 95, "0.119" to 119, "1.0" to 1000, "1.12" to 1012)) {
      check(versionCodeOf(name) == code) { "$name gives ${versionCodeOf(name)}, not $code" }
    }
    check(runCatching { versionCodeOf("1.1000") }.isFailure) { "1.1000 would be 2.0's code" }
  }
}

tasks.named("preBuild") { dependsOn(checkVersionCode) }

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
  androidTestImplementation(project(":core"))
  androidTestImplementation(libs.androidx.test.espresso.intents)
  androidTestImplementation(libs.androidx.test.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.uiautomator)
  androidTestImplementation(libs.compose.ui.test.junit4)
}
