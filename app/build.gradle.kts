import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// ---- Release configuration (never committed; see docs/RELEASE_GUIDE.md) ----------------------
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

val admobProperties = Properties().apply {
    val file = project.file("admob.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun releaseValue(key: String, env: String): String? =
    (keystoreProperties.getProperty(key) ?: providers.environmentVariable(env).orNull)?.takeIf { it.isNotBlank() }

/** Ad IDs: secrets/env first, then the tracked app/admob.properties. */
fun adValue(key: String, env: String): String? =
    releaseValue(key, env) ?: admobProperties.getProperty(key)?.trim()?.takeIf { it.isNotBlank() }

// Google's public test IDs. Debug builds ALWAYS use these so a debug build can never serve live ads.
val testAdMobAppId = "ca-app-pub-3940256099942544~3347511713"
val testBannerId = "ca-app-pub-3940256099942544/9214589741"
val testInterstitialId = "ca-app-pub-3940256099942544/1033173712"
val testNativeId = "ca-app-pub-3940256099942544/2247696110"

val prodAdMobAppId = adValue("admobAppId", "TAPGO_ADMOB_APP_ID")
val prodBannerId = adValue("admobBannerId", "TAPGO_ADMOB_BANNER_ID")
val prodNativeId = adValue("admobNativeId", "TAPGO_ADMOB_NATIVE_ID")
// Optional: when absent, release builds simply show no interstitials.
val prodInterstitialId = adValue("admobInterstitialId", "TAPGO_ADMOB_INTERSTITIAL_ID")
val hasProductionAds = prodAdMobAppId != null && prodBannerId != null
val requireProductionConfig = providers.gradleProperty("tapgo.requireProductionConfig").orNull == "true"

val appVersionName = providers.gradleProperty("tapgo.versionName").get()
val appVersionCode = providers.environmentVariable("TAPGO_VERSION_CODE").orNull?.toInt()
    ?: appVersionName.split(".").map { it.toInt() }.let { (major, minor, patch) -> major * 10_000 + minor * 100 + patch }

android {
    namespace = "io.github.kingofflame.tapgo"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        // Permanent Play Store identity. Do not change after the first upload.
        applicationId = "io.github.kingofflame.tapgo"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        val storeFilePath = releaseValue("storeFile", "TAPGO_UPLOAD_STORE_FILE")
        if (storeFilePath != null) {
            create("upload") {
                storeFile = rootProject.file(storeFilePath)
                storePassword = releaseValue("storePassword", "TAPGO_UPLOAD_STORE_PASSWORD")
                keyAlias = releaseValue("keyAlias", "TAPGO_UPLOAD_KEY_ALIAS")
                keyPassword = releaseValue("keyPassword", "TAPGO_UPLOAD_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["admobAppId"] = testAdMobAppId
            buildConfigField("String", "ADMOB_BANNER_ID", "\"$testBannerId\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"$testInterstitialId\"")
            buildConfigField("String", "ADMOB_NATIVE_ID", "\"$testNativeId\"")
            buildConfigField("boolean", "ADS_TEST_MODE", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("upload")?.let { signingConfig = it }
            manifestPlaceholders["admobAppId"] = prodAdMobAppId ?: testAdMobAppId
            buildConfigField("String", "ADMOB_BANNER_ID", "\"${prodBannerId ?: testBannerId}\"")
            // Never fall back to test units next to a production app ID; blank = placement disabled.
            buildConfigField(
                "String", "ADMOB_INTERSTITIAL_ID",
                "\"${if (hasProductionAds) prodInterstitialId.orEmpty() else testInterstitialId}\"",
            )
            buildConfigField(
                "String", "ADMOB_NATIVE_ID",
                "\"${if (hasProductionAds) prodNativeId.orEmpty() else testNativeId}\"",
            )
            buildConfigField("boolean", "ADS_TEST_MODE", (!hasProductionAds).toString())
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
        // Translations are added per the localization plan in docs/PLAY_STORE_LISTING.md.
        disable += setOf("MissingTranslation", "NewerVersionAvailable", "GradleDependency", "AndroidGradlePluginVersion")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/LICENSE*")
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

// Release sanity check: fail a store-bound build that would ship test ad IDs or no signing key.
val verifyReleaseConfig = tasks.register("verifyReleaseConfig") {
    group = "verification"
    description = "Fails when tapgo.requireProductionConfig=true and production secrets are missing."
    val require = requireProductionConfig
    val ads = hasProductionAds
    val signed = releaseValue("storeFile", "TAPGO_UPLOAD_STORE_FILE") != null
    doLast {
        if (!ads) logger.warn("TapGo: release build uses Google TEST ad IDs (production AdMob IDs not configured).")
        if (!signed) logger.warn("TapGo: release build is UNSIGNED (no upload keystore configured).")
        if (require && (!ads || !signed)) {
            throw GradleException("Production release requires AdMob IDs and an upload keystore. See docs/RELEASE_GUIDE.md.")
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(verifyReleaseConfig) }

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.play.billing.ktx)
    implementation(libs.play.services.ads)
    implementation(libs.google.ump)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.room.testing)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
