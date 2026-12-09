plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.porapasskeys"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.porapasskeys"
        // Passkeyji na Androidu delujejo od Android 9 (API 28) naprej.
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        viewBinding = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)   // lifecycleScope (korutine)
    implementation(libs.material)

    // Credential Manager: API + ponudnik prek Google Play Services (Google Password Manager)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
}
