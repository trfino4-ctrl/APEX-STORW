plugins { id("com.android.application") }

android {
    namespace = "com.apex.bridge"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.apex.bridge"
        minSdk = 26
        targetSdk = 35
        versionCode = 16
        versionName = "4.0.0"
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    sourceSets {
        getByName("main").jniLibs.srcDir("src/main/jniLibs")
    }

    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("org.nanohttpd:nanohttpd:2.3.1")
}
