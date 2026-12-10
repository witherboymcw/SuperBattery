import java.util.Properties

val localProperties = Properties().apply {
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) {
        localFile.inputStream().use { load(it) }
    }
}

fun getSecret(key: String): String? =
    System.getenv(key) ?: localProperties.getProperty(key)

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.witherboymcw.superbattery"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.witherboymcw.superbattery"
        minSdk = 26
        targetSdk = 34
        versionCode = 7
        versionName = "26.11.28"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    testOptions { unitTests.isReturnDefaultValues = true }
    signingConfigs {
        create("release") {
            val keystoreFile = file(getSecret("KEYSTORE_FILE") ?: "superbattery.jks")
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = getSecret("KEYSTORE_PASSWORD") ?: ""
                keyAlias = getSecret("KEY_ALIAS") ?: "superbattery"
                keyPassword = getSecret("KEYSTORE_PASSWORD") ?: ""
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }
    buildTypes {
        release {
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile?.exists() == true) {
                signingConfig = releaseSigning
            }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.window)
    implementation("androidx.asynclayoutinflater:asynclayoutinflater:1.1.0")
    testImplementation(libs.junit)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.kotlin)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
