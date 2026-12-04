plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val releaseSigning = listOf(
    "RAPIDO_KEYSTORE_FILE",
    "RAPIDO_KEYSTORE_PASSWORD",
    "RAPIDO_KEY_ALIAS",
    "RAPIDO_KEY_PASSWORD",
).associateWith { providers.environmentVariable(it).orNull }

if (releaseSigning.values.any { it != null }) {
    require(releaseSigning.values.all { !it.isNullOrBlank() }) {
        "Release signing requires all four RAPIDO_KEYSTORE_* / RAPIDO_KEY_* environment variables."
    }
}

android {
    namespace = "dev.akil.rapidoglyph"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.akil.rapidoglyph"
        minSdk = 34
        targetSdk = 36
        versionCode = 15
        versionName = "0.6.0"

    }

    signingConfigs {
        if (releaseSigning.values.all { it != null }) {
            create("release") {
                storeFile = file(releaseSigning.getValue("RAPIDO_KEYSTORE_FILE")!!)
                storePassword = releaseSigning.getValue("RAPIDO_KEYSTORE_PASSWORD")
                keyAlias = releaseSigning.getValue("RAPIDO_KEY_ALIAS")
                keyPassword = releaseSigning.getValue("RAPIDO_KEY_PASSWORD")
            }
        }
    }

    val redesignPreview = providers.gradleProperty("amnPreview").isPresent

    buildTypes {
        getByName("debug") {
            if (redesignPreview) {
                applicationIdSuffix = ".preview"
                versionNameSuffix = "-utility-preview"
                resValue("string", "app_name", "Any Minute Now Preview")
                resValue("string", "toy_name", "Any Minute Now Preview")
                resValue("string", "notification_listener_label", "Any Minute Now Preview notification access")
            }
        }
        getByName("release") {
            isDebuggable = false
            // Keep code and permissions identical for the payment comparison.
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {
    implementation(files("libs/glyph-matrix-sdk-2.0.aar"))
    testImplementation("junit:junit:4.13.2")
}
