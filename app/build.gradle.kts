plugins {
    id("com.android.application")
}

android {
    namespace = "ec.pixelwave.spike"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "ec.pixelwave"
        minSdk = 28
        targetSdk = 37
        versionCode = 5
        versionName = "0.2.4"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
