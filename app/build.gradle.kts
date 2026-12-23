plugins {
  id("com.android.application") version "8.7.3"
  id("org.jetbrains.kotlin.android") version "2.0.21"
  id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}
android {
  namespace = "com.coolgits"; compileSdk = 35
  defaultConfig { applicationId = "com.coolgits"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "0.1" }
  buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("debug") } }
  lint { checkReleaseBuilds = false }
  buildFeatures { compose = true }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
}
dependencies {
  implementation(platform("androidx.compose:compose-bom:2024.12.01"))
  implementation("androidx.compose.material3:material3")
  implementation("androidx.compose.material:material-icons-extended")
  implementation("androidx.activity:activity-compose:1.9.3")
  implementation("androidx.security:security-crypto:1.1.0")
  implementation("com.squareup.okhttp3:okhttp:4.12.0")
  implementation("io.coil-kt:coil-compose:2.7.0")
}
