plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.akil.rapidoglyph"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.akil.rapidoglyph"
        minSdk = 34
        targetSdk = 36
        versionCode = 12
        versionName = "0.6.0"

    }

    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".cloudpreview"
            versionNameSuffix = "-cloud-redesign"
            resValue("string", "app_name", "Any Minute Now Cloud Preview")
            resValue("string", "toy_name", "Any Minute Now Cloud Preview")
            resValue("string", "notification_listener_label", "Any Minute Now Cloud Preview")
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
