import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidKmpLibrary)
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.kotlinPluginCompose)
    alias(libs.plugins.kotlinPluginSerialization)
}

kotlin {
    // AGP 9 built-in Kotlin: the Android target is declared with androidLibrary { }.
    androidLibrary {
        namespace = "dpdns.histream.nuvio.core"
        compileSdk = 37
        minSdk = 26
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
    }
    jvm("desktop") {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
        }
        val desktopMain by getting
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            // Desktop embed/direct playback via JavaFX WebView. OpenJFX base jars are
            // empty — classes+natives ship in the per-OS classifier artifacts.
            val osName = System.getProperty("os.name").lowercase()
            val fxClass = when {
                osName.contains("win") -> "win"
                osName.contains("mac") -> "mac"
                else -> "linux"
            }
            implementation("org.openjfx:javafx-web:21.0.2:$fxClass")
            implementation("org.openjfx:javafx-swing:21.0.2:$fxClass")
            implementation("org.openjfx:javafx-media:21.0.2:$fxClass")
            implementation("org.openjfx:javafx-controls:21.0.2:$fxClass")
            implementation("org.openjfx:javafx-base:21.0.2:$fxClass")
            implementation("org.openjfx:javafx-graphics:21.0.2:$fxClass")
        }
    }
}

// No Java sources in this module — the Kotlin compiler handles everything.
// (Also avoids requiring a full JDK where only a JRE is installed.)
tasks.withType<JavaCompile>().configureEach { enabled = false }

compose.desktop {
    application {
        mainClass = "dpdns.histream.nuvio.MainKt"
        nativeDistributions {
            packageName = "HistreamNuvio"
            packageVersion = "1.2.0"
            targetFormats(TargetFormat.Deb, TargetFormat.Msi, TargetFormat.Dmg)
            modules("java.desktop", "jdk.unsupported")
        }
    }
}
