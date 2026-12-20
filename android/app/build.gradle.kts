import java.util.Properties
plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    namespace = "dev.latex2image.android"
    compileSdk = 35
    // 本机只有 build-tools 34，显式锁定避免 AGP 去联网拉 35
    buildToolsVersion = "34.0.0"

    defaultConfig {
        applicationId = "dev.latex2image.android"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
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

    // 与桌面端共享同一份识别/归一化源码（不是副本，是同一目录）。
    // 好处：两端行为严格一致，且避开 JVM 库与 Android 的 variant 匹配问题。
    sourceSets {
        getByName("main") {
            java.srcDir("../../core/src/main/kotlin")
            kotlin.srcDir("../../core/src/main/kotlin")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/*.version", "META-INF/*.kotlin_module",
                "**/kotlin/**", "DebugProbesKt.bin",
            )
        }
    }

    lint {
        // 常驻通知/前台服务类型等检查在新 SDK 上较严，先不作为失败条件
        abortOnError = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // 纯 Canvas 的 JLaTeXMath 移植版：不碰 AWT，可直接画进 Bitmap 导出 PNG
    implementation("ru.noties:jlatexmath-android:0.2.0")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlin:kotlin-test")
}

// ---------- Release 签名 ----------
// 有 keystore.properties 就用它签名（发布时提供）；没有则产出 unsigned APK，
// 这样 CI 与本地都不会因为缺密钥而构建失败。
val keystoreProps = File(rootDir, "keystore.properties")
if (keystoreProps.exists()) {
    val props = Properties().apply { keystoreProps.inputStream().use { load(it) } }
    android.signingConfigs.create("release") {
        storeFile = rootProject.file(props.getProperty("storeFile"))
        storePassword = props.getProperty("storePassword")
        keyAlias = props.getProperty("keyAlias")
        keyPassword = props.getProperty("keyPassword")
    }
    android.buildTypes.getByName("release") {
        signingConfig = android.signingConfigs.getByName("release")
    }
}
