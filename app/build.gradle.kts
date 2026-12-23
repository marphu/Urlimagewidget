plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ru.zhjwrbq.widgetimage"
    compileSdk = 34

    defaultConfig {
        applicationId = "ru.zhjwrbq.widgetimage"
        minSdk = 24
        targetSdk = 34
        versionCode = 17
        versionName = "1.0.16"
    }

    signingConfigs {
        create("shared") {
            storeFile = file("widget-debug.keystore")
            storePassword = "android"
            keyAlias = "widgetdebug"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("shared")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("shared")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("com.github.bumptech.glide:glide:4.16.0")
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
}
