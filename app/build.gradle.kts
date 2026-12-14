plugins {
    id("com.android.application")
    id("com.chaquo.python")
}

android {
    namespace = "app.tgws.proxy"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.tgws.proxy"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.12.0"

        ndk {
            // universal: all ABIs in one APK
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }
    }

    signingConfigs {
        create("release") {
            storeFile = file("../keystore.jks")
            storePassword = "tgwsproxy"
            keyAlias = "tgwsproxy"
            keyPassword = "tgwsproxy"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

chaquopy {
    defaultConfig {
        pip {
            install("httpx[http2]==0.28.1")
            install("certifi")
        }
    }
}
