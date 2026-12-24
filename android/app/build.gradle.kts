import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

val appVersion = (findProperty("terminalerVersion") as String?) ?: "1.0.0"

/** 1.2.3 -> 10203 (muss bei jeder neuen Version größer werden). */
fun versionCodeOf(version: String): Int {
    val parts = version.split(".").map { it.toIntOrNull() ?: 0 } + listOf(0, 0, 0)
    return parts[0] * 10000 + parts[1] * 100 + parts[2]
}

// Signatur für die Release-Version: aus Umgebungsvariablen (GitHub Actions) oder keystore.properties (lokal).
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(env: String, prop: String): String? =
    System.getenv(env)?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(prop)

val releaseStoreFile = signingValue("TERMINALER_KEYSTORE", "storeFile")

android {
    namespace = "de.irondrax.terminaler.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.irondrax.terminaler.mobile"
        minSdk = 26
        targetSdk = 35
        versionCode = versionCodeOf(appVersion)
        versionName = appVersion
        vectorDrawables { useSupportLibrary = true }
        resourceConfigurations += listOf("de", "en")
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                val password = signingValue("TERMINALER_KEYSTORE_PASSWORD", "storePassword")
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = password
                keyAlias = signingValue("TERMINALER_KEY_ALIAS", "keyAlias") ?: "terminaler"
                keyPassword = signingValue("TERMINALER_KEY_PASSWORD", "keyPassword") ?: password
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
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
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/versions/*/OSGI-INF/MANIFEST.MF",
                // Datentabellen von Bouncy Castle für Verfahren, die SSH nicht nutzt (Picnic, X.509-Meldungen): ~1,3 MB
                "org/bouncycastle/pqc/crypto/picnic/**",
                "org/bouncycastle/x509/**",
            )
        }
    }
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/shared-assets"))
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

// Gemeinsamer Code mit der Desktop-Version: Befehlserkennung für den Verlauf und die Farbdesigns.
val copySharedAssets by tasks.registering(Copy::class) {
    from(rootProject.file("../src/renderer")) {
        include("history-capture.js", "themes.js")
    }
    into(layout.buildDirectory.dir("generated/shared-assets/terminal"))
}
// Startskript für den grafischen Desktop: läuft auf dem Server, dasselbe wie in der Desktop-Version.
val copyDesktopScript by tasks.registering(Copy::class) {
    from(rootProject.file("../src/main/desktop-start.sh"))
    into(layout.buildDirectory.dir("generated/shared-assets/desktop"))
}
tasks.named("preBuild") { dependsOn(copySharedAssets, copyDesktopScript) }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.biometric)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.jsch)
    implementation(libs.bouncycastle)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.sshd.core)
    // Bildschirmfotos der Oberfläche ohne Emulator (./gradlew recordRoborazziDebug)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}
