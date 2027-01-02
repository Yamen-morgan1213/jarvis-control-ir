import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystoreProps = Properties()
val localKeystorePropsFile = file("/home/antigravity/.jarvis-keystore/keystore.properties")
val repoKeystorePropsFile = rootProject.file("keystore.properties")
when {
    repoKeystorePropsFile.exists() -> FileInputStream(repoKeystorePropsFile).use { keystoreProps.load(it) }
    localKeystorePropsFile.exists() -> FileInputStream(localKeystorePropsFile).use { keystoreProps.load(it) }
}

val prelinkedTokenProp = (project.findProperty("jarvisPrelinkedToken") as String?) ?: ""
val defaultRelayUrlProp = (project.findProperty("jarvisRelayUrl") as String?)
    ?: "https://jarvis-control-ir-relay.yamenebrahim01.workers.dev"

android {
    namespace = "com.jarvis.controlir"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jarvis.controlir"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "2.1.0"

        buildConfigField("String", "DEFAULT_RELAY_URL", "\"$defaultRelayUrlProp\"")
        buildConfigField("String", "GITHUB_REPO", "\"Yamen-morgan1213/jarvis-control-ir\"")
        buildConfigField("String", "PRELINKED_TOKEN", "\"$prelinkedTokenProp\"")

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            val envPath = System.getenv("KEYSTORE_FILE")
            val storeFilePath = envPath ?: keystoreProps.getProperty("storeFile")
            if (!storeFilePath.isNullOrBlank() && file(storeFilePath).exists()) {
                storeFile = file(storeFilePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD") ?: keystoreProps.getProperty("storePassword")
                keyAlias = System.getenv("KEY_ALIAS") ?: keystoreProps.getProperty("keyAlias")
                keyPassword = System.getenv("KEY_PASSWORD") ?: keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val relSigning = signingConfigs.getByName("release")
            if (relSigning.storeFile != null) {
                signingConfig = relSigning
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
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
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.02.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.json:json:20240303")
}
