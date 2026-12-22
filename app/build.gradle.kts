import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localKeystoreProps = Properties().apply {
    val propsFile = rootProject.file("keystore.properties")
    if (propsFile.isFile) {
        propsFile.reader(Charsets.UTF_8).use(::load)
    }
}

fun signingValue(envKey: String, vararg propKeys: String): String? {
    System.getenv(envKey)?.takeIf { it.isNotBlank() }?.let { return it }
    for (propKey in propKeys) {
        localKeystoreProps.getProperty(propKey)?.takeIf { it.isNotBlank() }?.let { return it }
    }
    return null
}

val releaseStoreFilePath = signingValue("SIGNING_KEYSTORE_PATH", "SIGNING_KEYSTORE_PATH", "storeFile")?.trim()
val releaseStoreBase64 = signingValue("SIGNING_KEYSTORE_BASE64", "SIGNING_KEYSTORE_BASE64", "storeFileBase64")
    ?.replace(Regex("\\s+"), "")
val releaseStorePassword = signingValue("SIGNING_KEYSTORE_PASSWORD", "SIGNING_KEYSTORE_PASSWORD", "storePassword")
val releaseKeyAlias = signingValue("SIGNING_KEY_ALIAS", "SIGNING_KEY_ALIAS", "keyAlias")?.trim()
val releaseKeyPassword = signingValue("SIGNING_KEY_PASSWORD", "SIGNING_KEY_PASSWORD", "keyPassword")
val releaseStoreFile = when {
    !releaseStoreFilePath.isNullOrBlank() -> {
        val f = file(releaseStoreFilePath)
        if (f.isAbsolute) f else rootProject.file(releaseStoreFilePath)
    }
    !releaseStoreBase64.isNullOrBlank() -> {
        runCatching {
            val decodedBytes = Base64.getDecoder().decode(releaseStoreBase64)
            val target = rootProject.file("build/signing/release-keystore.jks")
            target.parentFile?.mkdirs()
            if (!target.isFile || !target.readBytes().contentEquals(decodedBytes)) {
                target.writeBytes(decodedBytes)
            }
            target
        }.getOrElse { e ->
            logger.warn("Glance signing: failed to decode SIGNING_KEYSTORE_BASE64 (${e.message}); falling back to debug signing.")
            null
        }
    }
    else -> null
}
val hasReleaseSigning = releaseStoreFile != null &&
    releaseStoreFile.isFile &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    if (versionPropsFile.isFile) {
        versionPropsFile.inputStream().use(::load)
    }
}
val baseMajor = versionProps.getProperty("VERSION_MAJOR")?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 1
val baseMinor = versionProps.getProperty("VERSION_MINOR")?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0
val basePatch = versionProps.getProperty("VERSION_PATCH")?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0

val isCi = !System.getenv("CI").isNullOrBlank()
val explicitVersionName = (project.findProperty("versionName") as String?)
    ?.trim()
    ?.takeIf { it.isNotEmpty() }
val skipVersionBump = project.hasProperty("skipVersionBump")
val isAssembleReleaseRequested = gradle.startParameter.taskNames.any { task ->
    task == "assembleRelease" || task.endsWith(":assembleRelease")
}
val shouldAutoBumpPatch = !isCi && explicitVersionName == null && !skipVersionBump && isAssembleReleaseRequested
val targetPatch = if (shouldAutoBumpPatch) basePatch + 1 else basePatch

val resolvedVersionName = explicitVersionName ?: "$baseMajor.$baseMinor.$targetPatch"

fun deriveVersionCode(versionName: String): Int {
    val parts = versionName.substringBefore("-").split(".")
    val major = parts.getOrNull(0)?.toIntOrNull()?.coerceAtLeast(0) ?: baseMajor
    val minor = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 99) ?: 0
    val patch = parts.getOrNull(2)?.toIntOrNull()?.coerceIn(0, 99) ?: 0
    return (major * 10000 + minor * 100 + patch).coerceAtLeast(1)
}

val resolvedVersionCode = (project.findProperty("versionCode") as String?)
    ?.trim()
    ?.toIntOrNull()
    ?.takeIf { it > 0 }
    ?: deriveVersionCode(resolvedVersionName)

if (shouldAutoBumpPatch) {
    tasks.matching { it.name == "assembleRelease" }.configureEach {
        doLast {
            versionPropsFile.writeText(
                "VERSION_MAJOR=$baseMajor\nVERSION_MINOR=$baseMinor\nVERSION_PATCH=$targetPatch\n"
            )
            println("Glance version bumped to $resolvedVersionName (versionCode=$resolvedVersionCode)")
        }
    }
}

android {
    namespace = "com.weibotest.app"
    compileSdk = 35
    buildToolsVersion = "35.0.1"

    defaultConfig {
        applicationId = "io.github.g23p.glance"
        minSdk = 30
        targetSdk = 35
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.browser)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.foundation)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.gif)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)
    implementation(libs.media3.datasource.okhttp)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}
