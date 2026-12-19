import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun detectStoreType(file: java.io.File): String {
    if (!file.isFile) return "PKCS12"
    val head = ByteArray(4)
    val count = file.inputStream().use { it.read(head) }
    val jks = byteArrayOf(0xFE.toByte(), 0xED.toByte(), 0xFE.toByte(), 0xED.toByte())
    return if (count == 4 && head.contentEquals(jks)) "JKS" else "PKCS12"
}

val releaseSigning = Properties().apply {
    val local = rootProject.file("local.properties")
    if (local.isFile) local.inputStream().use { load(it) }
}

android {
    namespace = "io.github.cherykey"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.cherykey"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            val storePath = releaseSigning.getProperty("RELEASE_STORE_FILE")
                ?: throw GradleException("local.properties 缺少 RELEASE_STORE_FILE")
            val storePasswordValue = releaseSigning.getProperty("RELEASE_STORE_PASSWORD")
                ?: throw GradleException("local.properties 缺少 RELEASE_STORE_PASSWORD")
            val keyAliasValue = releaseSigning.getProperty("RELEASE_KEY_ALIAS")
                ?: throw GradleException("local.properties 缺少 RELEASE_KEY_ALIAS")
            val keyPasswordValue = releaseSigning.getProperty("RELEASE_KEY_PASSWORD")
                ?: throw GradleException("local.properties 缺少 RELEASE_KEY_PASSWORD")
            val resolved = file(storePath).let { if (it.isAbsolute) it else rootProject.file(storePath) }
            storeFile = resolved
            storePassword = storePasswordValue
            keyAlias = keyAliasValue
            keyPassword = keyPasswordValue
            storeType = releaseSigning.getProperty("RELEASE_STORE_TYPE") ?: detectStoreType(resolved)
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isDebuggable = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
