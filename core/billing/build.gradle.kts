plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.pingback.core.billing"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        val productId = (project.findProperty("PINGBACK_PRO_PRODUCT_ID") as? String)
            ?.trim()
            .takeIf { !it.isNullOrBlank() }
            ?: "pingback_pro_lifetime"
        buildConfigField("String", "PRO_PRODUCT_ID", "\"$productId\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(libs.play.billing.ktx)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)
}
