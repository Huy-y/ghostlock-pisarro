plugins {
    id("com.android.application")
}

android {
    namespace = "com.ghostlock.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ghostlock.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
