plugins {
    id("com.android.application")
}

android {
    namespace = "com.xiaoan.care"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.xiaoan.care"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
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

// 没有第三方依赖：纯 WebView + 原生 Activity，首次同步最快
