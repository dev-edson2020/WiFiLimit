plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
// Public OAuth audience/origin only; never include a secret in BuildConfig.
// Default builds keep the closed laboratory's existing auth.
val physicalQa = providers.gradleProperty("wifiPhysicalQa").orNull == "true"
val speedOrigin = providers.gradleProperty("wifiSpeedOrigin").orNull.orEmpty()
require(speedOrigin.isEmpty() || Regex("https://[A-Za-z0-9.-]+").matches(speedOrigin))
val commercialOrigin=providers.gradleProperty("wifiCommercialOrigin").orNull.orEmpty()
val commercialClient=providers.gradleProperty("wifiGoogleClientId").orNull.orEmpty()
val safeCommercialSession=providers.gradleProperty("wifiSafeSession").orNull=="true"
val commercialCandidate=providers.gradleProperty("wifiCommercialCandidate").orNull=="true"
val qaScreenCapture=providers.gradleProperty("wifiQaScreenCapture").orNull=="true"
// Explicit owner-only diagnostic candidate. Never enable for the public product.
val qaAllScreenCapture=providers.gradleProperty("wifiQaAllScreenCapture").orNull=="true"
require(!qaAllScreenCapture || qaScreenCapture && commercialCandidate && safeCommercialSession &&
    (commercialOrigin == "https://wifilimit-auth-test-api.vercel.app" ||
        commercialOrigin == "https://127.0.0.1" && providers.gradleProperty("labInstrumentation").orNull == "true")) {
    "All-screen capture is restricted to owner QA on the closed test service"
}
require(!qaScreenCapture || commercialCandidate && safeCommercialSession) {
    "QA screen capture is restricted to the verified closed candidate"
}
require(!commercialCandidate || safeCommercialSession && commercialOrigin.isNotEmpty() && commercialClient.isNotEmpty()) {
    "Commercial candidate requires explicitly configured HTTPS, OAuth audience and protected session"
}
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
        versionCode = if (qaAllScreenCapture) 30 else if (qaScreenCapture) 27 else if (commercialCandidate) 28 else 26
        versionName = if (qaAllScreenCapture) "0.10.6-vinculo-qa" else if (qaScreenCapture) "0.10.5-captura-teste" else "0.10.5-alpha01"
        buildConfigField("boolean", "PHYSICAL_QA", "false")
        buildConfigField("boolean", "QA_SCREEN_CAPTURE", qaScreenCapture.toString())
        buildConfigField("boolean", "QA_ALL_SCREEN_CAPTURE", qaAllScreenCapture.toString())
        buildConfigField("boolean", "FAMILY_STAGING", "false")
        buildConfigField("boolean", "FAMILY_REMOTE_ENABLED", "false")
        buildConfigField("String", "FAMILY_LAB_ORIGIN", "\"\"")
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
            buildConfigField("boolean", "FAMILY_REMOTE_ENABLED", "true")
            buildConfigField("String", "FAMILY_LAB_ORIGIN", "\"https://br-quiet-band-blj5q9n0-wifilimitstaging.compute.c-17.us-east-1.aws.neon.tech\"")
        }
        create("commercial") {
            initWith(getByName("release"))
            // Unsigned candidate only; the actual release signer must be
            // provisioned separately, never present in the Git repository.
            isDebuggable = false
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            matchingFallbacks += listOf("release")
            buildConfigField("String","SPEED_ORIGIN","\"$speedOrigin\"")
            buildConfigField("boolean","FAMILY_REMOTE_ENABLED","true")
        }
        debug {
            applicationIdSuffix = if (physicalQa) ".physicalqa" else ".debug"
            versionNameSuffix = if (physicalQa) "-physicalqa" else "-dev"
            buildConfigField("boolean", "PHYSICAL_QA", physicalQa.toString())
        }
    }
    // Reuse the reviewed screens and router implementation, but NOT the
    // staging manifest or an applicationId suffix. Test-only behavior is
    // compile-time gated in the shared sources.
    sourceSets.getByName("commercial").apply {
        java.setSrcDirs(listOf("src/staging/java"))
        res.setSrcDirs(listOf("src/staging/res"))
        assets.setSrcDirs(listOf("src/staging/assets"))
    }
    testBuildType = if (providers.gradleProperty("labInstrumentation").orNull == "true") "staging" else "debug"
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
androidComponents {
    beforeVariants(selector().withBuildType("commercial")) { variant ->
        variant.enable = commercialCandidate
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
    listOf("stagingImplementation","commercialImplementation").forEach { config ->
        add(config,"com.google.android.gms:play-services-code-scanner:16.1.0")
        add(config,"com.google.zxing:core:3.5.3")
        add(config,"androidx.credentials:credentials:1.5.0")
        add(config,"androidx.credentials:credentials-play-services-auth:1.5.0")
        add(config,"com.google.android.libraries.identity.googleid:googleid:1.1.1")
    }
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
