import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val elevenLabsDefaultKey = "" // Never bake private API keys into GitHub APK builds; offline voice packs live in assets/voice/

val releasePropsFile = rootProject.file("release/keystore.properties")
val releaseProps = Properties().apply {
    if (releasePropsFile.exists()) {
        releasePropsFile.reader(Charsets.UTF_8).use { load(it) }
    }
}

android {
    namespace = "com.kairos.app"
    compileSdk = 37
    sourceSets.getByName("androidTest").assets.srcDir("schemas")

    defaultConfig {
        applicationId = "dev.notdropkun.kairo"
        minSdk = 29
        targetSdk = 37
        versionCode = 4
        versionName = "1.2.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "ELEVENLABS_API_KEY", "\"$elevenLabsDefaultKey\"")
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    androidResources {
        noCompress += "ogg"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    signingConfigs {
        val envStorePath = System.getenv("ANDROID_KEYSTORE_PATH")?.trim().orEmpty()
        val envAlias = System.getenv("ANDROID_KEYSTORE_ALIAS")?.trim().orEmpty()
        val envStorePass = System.getenv("ANDROID_KEYSTORE_PASSWORD")?.trim().orEmpty()
        val envKeyPass = System.getenv("ANDROID_KEY_PASSWORD")?.trim().orEmpty()
        if (envStorePath.isNotEmpty() && File(envStorePath).exists()) {
            create("release") {
                storeFile = File(envStorePath)
                keyAlias = envAlias
                storePassword = envStorePass
                keyPassword = envKeyPass
            }
        } else if (releasePropsFile.exists()) {
            create("release") {
                val storeName = releaseProps.getProperty("storeFile", "kairos-release-key.jks").trim()
                storeFile = rootProject.file("release/$storeName")
                keyAlias = releaseProps.getProperty("keyAlias", "").trim()
                storePassword = releaseProps.getProperty("storePassword", "").trim()
                keyPassword = releaseProps.getProperty("keyPassword", "").trim()
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".review2"
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
}

ksp {
    arg("room.schemaLocation", layout.projectDirectory.dir("schemas").asFile.path)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.03.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-service:2.10.0")
    implementation("androidx.navigation:navigation-compose:2.9.7")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.2.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
