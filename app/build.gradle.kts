import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.ksp)
}

// 高德 API Key：优先读 local.properties（已 gitignore），其次 -PAMAP_API_KEY=xxx 覆盖
val amapApiKey: String = run {
    val local = Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) file.inputStream().use { load(it) }
    }
    local.getProperty("AMAP_API_KEY")
        ?: (project.findProperty("AMAP_API_KEY") as String?)
        ?: "PLACEHOLDER_AMAP_API_KEY"
}

android {
    namespace = "com.example.parkinglotnavigation"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.parkinglotnavigation"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "2.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // 后端服务地址：默认 127.0.0.1:8080（与后端 server.port 默认值一致），
        // 配合 `adb reverse tcp:8080 tcp:8080` 使用（模拟器/真机通用）；
        // 若后端改了 SERVER_PORT，这里用 -PAPI_BASE_URL=http://10.0.2.2:8080 或局域网 IP 同步覆盖
        val apiBaseUrl = (project.findProperty("API_BASE_URL") as String?) ?: "http://127.0.0.1:8080"
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")

        manifestPlaceholders["AMAP_API_KEY"] = amapApiKey
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    // navi-3dmap 已内置定位 SDK，无需再单独依赖 amap-location（否则会重复类）
    implementation(libs.amap.navi)
    // 本地数据库：车场/楼层/车位快照缓存、预约记录、收藏
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}