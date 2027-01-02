plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The same name the public app is built with, so the copy inside the admin app shows it too.
val brandName = rootProject.file("branding/name.txt").takeIf { it.exists() }?.readText()
    ?.filterNot { it in "<>&\"'@?\\\n\r{}$" }?.trim()?.take(30)?.takeIf { it.isNotEmpty() } ?: "Pro Screen Recorder"

android {
    // The public app's namespace, because its screens are compiled into this app as they are.
    // The installed package stays com.proscreenrecorder.admin.
    namespace = "com.proscreenrecorder"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.proscreenrecorder.admin"
        minSdk = 29
        targetSdk = 36
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = System.getenv("APP_VERSION") ?: "0.4.0-experimental"
        buildConfigField("String", "APP_NAME", "\"$brandName\"")
    }
    // The public app's screens, texts and pictures, plus the files both apps share.
    sourceSets["main"].java.srcDirs("../shared/src/main/java", "../app/src/main/java")
    sourceSets["main"].res.srcDirs("../app/src/main/res", "../branding/res")
    sourceSets["main"].assets.srcDir("../app/src/main/assets")
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // The copied screens mention services and permissions this app deliberately does not declare;
    // it never starts them. The public app is still linted in full.
    lint { abortOnError = false }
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
