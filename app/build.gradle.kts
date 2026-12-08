import com.android.build.api.artifact.SingleArtifact
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    // Toolchain differs from SKAR_PROJECT_SPEC.md section 4 (AGP 8.5.2 / Kotlin 1.9.24 / SDK 34):
    // the rich text editor library (compose-rich-editor 1.2.x) needs compileSdk 37,
    // Compose 1.12 and Kotlin 2.4, so this app uses AGP 9.5, Kotlin 2.4 and SDK 37
    // (37.2, because Coil and other current AndroidX libraries require it).
    namespace = "com.skar.indexed"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.skar.indexed"
        // 26 rather than 24: adaptive launcher icons only, and java.time without desugaring.
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    androidResources {
        // Lists English and Lithuanian for the per-app language setting (Android 13+);
        // the default language is set in res/resources.properties.
        generateLocaleConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Signed with the debug key so the APK can be installed directly from GitHub releases.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

// Name the release APK after the project: app/build/outputs/apk/release/SKAR_android_indexed.apk.
// AGP 9 removed the applicationVariants API that the SKAR spec's rename block uses,
// so the finished APK is copied under the project name instead.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val apkDir = variant.artifacts.get(SingleArtifact.APK)
        val loader = variant.artifacts.getBuiltArtifactsLoader()
        val target = layout.buildDirectory.file("outputs/apk/release/SKAR_android_indexed.apk")
        val copyTask = tasks.register("copyNamedReleaseApk") {
            inputs.files(apkDir)
            outputs.file(target)
            doLast {
                val built = loader.load(apkDir.get()) ?: error("No release APK found")
                val apk = File(built.elements.single().outputFile)
                apk.copyTo(target.get().asFile, overwrite = true)
            }
        }
        afterEvaluate {
            tasks.named("assembleRelease") { finalizedBy(copyTask) }
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    // Only the core icon set; the few other icons the app uses are copied into ui/icons.
    implementation(libs.compose.material.icons.core)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.richeditor.compose)
    implementation(libs.ksoup.entities)
    implementation(libs.coil.compose)
    implementation(libs.androidx.exifinterface)
}
