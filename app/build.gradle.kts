import java.security.KeyStore
import java.security.MessageDigest
import java.util.HexFormat
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

fun readProperties(name: String) = Properties().apply {
    val propertiesFile = rootProject.file(name)
    if (propertiesFile.isFile) {
        propertiesFile.inputStream().use { load(it) }
    }
}

val signingProperties = readProperties("signing.properties")
val localProperties = readProperties("local.properties")

// Keep signing independent of the Android SDK location and of the host OS.
fun getSecret(key: String): String? =
    System.getenv(key)
        ?: providers.gradleProperty(key).orNull
        ?: signingProperties.getProperty(key)
        ?: localProperties.getProperty(key) // Compatibility with older setups.

val sharedKeystore = file(getSecret("KEYSTORE_FILE") ?: "superbattery.jks")
val sharedStorePassword = getSecret("KEYSTORE_PASSWORD")
val sharedKeyAlias = getSecret("KEY_ALIAS") ?: "superbattery"
val sharedKeyPassword = getSecret("KEY_PASSWORD") ?: sharedStorePassword
val expectedCertificate = getSecret("KEY_CERT_SHA256")
    ?.replace(":", "")
    ?.trim()
    ?.lowercase()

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
        create("shared") {
            // Never fall back to a machine-generated debug key or an unsigned APK.
            require(sharedKeystore.isFile && !sharedStorePassword.isNullOrEmpty()) {
                "Super Battery signing is not configured. Restore the existing keystore " +
                    "and signing.properties (see signing.properties.example and README.md), " +
                    "or set KEYSTORE_FILE and the signing credentials in your environment."
            }
            if (!expectedCertificate.isNullOrEmpty()) {
                require(expectedCertificate.matches(Regex("[0-9a-f]{64}"))) {
                    "KEY_CERT_SHA256 must be a SHA-256 certificate fingerprint."
                }
                val keystore = KeyStore.getInstance(sharedKeystore, sharedStorePassword.toCharArray())
                val certificate = keystore.getCertificate(sharedKeyAlias)
                    ?: error("The configured Super Battery key alias is missing from the keystore.")
                val digest = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
                val actualCertificate = HexFormat.of().formatHex(digest)
                require(actualCertificate == expectedCertificate) {
                    "Super Battery signing certificate mismatch. Restore the keystore and alias " +
                        "used by the installed app. Configured key fingerprint: $actualCertificate"
                }
            }
            storeFile = sharedKeystore
            storePassword = sharedStorePassword
            keyAlias = sharedKeyAlias
            keyPassword = sharedKeyPassword
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }
    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("shared")
        }
        release {
            signingConfig = signingConfigs.getByName("shared")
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
