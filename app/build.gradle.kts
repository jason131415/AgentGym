import org.jetbrains.kotlin.gradle.dsl.JvmTarget

private val productionSigningNames = listOf(
    "AGENTGYM_SIGNING_STORE_FILE",
    "AGENTGYM_SIGNING_STORE_PASSWORD",
    "AGENTGYM_SIGNING_KEY_ALIAS",
    "AGENTGYM_SIGNING_KEY_PASSWORD",
)
private val productionSigningEnv = productionSigningNames.associateWith(System::getenv)
private val presentSigningNames = productionSigningEnv.filterValues { it != null }.keys
private val missingSigningNames = productionSigningEnv.filterValues { it.isNullOrEmpty() }.keys
if (presentSigningNames.isNotEmpty() && missingSigningNames.isNotEmpty()) {
    throw GradleException(
        "production signing environment is incomplete; missing: ${missingSigningNames.joinToString(", ")}"
    )
}
private val hasProductionSigning = presentSigningNames.size == productionSigningNames.size

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.jason.agentgym"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.jason.agentgym"
        minSdk = 24
        targetSdk = 37
        // V1.2 source candidate; production signing and publication are separate gates.
        versionCode = 11
        versionName = "1.4.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Preserve the existing runner configuration. UI tests also reset their
        // own user data; successful execution must be verified from result XML.
        testInstrumentationRunnerArguments["clearPackageData"] = "perTest"
    }

    testOptions {
        // AG-BEG-02 closeout: the perTest runner arg is a no-op without the
        // AndroidX Test Orchestrator — without it, tests share app state in one
        // process and the beginner-loop tests pollute each other.
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }

    if (hasProductionSigning) {
        signingConfigs {
            create("release") {
                storeFile = file(requireNotNull(productionSigningEnv["AGENTGYM_SIGNING_STORE_FILE"]))
                storePassword = productionSigningEnv["AGENTGYM_SIGNING_STORE_PASSWORD"]
                keyAlias = productionSigningEnv["AGENTGYM_SIGNING_KEY_ALIAS"]
                keyPassword = productionSigningEnv["AGENTGYM_SIGNING_KEY_PASSWORD"]
            }
        }
    }

    buildTypes {
        release {
            if (hasProductionSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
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
        // Expose VERSION_NAME / VERSION_CODE to the About page and tests so the
        // displayed version can never drift from the built artifact.
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // Compose
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)

    // AndroidX core / activity
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    // Navigation3 (type-safe routing; requires kotlinx-serialization for route keys)
    implementation(libs.navigation3.runtime)
    implementation(libs.navigation3.ui)
    implementation(libs.kotlinx.serialization.core)
    // Strict content-package JSON parsing (P0-03 DTOs) + complex-field JSON encoding
    implementation(libs.kotlinx.serialization.json)

    // Lifecycle
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)

    // DataStore (theme preference persistence)
    implementation(libs.datastore.preferences)

    // Room3 (infrastructure only in P1-01: TEMP INFRA database, no business tables)
    implementation(libs.room3.runtime)
    ksp(libs.room3.compiler)

    // Room3 in androidTest: the v2->v3 migration test builds a real v2 Room
    // database (test-only @Database class) to seed P1-02 content.
    kspAndroidTest(libs.room3.compiler)

    // WorkManager (+ Hilt integration; no business workers in P1-01)
    implementation(libs.work.runtime.ktx)
    implementation(libs.hilt.work)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Unit tests
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    // Instrumented tests
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestUtil(libs.androidx.test.orchestrator)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.compose.ui.test.junit4)

    // Debug tooling
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
}
