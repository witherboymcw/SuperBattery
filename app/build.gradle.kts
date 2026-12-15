@file:Suppress("UnstableApiUsage")

import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import java.util.HexFormat
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

fun readProperties(name: String) = Properties().apply {
    val propertiesFile = rootProject.file(name)
    if (propertiesFile.isFile) {
        propertiesFile.inputStream().use { load(it) }
    }
}

val signingFile = rootProject.file("signing.properties")
val signingProperties = readProperties("signing.properties")
val localProperties = readProperties("local.properties")

// A copied signing file is a complete configuration. Host settings must not mix with it.
fun getSecret(key: String): String? {
    if (signingFile.isFile) {
        return signingProperties.getProperty(key)
    }
    return providers.environmentVariable(key).orNull
        ?: providers.gradleProperty(key).orNull
        ?: localProperties.getProperty(key) // Compatibility with older setups.
}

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
        version = release(37)
    }

    testBuildType = "debug"

    sourceSets {
        named("androidTest") {
            java.srcDir("src/androidTest/java")
        }
    }

    defaultConfig {
        applicationId = "com.witherboymcw.superbattery"
        minSdk = 26
        targetSdk = 37
        versionCode = 7
        versionName = "26.11.28"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    bundle {
        language {
            enableSplit = false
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
                val keystore = try {
                    KeyStore.getInstance(sharedKeystore, sharedStorePassword.toCharArray())
                } catch (exception: IOException) {
                    val source = if (signingFile.isFile) "signing.properties" else "host signing settings"
                    throw GradleException(
                        "Cannot open the Super Battery keystore '${sharedKeystore.name}'. " +
                            "Check KEYSTORE_FILE and KEYSTORE_PASSWORD in $source and verify " +
                            "that the keystore was copied intact.",
                        exception
                    )
                }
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
    implementation(libs.androidx.asynclayoutinflater)
    testImplementation(libs.junit)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.kotlin)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
