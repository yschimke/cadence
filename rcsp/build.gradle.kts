plugins {
  alias(libs.plugins.kotlinMultiplatform)
  alias(libs.plugins.testballoon)
  alias(libs.plugins.androidKotlinMultiplatformLibrary)
  `maven-publish`
}

group = "ee.schimke.cadence"

version = "0.1.0-SNAPSHOT"

kotlin {
  androidLibrary {
    namespace = "ee.schimke.rcsp"
    compileSdk {
      version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = 2 }
    }
    minSdk = libs.versions.android.minSdk.get().toInt()
  }

  jvm("desktop")

  sourceSets {
    commonMain.dependencies { implementation(libs.kotlinx.coroutines.core) }
    commonTest.dependencies { implementation(libs.kotlin.test) }
  }
}
