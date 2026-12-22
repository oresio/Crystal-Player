import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun propOrEnv(name: String): String =
    providers.gradleProperty(name).orNull?.trim()
        ?: System.getenv(name)?.trim()
        ?: ""

fun buildConfigString(value: String): String {
    val escaped = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
    return "\"$escaped\""
}

val keystorePath = propOrEnv("CRYSTAL_KEYSTORE_PATH")
val storePasswordVal = propOrEnv("KEYSTORE_PASSWORD")
val keyAliasVal = propOrEnv("KEY_ALIAS")
val keyPasswordVal = propOrEnv("KEY_PASSWORD")

val keystoreFile = keystorePath.takeIf { it.isNotEmpty() }?.let { file(it) }
val hasReleaseSigning =
    keystoreFile?.exists() == true &&
        storePasswordVal.isNotEmpty() &&
        keyAliasVal.isNotEmpty() &&
        keyPasswordVal.isNotEmpty()

android {
    namespace = "com.crystalplayer.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.crystalplayer.tv"
        minSdk = 23
        targetSdk = 35
        versionCode = 8
        versionName = "00.00.08"

        buildConfigField("String", "TMDB_API_KEY", buildConfigString(propOrEnv("TMDB_API_KEY")))
        buildConfigField("String", "TMDB_ACCESS_TOKEN", buildConfigString(propOrEnv("TMDB_ACCESS_TOKEN")))
        buildConfigField("String", "OMDB_API_KEY", buildConfigString(propOrEnv("OMDB_API_KEY")))
        buildConfigField("String", "TMDB_BASE_URL", buildConfigString("https://api.themoviedb.org/3/"))
        buildConfigField("String", "OMDB_BASE_URL", buildConfigString("https://www.omdbapi.com/"))
    }

    flavorDimensions += "platform"
    productFlavors {
        create("fireos") {
            dimension = "platform"
            applicationIdSuffix = ".fire"
            versionNameSuffix = "-fireos"
            buildConfigField("Boolean", "IS_FIRE_OS", "true")
        }
        create("androidtv") {
            dimension = "platform"
            versionNameSuffix = "-tv"
            buildConfigField("Boolean", "IS_FIRE_OS", "false")
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            val releaseConfig = maybeCreate("release")
            releaseConfig.storeFile = keystoreFile
            releaseConfig.storePassword = storePasswordVal
            releaseConfig.keyAlias = keyAliasVal
            releaseConfig.keyPassword = keyPasswordVal
            releaseConfig.enableV1Signing = true
            releaseConfig.enableV2Signing = true
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let { releaseConfig ->
                signingConfig = releaseConfig
            }
        }
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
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
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.leanback:leanback:1.0.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("androidx.media3:media3-session:1.4.1")
    implementation("com.github.bumptech.glide:glide:4.16.0")
}
