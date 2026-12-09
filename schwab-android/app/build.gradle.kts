plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android { namespace = "com.example.schwabpro"; compileSdk = 35
 defaultConfig { applicationId = "com.example.schwabpro"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "0.1" }
 buildFeatures { compose = true }
}
dependencies { implementation(platform("androidx.compose:compose-bom:2024.12.01")); implementation("androidx.activity:activity-compose:1.10.0"); implementation("androidx.compose.material3:material3"); implementation("androidx.compose.foundation:foundation") }
