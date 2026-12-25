plugins {
  alias(libs.plugins.kotlinMultiplatform)
  alias(libs.plugins.testballoon)
  alias(libs.plugins.androidKotlinMultiplatformLibrary)
}

kotlin {
  androidLibrary {
    namespace = "ee.schimke.cadence.wearcontract"
    compileSdk {
      version = release(libs.versions.android.compileSdk.get().toInt()) { minorApiLevel = 2 }
    }
    minSdk = libs.versions.android.minSdk.get().toInt()
  }

  jvm("desktop")

  sourceSets {
    commonMain.dependencies { implementation(project(":rcsp")) }
    commonTest.dependencies { implementation(libs.kotlin.test) }
  }
}
