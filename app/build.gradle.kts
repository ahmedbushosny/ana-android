plugins {
    id("com.android.application")
}

android {
    namespace = "com.ahmedbushosny.ana"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.ahmedbushosny.ana"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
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
