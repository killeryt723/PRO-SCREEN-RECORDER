plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The owner's name and logo, saved by the admin app. Without them the app keeps its own.
val brandName = rootProject.file("branding/name.txt").takeIf { it.exists() }?.readText()
    ?.filterNot { it in "<>&\"'@?\\\n\r{}$" }?.trim()?.take(30)?.takeIf { it.isNotEmpty() } ?: "Pro Screen Recorder"
val brandLogo = rootProject.file("branding/res/drawable-nodpi/brand_logo.png").exists()

android {
    namespace = "com.proscreenrecorder"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.proscreenrecorder"
        minSdk = 29
        targetSdk = 36
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = System.getenv("APP_VERSION") ?: "0.4.0-experimental"
        manifestPlaceholders["appName"] = brandName
        buildConfigField("String", "APP_NAME", "\"$brandName\"")
        manifestPlaceholders["appIcon"] = if (brandLogo) "@drawable/brand_logo" else "@drawable/ic_app"
    }
    // Theme drawing and the remote settings format are the same files in both apps.
    sourceSets["main"].java.srcDir("../shared/src/main/java")
    sourceSets["main"].res.srcDir("../branding/res")
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
