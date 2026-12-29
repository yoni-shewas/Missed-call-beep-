plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.pingback.core.ads"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        buildConfigField("String", "BANNER_AD_UNIT_ID", "\"\"")
        buildConfigField("boolean", "ADMOB_CONFIGURED", "false")
    }

    buildTypes {
        debug {
            // Official Google sample adaptive banner ad unit ID for development only.
            buildConfigField("String", "BANNER_AD_UNIT_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
            buildConfigField("boolean", "ADMOB_CONFIGURED", "true")
        }
        release {
            val releaseBannerId = (project.findProperty("PINGBACK_RELEASE_BANNER_AD_UNIT_ID") as? String)
                ?.trim()
                .orEmpty()
            val releaseAppId = (project.findProperty("PINGBACK_RELEASE_ADMOB_APP_ID") as? String)
                ?.trim()
                .orEmpty()
            val configured = releaseBannerId.startsWith("ca-app-pub-") &&
                releaseAppId.startsWith("ca-app-pub-")
            buildConfigField("String", "BANNER_AD_UNIT_ID", "\"$releaseBannerId\"")
            buildConfigField("boolean", "ADMOB_CONFIGURED", configured.toString())
        }
    }

    buildFeatures {
        compose = true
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
    implementation(project(":core:designsystem"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.play.services.ads)
    implementation(libs.google.ump)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)
}
