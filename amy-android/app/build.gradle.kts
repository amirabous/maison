plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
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
        compose = true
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
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.play.services)

    implementation(libs.coil.compose)
    implementation(libs.coil.network)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.credentials)
    implementation(libs.credentials.play)
    implementation(libs.googleid)
    implementation(libs.mlkit.subject.segmentation)

    testImplementation(libs.junit)
}
