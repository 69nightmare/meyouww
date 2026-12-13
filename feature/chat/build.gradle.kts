plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.meyouww.feature.chat"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core:calls"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))
    implementation(project(":core:notifications"))
    implementation(project(":core:chat"))

    // Safety-number QR codes: zxing draws them; Google's code scanner reads them without camera permission.
    implementation(libs.zxing.core)
    implementation(libs.play.services.code.scanner)

    implementation(libs.androidx.core.ktx)
    // Turning picked photos upright before they are resized and sent.
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.viewmodel.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.truth)
}
