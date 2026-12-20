plugins { id("com.android.application") }

android {
    namespace = "com.apex.bridge"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.apex.bridge"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.9"
        buildConfigField("String", "GITHUB_CLIENT_ID", "\"Ov23limeHAjVr7F2hHRF\"")
        buildConfigField("String", "GITHUB_OWNER", "\"trfino4-ctrl\"")
        buildConfigField("String", "GITHUB_REPO", "\"APEX-STORW\"")
        buildConfigField("int", "GITHUB_ISSUE", "1")
        buildConfigField("int", "GITHUB_ALLOWED_APP_ID", "1144995")
        buildConfigField("String", "GITHUB_ALLOWED_APP_SLUG", "\"chatgpt-codex-connector\"")
        buildConfigField("String", "PS4_HOST", "\"192.168.1.186\"")
        buildConfigField("int", "PS4_PORT", "2121")
    }
    buildFeatures { buildConfig = true }
}
dependencies {
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("commons-net:commons-net:3.13.0")
}
