plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
// Public OAuth audience/origin only; never include a secret in BuildConfig.
// Default builds keep the closed laboratory's existing auth.
val speedOrigin = providers.gradleProperty("wifiSpeedOrigin").orNull.orEmpty()
require(speedOrigin.isEmpty() || Regex("https://[A-Za-z0-9.-]+").matches(speedOrigin))
val commercialOrigin=providers.gradleProperty("wifiCommercialOrigin").orNull.orEmpty()
val commercialClient=providers.gradleProperty("wifiGoogleClientId").orNull.orEmpty()
val safeCommercialSession=providers.gradleProperty("wifiSafeSession").orNull=="true"
require(commercialOrigin.isEmpty()==commercialClient.isEmpty()) { "Configure both commercial origin and Google Web client ID" }
require(!safeCommercialSession || commercialOrigin.isNotEmpty()) { "Safe session needs the dedicated compatible API" }
require(commercialOrigin.isEmpty() || Regex("https://[A-Za-z0-9.-]+/?").matches(commercialOrigin))
require(commercialClient.isEmpty() || Regex("[A-Za-z0-9_-]+\\.apps\\.googleusercontent\\.com").matches(commercialClient))
android {
    namespace = "br.com.edson.wifilimit"
    compileSdk = 36
    defaultConfig {
        applicationId = "br.com.edson.wifilimit"
        minSdk = 26
        targetSdk = 36
        versionCode = 26
        versionName = "0.10.5-alpha01"
        buildConfigField("boolean", "FAMILY_STAGING", "false")
        buildConfigField("String", "FAMILY_COMMERCIAL_ORIGIN", "\"$commercialOrigin\"")
        buildConfigField("String", "FAMILY_GOOGLE_WEB_CLIENT_ID", "\"$commercialClient\"")
        buildConfigField("boolean", "FAMILY_SAFE_SESSION", safeCommercialSession.toString())
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
        }
        create("staging") {
            initWith(getByName("debug"))
            buildConfigField("String", "SPEED_ORIGIN", "\"$speedOrigin\"")
            matchingFallbacks += listOf("debug")
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            buildConfigField("boolean", "FAMILY_STAGING", "true")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-dev"
        }
    }
    testBuildType = if (providers.gradleProperty("labInstrumentation").orNull == "true") "staging" else "debug"
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // Barcode/QR functionality exists only in the consented laboratory variant.
    add("stagingImplementation", "com.google.android.gms:play-services-code-scanner:16.1.0")
    add("stagingImplementation", "com.google.zxing:core:3.5.3")
    add("stagingImplementation", "androidx.credentials:credentials:1.5.0")
    add("stagingImplementation", "androidx.credentials:credentials-play-services-auth:1.5.0")
    add("stagingImplementation", "com.google.android.libraries.identity.googleid:googleid:1.1.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
