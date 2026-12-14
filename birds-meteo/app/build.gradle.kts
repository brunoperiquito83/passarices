plugins { id("com.android.application"); id("org.jetbrains.kotlin.android"); id("org.jetbrains.kotlin.plugin.compose") }
android {
    namespace = "pt.birds.meteo"
    compileSdk = 35
    defaultConfig { applicationId = "pt.birds.meteo"; minSdk = 26; targetSdk = 35; versionCode = 14; versionName = "0.14-rc1"; testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    val signingPath = System.getenv("BIRDS_KEYSTORE_PATH")
    val signingPassword = System.getenv("BIRDS_STORE_PASSWORD")
    val signingAlias = System.getenv("BIRDS_KEY_ALIAS")
    val keyPasswordValue = System.getenv("BIRDS_KEY_PASSWORD")
    if (listOf(signingPath, signingPassword, signingAlias, keyPasswordValue).all { !it.isNullOrBlank() }) {
        signingConfigs.create("birdsRelease") {
            storeFile = file(requireNotNull(signingPath))
            storePassword = signingPassword
            keyAlias = signingAlias
            keyPassword = keyPasswordValue
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("birdsRelease")
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
