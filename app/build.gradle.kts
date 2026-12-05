import java.net.URL
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val discordSdkFile = layout.buildDirectory.file("generated/discord-sdk/discord_partner_sdk.aar")
val downloadDiscordSdk by tasks.registering {
    val outputFile = discordSdkFile
    outputs.file(outputFile)
    doLast {
        val target = outputFile.get().asFile
        if (target.exists()) {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(target.readBytes()).joinToString("") { "%02x".format(it) }
            if (digest == "ea4c080cc7c5ddeccab58f3bdf5682a3e18a7a84a815bb0f33609bfcafba3f99") {
                return@doLast
            }
            target.delete()
        }

        target.parentFile.mkdirs()
        val temporary = target.resolveSibling(target.name + ".download")
        try {
            URL("https://github.com/Mr-Rex69/resonance-android/releases/download/additional_info/discord_partner_sdk.aar")
                .openStream().use { input -> temporary.outputStream().use(input::copyTo) }

            val digest = MessageDigest.getInstance("SHA-256")
                .digest(temporary.readBytes()).joinToString("") { "%02x".format(it) }
            check(digest == "ea4c080cc7c5ddeccab58f3bdf5682a3e18a7a84a815bb0f33609bfcafba3f99") {
                "Discord Social SDK download checksum mismatch; refusing to use the file."
            }
            check(temporary.length() > 1_000_000L) {
                "Discord Social SDK download is unexpectedly small."
            }
            temporary.renameTo(target)
        } finally {
            temporary.delete()
        }
    }
}

android {
    namespace = "app.resonance"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.resonance"
        minSdk = 26
        targetSdk = 35
        versionCode = System.getenv("APP_VERSION_CODE")?.toIntOrNull() ?: 1000004
        versionName = System.getenv("APP_VERSION_NAME") ?: "1.0.4"
        externalNativeBuild {
            cmake { cppFlags += "-std=c++20" }
        }
    }
    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("RELEASE_STORE_FILE") ?: "missing-release-key.jks")
            storePassword = System.getenv("RELEASE_STORE_PASSWORD") ?: ""
            keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: ""
            keyPassword = System.getenv("RELEASE_KEY_PASSWORD") ?: ""
        }
    }
    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }
    buildFeatures {
        compose = true
        prefab = true
        buildConfig = true
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

tasks.matching { it.name == "preBuild" || it.name.startsWith("configureCMake") || it.name.startsWith("externalNativeBuild") }.configureEach {
    dependsOn(downloadDiscordSdk)
}

dependencies {
    implementation(files(discordSdkFile))
    implementation(platform("androidx.compose:compose-bom:2025.05.00"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
    implementation("dev.chrisbanes.haze:haze:1.6.10")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
