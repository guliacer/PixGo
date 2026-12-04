import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.pixgo.app"
    compileSdk = 36
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "com.pixgo.app"
        minSdk = 29
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"

        val oidcRedirectUri = providers.gradleProperty("PIXGO_OIDC_REDIRECT_URI").orElse("com.pixgo.app:/oauth2redirect").get()
        val parsedOidcRedirectUri = URI(oidcRedirectUri)
        require(
            parsedOidcRedirectUri.scheme == "com.pixgo.app" &&
                parsedOidcRedirectUri.host == null &&
                parsedOidcRedirectUri.path == "/oauth2redirect" &&
                parsedOidcRedirectUri.rawQuery == null &&
                parsedOidcRedirectUri.rawFragment == null
        ) { "PIXGO_OIDC_REDIRECT_URI must use the registered com.pixgo.app:/oauth2redirect custom URI" }
        manifestPlaceholders["appAuthRedirectScheme"] = parsedOidcRedirectUri.scheme
        buildConfigField("String", "GALLERY_API_BASE_URL", "\"${providers.gradleProperty("PIXGO_GALLERY_API_BASE_URL").orElse("").get()}\"")
        buildConfigField("String", "GALLERY_OIDC_CLIENT_ID", "\"${providers.gradleProperty("PIXGO_OIDC_CLIENT_ID").orElse("").get()}\"")
        buildConfigField("String", "GALLERY_OIDC_REDIRECT_URI", "\"$oidcRedirectUri\"")

        // Phase 3: 启用 Room schema 导出
        ksp {
            arg("room.schemaLocation", "$projectDir/schemas")
        }
    }

    // Release 签名：从 keystore.properties 读取（该文件已被 .gitignore 忽略，不提交）。
    // 若文件不存在（如 CI 或新克隆），自动跳过签名配置，release 构建降级为 unsigned。
    val keystorePropsFile = rootProject.file("keystore.properties")
    val keystoreProps = Properties().apply {
        if (keystorePropsFile.exists()) {
            keystorePropsFile.inputStream().use { load(it) }
        }
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                val props = keystoreProps
                storeFile = rootProject.file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (keystorePropsFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi"
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // 只打包应用实际支持的语言（中/英/日），剔除第三方库带入的 80+ 种无关语言资源。
    // 旧写法 resourceConfigurations 已弃用，改用 androidResources.localeFilters。
    androidResources {
        localeFilters += listOf("zh", "en", "ja")
    }

    lint {
        disable += "NullSafeMutableLiveData"
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.material)

    implementation(libs.core.ktx)
    implementation(libs.core.splashscreen)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)

    implementation(libs.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.work.runtime.ktx)
    implementation(libs.appauth)
    implementation(libs.hilt.work)
    ksp(libs.hilt.compiler)

    implementation(libs.libaums)

    implementation(libs.ftpserver.core)
    implementation(libs.mina.core)

    implementation(libs.profileinstaller)
    implementation(libs.datastore.preferences)

    implementation(libs.exifinterface)
    implementation(libs.okio)
    implementation(libs.kotlinx.serialization.json)

    debugImplementation(libs.compose.ui.tooling)

}
