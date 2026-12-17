import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
}

// Build-time config: local.properties (never committed) or -P / environment for CI.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun setting(name: String, env: String): String =
    (project.findProperty(name) as String?) ?: localProps.getProperty(name) ?: System.getenv(env) ?: ""

val proxyUrl = setting("exploded.proxyUrl", "EXPLODED_PROXY_URL").trimEnd('/')
require(proxyUrl.isEmpty() || Regex("https://[a-zA-Z0-9.-]+(:[0-9]+)?(/[a-zA-Z0-9_./-]+)?").matches(proxyUrl)) {
    "exploded.proxyUrl must be an HTTPS base URL without credentials, query parameters or fragments"
}

android {
    namespace = "com.lennie.exploded"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "com.lennie.exploded"
        minSdk = 35
        targetSdk = 35
        versionCode = 6
        versionName = "2.3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters.add("arm64-v8a") }
        // Empty means "generation not configured": the Library still works fully offline.
        buildConfigField("String", "PROXY_BASE_URL", "\"$proxyUrl\"")
    }

    signingConfigs {
        create("release") {
            val ks = setting("exploded.keystore", "EXPLODED_KEYSTORE")
            if (ks.isNotEmpty()) {
                storeFile = file(ks)
                storePassword = setting("exploded.keystorePassword", "EXPLODED_KEYSTORE_PASSWORD")
                keyAlias = setting("exploded.keyAlias", "EXPLODED_KEY_ALIAS")
                keyPassword = setting("exploded.keyPassword", "EXPLODED_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8 stays off: the PICO Spatial SDK binds to on-device runtime classes and its
            // keep rules are not published. Keep SDK bindings intact.
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (setting("exploded.keystore", "EXPLODED_KEYSTORE").isNotEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    // Room's exported schemas: read by MigrationTestHelper on device and by MigrationSqlTest on the JVM.
    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
    lint {
        warningsAsErrors = false
        abortOnError = true
        checkDependencies = false
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":domain"))
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.spatial.bom))
    implementation(libs.spatial.core)
    implementation(libs.spatial.ui.platform)
    implementation(libs.spatial.ui.foundation)
    implementation(libs.spatial.ui.design)
    implementation(libs.spatial.ui.sense)
    implementation(libs.spatial.ui.tracking)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appcompat)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.okhttp)
    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.sqlite.jdbc)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}

configurations.all {
    resolutionStrategy {
        // SpatialUI ships its own Compose UI/foundation builds; exclude the stock ones (PICO template).
        exclude("androidx.compose.ui", "ui")
        exclude("androidx.compose.ui", "ui-graphics")
        exclude("androidx.compose.ui", "ui-text")
        exclude("androidx.compose.foundation", "foundation")
    }
}

// Local tests read the bundled exhibits and exported Room schemas directly from disk.
tasks.withType<Test>().configureEach {
    inputs.dir("src/main/assets/curated")
    inputs.dir("schemas")
}
