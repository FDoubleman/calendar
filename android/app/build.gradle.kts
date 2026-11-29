import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

/**
 * release 签名配置：从 `android/keystore.properties` 读取（该文件与 `android/keystore/` 均已 gitignore）。
 * 文件不存在时构建仍可继续，只是产出未签名的 release 包，避免在 CI / 新机器上直接炸掉。
 */
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        FileInputStream(keystorePropsFile).use { load(it) }
    }
}
val hasReleaseSigning = keystorePropsFile.exists() && !keystoreProps.getProperty("storeFile").isNullOrBlank()

android {
    namespace = "app.wannianli"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.wannianli"
        minSdk = 24
        targetSdk = 35
        versionCode = 37
        versionName = "0.8.24"

        // 和风天气 key：优先读 -Pqweather.key / gradle.properties，缺省用内置值
        val qweatherKey = (project.findProperty("qweather.key") as String?)
            ?: "5988e16bce934153b7692af4070391cc"
        val qweatherHost = (project.findProperty("qweather.host") as String?)
            ?: "https://devapi.qweather.com"
        buildConfigField("String", "QWEATHER_KEY", "\"$qweatherKey\"")
        buildConfigField("String", "QWEATHER_HOST", "\"$qweatherHost\"")

        // 彩云天气 token（原版数据源；优先 -Pcaiyun.token / gradle.properties）
        val caiyunToken = (project.findProperty("caiyun.token") as String?)
            ?: "g4F36JhY1mn9XyWS"
        buildConfigField("String", "CAIYUN_TOKEN", "\"$caiyunToken\"")

        // 自建服务端（阿里云）基址
        val apiBase = (project.findProperty("wnl.api") as String?)
            ?: "https://8-141-101-195.sslip.io/wnl"
        buildConfigField("String", "WNL_API_BASE", "\"$apiBase\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8 压缩 + 资源裁剪：debug 包 17 个 dex / 18MB，安装时 dexopt 太久会被系统熄屏，
            // 正式包压到 1~2 个 dex 后安装只需几秒。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(project(":core:lunar"))
    implementation(project(":core:almanac"))
    implementation(project(":core:festival"))
    implementation(project(":core:weather"))

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.animation:animation") // R23：摘要卡 AnimatedContent 平移动画
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
