import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/** From keystore.properties or, if absent, STEADYON_* environment variables. Null means unsigned release builds. */
val signing: Map<String, String>? = run {
    val file = rootProject.file("keystore.properties")
    val saved = Properties().apply { if (file.exists()) file.inputStream().use(::load) }
    fun value(key: String, variable: String) = saved.getProperty(key) ?: providers.environmentVariable(variable).orNull
    val store = value("storeFile", "STEADYON_STORE_FILE") ?: return@run null
    val password = value("storePassword", "STEADYON_STORE_PASSWORD") ?: return@run null
    mapOf("file" to store, "password" to password, "alias" to (value("keyAlias", "STEADYON_KEY_ALIAS") ?: "steadyon"))
}

android {
    namespace = "dev.steadyon.wear"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        // The phone and watch must share this ID and signing key, or the Data Layer won't connect them.
        applicationId = "dev.steadyon.app"
        minSdk = libs.versions.minSdkWear.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = providers.gradleProperty("steadyon.versionCode").get().toInt()
        versionName = providers.gradleProperty("steadyon.versionName").get()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signing?.let { values ->
        signingConfigs.create("release") {
            storeFile = file(values.getValue("file"))
            storePassword = values.getValue("password")
            keyAlias = values.getValue("alias")
            keyPassword = values.getValue("password")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }

    buildFeatures.compose = true
    // The watch app must carry the open-source notices too. People read them in the phone app.
    sourceSets.getByName("main").assets.directories.add(rootProject.file("shared/ui/src/commonMain/composeResources/files").path)
}

dependencies {
    implementation(project(":shared:protocol"))
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.tiles)
    implementation(libs.wear.protolayout.material3)
    implementation(libs.wear.complications)
    implementation(libs.wear.ongoing)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.play.services.wearable)
    constraints {
        // Play services asks for a version too old for the answer to a permission question to be delivered.
        implementation(libs.fragment)
    }
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    // Provides the empty screen that UI tests draw in. Debug builds only.
    debugImplementation(libs.wear.ui.test.manifest)
    androidTestImplementation(libs.wear.ui.test)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.junit)
}
