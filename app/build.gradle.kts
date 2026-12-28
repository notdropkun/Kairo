import java.io.File
import java.util.Properties
import org.gradle.testing.jacoco.plugins.JacocoTaskExtension
import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
    id("com.dropbox.dropshots")
    jacoco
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
        versionCode = 5
        versionName = "1.3.0"
        testInstrumentationRunner = "com.kairos.app.HiltTestRunner"
        buildConfigField("String", "ELEVENLABS_API_KEY", "\"$elevenLabsDefaultKey\"")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        screenshotTests.create("screenshotTest") {
            engineVersion = "0.0.1-alpha16"
            targetVariants.add("debug")
            dependencies {
                implementation("androidx.compose.ui:ui-tooling:1.10.6")
                implementation("com.android.tools.screenshot:screenshot-validation-api:0.0.1-alpha16")
            }
        }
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
            // Keep repository metadata out of the distributed APK.
            vcsInfo.include = false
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
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    testImplementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("com.google.dagger:hilt-android:2.61")
    ksp("com.google.dagger:hilt-android-compiler:2.61")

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
    implementation("androidx.navigation:navigation-compose:2.10.2")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.2.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core-ktx:1.7.0")
    testImplementation("androidx.test.ext:junit:1.3.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("com.google.dagger:hilt-android-testing:2.61")
    kspTest("com.google.dagger:hilt-android-compiler:2.61")

    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:core-ktx:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.4.1")
    androidTestImplementation("com.google.dagger:hilt-android-testing:2.61")
    kspAndroidTest("com.google.dagger:hilt-android-compiler:2.61")
    androidTestImplementation("com.dropbox.dropshots:dropshots:0.6.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

jacoco {
    toolVersion = "0.8.13"
}

tasks.withType<Test>().configureEach {
    configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}

tasks.register<JacocoReport>("jacocoTestReport") {
    group = "verification"
    description = "Generates JaCoCo coverage reports for local unit tests."
    dependsOn("testDebugUnitTest")
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
    val compiledKotlin = layout.buildDirectory.dir("intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes")
    val runtimeClasses = layout.buildDirectory.dir("intermediates/classes/debug/transformDebugClassesWithAsm/dirs")
    classDirectories.setFrom(
        fileTree(runtimeClasses) {
            // Report Kotlin sources using the Hilt-transformed bytecode that the tests execute.
            include { it.isDirectory || compiledKotlin.get().file(it.path).asFile.isFile }
            exclude("**/R.class", "**/R$*.class", "**/BuildConfig.*", "**/*_Factory*", "**/*_Hilt*", "**/hilt_aggregated_deps/**")
        }
    )
    sourceDirectories.setFrom(files("src/main/java"))
    executionData.setFrom(fileTree(layout.buildDirectory.dir("jacoco")) { include("testDebugUnitTest.exec") })
}
