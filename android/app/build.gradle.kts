plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.drip.alien"
    compileSdk = 35
    buildFeatures { buildConfig = true }
    defaultConfig {
        applicationId = "com.drip.alien"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        // Replace with your deployed HTTPS API endpoint before building.
        buildConfigField("String", "AUTH_API_URL", "\"https://YOUR-DOMAIN.example/api/auth/login\"")
        buildConfigField("String", "ME_API_URL", "\"https://YOUR-DOMAIN.example/api/me\"")
        buildConfigField("String", "LOGOUT_API_URL", "\"https://YOUR-DOMAIN.example/api/auth/logout\"")
    }
}
