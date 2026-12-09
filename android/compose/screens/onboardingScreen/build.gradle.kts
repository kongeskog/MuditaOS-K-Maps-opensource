plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("com.google.dagger.hilt.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

apply(from = rootProject.file("test-common.gradle"))

android {
    namespace = "com.mudita.onboarding"
    compileSdk = libs.versions.androidCompileSdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.androidMinSdk.get().toInt()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
        debug {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.kompaktSdk)

    implementation(project(":data"))
    implementation(project(":common"))
    implementation(project(":downloadScreen"))
    implementation(libs.commonsLogging)
    implementation(libs.composeUIToolingPreview)
    implementation(libs.hiltNavigation)
    implementation(libs.hiltAndroid)

    ksp(libs.hiltCompiler)
    debugImplementation(libs.composeUITooling)
}
