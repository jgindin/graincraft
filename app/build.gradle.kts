import java.util.Properties
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
  alias(libs.plugins.kotlinMultiplatform)
  alias(libs.plugins.kotlinSerialization)
  alias(libs.plugins.jetbrainsCompose)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.roborazzi)
}

val versionName: String =
  Properties()
    .apply { rootProject.file("version.properties").inputStream().use { load(it) } }
    .getProperty("versionName") ?: error("versionName missing from version.properties")

// AppInfo.VERSION, so the About section shows the version from version.properties.
val generateAppInfo =
  tasks.register("generateAppInfo") {
    val version = versionName
    val outDir = layout.buildDirectory.dir("generated/appInfo/kotlin")
    inputs.property("version", version)
    outputs.dir(outDir)
    doLast {
      val file = outDir.get().file("com/jaygindin/graincraft/app/AppInfo.kt").asFile
      file.parentFile.mkdirs()
      file.writeText(
        """
        |package com.jaygindin.graincraft.app
        |
        |/** Generated from version.properties by the build. */
        |object AppInfo {
        |  const val VERSION = "$version"
        |}
        |"""
          .trimMargin(),
      )
    }
  }

kotlin {
  jvmToolchain(libs.versions.java.get().toInt())
  jvm("desktop")

  sourceSets {
    commonMain { kotlin.srcDir(generateAppInfo) }
    commonMain.dependencies {
      implementation(project(":core"))
      implementation(compose.runtime)
      implementation(compose.foundation)
      implementation(compose.material3)
      implementation(compose.ui)
      implementation(compose.components.resources)
      implementation(libs.androidx.lifecycle.viewmodel.compose)
      implementation(libs.kotlinx.coroutines.core)
      implementation(libs.kotlinx.serialization.json)
      implementation(libs.filekit.dialogs.compose)
    }
    named("desktopMain") {
      dependencies {
        implementation(compose.desktop.currentOs)
        implementation(libs.kotlinx.coroutines.swing)
      }
    }
    named("desktopTest") {
      dependencies {
        implementation(kotlin("test"))
        implementation(compose.desktop.uiTestJUnit4)
        implementation(compose.desktop.currentOs)
        implementation(libs.roborazzi.compose.desktop)
        implementation(libs.kotlinx.coroutines.test)
      }
    }
  }
}

roborazzi { outputDir.set(file("screenshots")) }

compose.desktop {
  application {
    mainClass = "com.jaygindin.graincraft.app.MainKt"
    // Run and package with the build's Java toolchain rather than the JDK Gradle runs on, which
    // can be older than the class files.
    javaHome =
      javaToolchains
        .launcherFor { languageVersion = JavaLanguageVersion.of(libs.versions.java.get()) }
        .get()
        .metadata
        .installationPath
        .asFile
        .absolutePath
    nativeDistributions {
      targetFormats(TargetFormat.Deb, TargetFormat.Msi)
      // The launcher and menu entry name; the Debian package keeps a lower-case name below.
      packageName = "GrainCraft Studio"
      // Compose's Windows rule caps MINOR at 255, so the version moves to 1.0 before it would
      // reach 0.256.
      packageVersion = "$versionName.0"
      description = "Design end-grain and edge-grain cutting boards and print a shop packet."
      vendor = "Jay R. Gindin"
      linux {
        packageName = "graincraft-studio"
        debMaintainer = "Jay R. Gindin"
        menuGroup = "Graphics"
        appCategory = "Graphics"
        shortcut = true
        // An end-grain checker block, rendered once from a small Skia drawing. The window
        // icon is this same file, as a compose resource.
        iconFile.set(
          project.file("src/commonMain/composeResources/drawable/graincraft_studio.png"),
        )
      }
      windows {
        // Per user: no administrator prompt, and the app lives under the user's profile.
        perUserInstall = true
        // The fixed id is what lets a newer MSI replace the older install in place instead of
        // sitting beside it. It must never change.
        upgradeUuid = "4ca8c394-91d2-4154-985a-612182b201ef"
        menu = true
        menuGroup = "GrainCraft Studio"
        shortcut = true
        // The installer is a wizard: it asks where to install (a per-user folder by default),
        // whether to add the shortcuts, and ends on a Finish page, so a user can see it worked.
        dirChooser = true
        // The same checker block as the .deb and the window icon, as a multi-size .ico.
        iconFile.set(project.file("src/desktopMain/packaging/graincraft_studio.ico"))
      }
    }
  }
}

// Compose has no setting for jpackage's shortcut question, so it goes in as an extra argument.
tasks
  .withType<org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask>()
  .matching { it.name == "packageMsi" }
  .configureEach { freeArgs.add("--win-shortcut-prompt") }
