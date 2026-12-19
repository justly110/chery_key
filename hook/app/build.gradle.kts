plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.cheryclone.hook"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.cheryclone.hook"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // 框架运行时提供 libxposed API，不能打进 APK
    compileOnly(files("libs/libxposed-api-102.jar"))
}
