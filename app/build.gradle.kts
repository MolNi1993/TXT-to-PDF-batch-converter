import java.io.InputStreamReader
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// ---------------------------------------------------------------------------
// Optional local configuration files (never committed, see .gitignore):
//
//  private-flavor.properties  -> enables the additional "privat" edition
//                                (own applicationId, name, German default,
//                                own signing key)
//  github-signing.properties  -> release signing key of the "github" edition
//
// Without these files the project builds the "github" edition only.
// ---------------------------------------------------------------------------
fun loadProps(name: String): Properties = Properties().apply {
    val f = rootProject.file(name)
    if (f.exists()) f.inputStream().use { load(InputStreamReader(it, Charsets.UTF_8)) }
}

fun expandPath(path: String): File {
    val home = System.getProperty("user.home")
    val p = if (path.startsWith("~")) home + path.substring(1) else path
    val f = File(p)
    return if (f.isAbsolute) f else rootProject.file(p)
}

val privateProps = loadProps("private-flavor.properties")
val hasPrivateEdition = privateProps.getProperty("applicationId") != null
val githubSigningProps = loadProps("github-signing.properties")
val hasGithubSigning = githubSigningProps.getProperty("storeFile") != null

android {
    namespace = "app.txttopdf"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.txttopdf"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "2.0"
    }

    signingConfigs {
        if (hasPrivateEdition) {
            create("privat") {
                val override = findProperty("privateStoreFile") as String?
                storeFile = expandPath(override ?: privateProps.getProperty("storeFile"))
                storePassword = privateProps.getProperty("storePassword")
                keyAlias = privateProps.getProperty("keyAlias")
                keyPassword = privateProps.getProperty("keyPassword")
                enableV1Signing = false
                enableV2Signing = true
            }
        }
        if (hasGithubSigning) {
            create("github") {
                storeFile = expandPath(githubSigningProps.getProperty("storeFile"))
                storePassword = githubSigningProps.getProperty("storePassword")
                keyAlias = githubSigningProps.getProperty("keyAlias")
                keyPassword = githubSigningProps.getProperty("keyPassword")
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    flavorDimensions += "edition"
    productFlavors {
        create("github") {
            dimension = "edition"
            resValue("string", "app_name", "TXT → PDF")
            buildConfigField("String", "DEFAULT_LANGUAGE", "\"en\"")
            buildConfigField("boolean", "SHOW_LANGUAGE_PICKER_ON_FIRST_START", "true")
            buildConfigField("String", "EDITION", "\"github\"")
            if (hasGithubSigning) signingConfig = signingConfigs.getByName("github")
        }
        if (hasPrivateEdition) {
            create("privat") {
                dimension = "edition"
                applicationId = privateProps.getProperty("applicationId")
                resValue("string", "app_name", privateProps.getProperty("appName"))
                buildConfigField("String", "DEFAULT_LANGUAGE", "\"de\"")
                buildConfigField("boolean", "SHOW_LANGUAGE_PICKER_ON_FIRST_START", "false")
                buildConfigField("String", "EDITION", "\"privat\"")
                signingConfig = signingConfigs.getByName("privat")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.documentfile:documentfile:1.0.1")

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.google.android.material:material:1.12.0")

    testImplementation("junit:junit:4.13.2")
}
