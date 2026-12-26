plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun envOrEmpty(name: String): String = System.getenv(name) ?: ""
fun envInt(name: String, default: Int): Int = System.getenv(name)?.toIntOrNull() ?: default

android {
    namespace = "com.nexusiptv"
    compileSdk = envInt("ANDROID_TARGET_SDK", 35)
    defaultConfig {
        applicationId = "com.nexusiptv"
        minSdk = envInt("ANDROID_MIN_SDK", 23)
        targetSdk = envInt("ANDROID_TARGET_SDK", 35)
        versionCode = 1
        versionName = "1.0.0"
        buildConfigField("String", "TMDB_API_KEY", "\"${envOrEmpty("TMDB_API_KEY")}\"")
        buildConfigField("String", "TMDB_ACCESS_TOKEN", "\"${envOrEmpty("TMDB_ACCESS_TOKEN")}\"")
        buildConfigField("String", "OMDB_API_KEY", "\"${envOrEmpty("OMDB_API_KEY")}\"")
    }
    signingConfigs {
        create("release") {
            val storePath = envOrEmpty("RELEASE_STORE_FILE")
            if (storePath.isNotEmpty()) {
                storeFile = file(storePath)
                storePassword = envOrEmpty("RELEASE_STORE_PASSWORD")
                keyAlias = envOrEmpty("RELEASE_KEY_ALIAS")
                keyPassword = envOrEmpty("RELEASE_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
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
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.tv:tv-foundation:1.0.0-alpha11")
    implementation("androidx.tv:tv-material:1.0.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.6")
    implementation("androidx.compose.material3:material3:1.3.1")
    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
}
