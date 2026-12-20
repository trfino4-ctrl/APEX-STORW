plugins { id("com.android.application") }

android {
    namespace = "com.apex.bridge"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.apex.bridge"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "GITHUB_CLIENT_ID", "\"REPLACE_WITH_GITHUB_OAUTH_CLIENT_ID\"")
        buildConfigField("String", "GITHUB_OWNER", "\"trfino4-ctrl\"")
        buildConfigField("String", "GITHUB_REPO", "\"APEX-STORW\"")
        buildConfigField("int", "GITHUB_ISSUE", "1")
        buildConfigField("String", "PS4_HOST", "\"192.168.1.186\"")
        buildConfigField("int", "PS4_PORT", "2121")
    }
    buildFeatures { buildConfig = true }
}
dependencies { implementation("androidx.security:security-crypto:1.1.0-alpha06") }
