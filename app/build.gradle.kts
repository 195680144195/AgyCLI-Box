import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.msls1441.agyclibox"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.msls1441.agyclibox"
        minSdk = 26
        targetSdk = 35
        versionCode = 34
        versionName = "1.2.0-rc.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isDebuggable = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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

    androidResources {
        noCompress += listOf("so")
    }

    packaging {
        jniLibs {
            // Sets android:extractNativeLibs="true" in merged manifest for Android 10+ PRoot execve()
            useLegacyPackaging = true
            pickFirsts += setOf("lib/arm64-v8a/libtermux.so")
        }
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/INDEX.LIST",
                "/META-INF/DEPENDENCIES",
            )
        }
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.miuix.ui)
    implementation(libs.miuix.preference)
    implementation(libs.miuix.icons.symbol)
    implementation(libs.miuix.material)
    implementation(libs.miuix.blur)
    implementation(libs.miuix.squircle)
    implementation(libs.miuix.glass)

    implementation(libs.termux.terminal.emulator)

    implementation(libs.commons.compress)
    implementation(libs.tukaani.xz)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
}

val rootLocalProps = rootProject.file("local.properties")
val apkTargets = mapOf(
    "packageDebug" to layout.buildDirectory.file("outputs/apk/debug/app-debug.apk"),
    "packageRelease" to layout.buildDirectory.file("outputs/apk/release/app-release.apk"),
)

apkTargets.forEach { (taskName, apkFileProvider) ->
    tasks.matching { it.name == taskName }.configureEach {
        doLast {
            val apk = apkFileProvider.get().asFile
            if (!apk.exists()) return@doLast
            val props = Properties()
            if (rootLocalProps.exists()) {
                rootLocalProps.inputStream().use { props.load(it) }
            }
            val sdkPath = props.getProperty("sdk.dir")
                ?: System.getenv("ANDROID_HOME")
                ?: System.getenv("ANDROID_SDK_ROOT")
                ?: error("Android SDK path not found in local.properties or ANDROID_HOME")
            val sdkDir = File(sdkPath)
            val buildToolsDir = File(sdkDir, "build-tools")
                .listFiles()
                ?.filter { it.isDirectory && File(it, "zipalign").exists() && File(it, "apksigner").exists() }
                ?.maxWithOrNull(
                    Comparator { a, b ->
                        val ap = a.name.split('.', '-').map { it.toIntOrNull() ?: 0 }
                        val bp = b.name.split('.', '-').map { it.toIntOrNull() ?: 0 }
                        val maxLen = maxOf(ap.size, bp.size)
                        for (i in 0 until maxLen) {
                            val cmp = (ap.getOrElse(i) { 0 }).compareTo(bp.getOrElse(i) { 0 })
                            if (cmp != 0) return@Comparator cmp
                        }
                        a.name.compareTo(b.name)
                    },
                )
                ?: error("No build-tools with zipalign & apksigner found in $sdkDir")
            val zipalign = File(buildToolsDir, "zipalign").absolutePath
            val apksigner = File(buildToolsDir, "apksigner").absolutePath
            val keystore = listOf(
                File(System.getProperty("user.home"), ".android/debug.keystore"),
                File("/root/.android/debug.keystore"),
            ).firstOrNull { it.exists() }
                ?: error("Debug keystore not found")

            val aligned = File(apk.parentFile, "${apk.nameWithoutExtension}-aligned.apk")
            check(
                ProcessBuilder(zipalign, "-P", "16", "-f", "4", apk.absolutePath, aligned.absolutePath)
                    .inheritIO()
                    .start()
                    .waitFor() == 0,
            ) { "zipalign -P 16 failed for ${apk.name}" }
            check(
                ProcessBuilder(
                    apksigner,
                    "sign",
                    "--ks",
                    keystore.absolutePath,
                    "--ks-pass",
                    "pass:android",
                    "--key-pass",
                    "pass:android",
                    "--ks-key-alias",
                    "androiddebugkey",
                    "--out",
                    apk.absolutePath,
                    aligned.absolutePath,
                ).inheritIO().start().waitFor() == 0,
            ) { "apksigner sign failed for ${apk.name}" }
            aligned.delete()
            File(apk.parentFile, "${apk.name}.idsig").delete()
        }
    }
}
