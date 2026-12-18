plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.kotlinPluginCompose)
}
// AGP 9.0 provides built-in Kotlin support — no org.jetbrains.kotlin.android needed.

android {
    namespace = "dpdns.histream.nuvio"
    compileSdk = 37
    defaultConfig {
        applicationId = "dpdns.histream.nuvio"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.2.0"
    }
    buildTypes {
        release { isMinifyEnabled = false }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(project(":composeApp"))
    implementation(libs.compose.runtime)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
}
