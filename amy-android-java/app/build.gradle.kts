plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.amy.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.amy.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        // The Amy API. 10.0.2.2 is "my Mac" as seen from the Android emulator.
        // On a real phone, put your Mac's Wi-Fi address here (for example http://192.168.1.20:8090/api/v1/).
        buildConfigField("String", "API_URL", "\"http://10.0.2.2:8090/api/v1/\"")
        // "Continue with Google": the project's Web client ID (Firebase console → Authentication →
        // Sign-in method → Google). It is public, like the website's Firebase settings.
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"5736101539-pbhcjajaos596gmir8c11op0odgckpro.apps.googleusercontent.com\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.livedata)

    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)

    implementation(libs.glide)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.credentials)
    implementation(libs.credentials.play)
    implementation(libs.googleid)
    implementation(libs.mlkit.subject.segmentation)
}
