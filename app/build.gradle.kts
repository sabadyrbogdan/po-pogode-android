import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "ru.sabadyr.weatherwear"
    compileSdk = 36
    defaultConfig {
        applicationId = "ru.sabadyr.weatherwear"
        minSdk = 26
        targetSdk = 36
        versionCode = 7
        versionName = "0.5.0"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

// Gradle 9.5 writes UTF-8 worker arg files, but Windows Java reads the native
// code page. Use an optional local 8.3 path for the same files; no project move.
// https://github.com/gradle/gradle/issues/30304
val localSettings = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val windowsTestRoot = localSettings.getProperty("windows.testProjectDir")
if (System.getProperty("os.name").startsWith("Windows") && windowsTestRoot != null) {
    tasks.withType<Test>().configureEach {
        doFirst {
            classpath = files(classpath.files.map { entry ->
                if (entry.toPath().startsWith(rootDir.toPath())) {
                    File(windowsTestRoot, entry.relativeTo(rootDir).path)
                } else entry
            })
        }
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.ui:ui:1.10.4")
    implementation("androidx.compose.foundation:foundation:1.10.4")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    testImplementation("junit:junit:4.13.2")
}
