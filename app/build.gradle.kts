plugins {
    id("com.android.application")
}

// Release signing comes from CI secrets so every future update installs over the
// previous one without an uninstall (an uninstall would wipe localStorage).
val keystoreB64 = System.getenv("ANA_KEYSTORE_B64") ?: ""
val hasKeystore = keystoreB64.isNotBlank()

android {
    namespace = "com.ahmedbushosny.ana"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.ahmedbushosny.ana"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.1"
    }

    signingConfigs {
        if (hasKeystore) {
            create("ana") {
                storeFile = file(System.getenv("ANA_KEYSTORE_PATH") ?: "ana-release.jks")
                storePassword = System.getenv("ANA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANA_KEY_ALIAS") ?: "ana"
                keyPassword = System.getenv("ANA_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            if (hasKeystore) {
                signingConfig = signingConfigs.getByName("ana")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}
