import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.net.URI
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.aboutlibraries.android)
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}

val discordApplicationId =
    (
        localProperties.getProperty("DISCORD_CLIENT_ID")
            ?: localProperties.getProperty("DISCORD_APPLICATION_ID")
            ?: System.getenv("DISCORD_CLIENT_ID")
            ?: System.getenv("DISCORD_APPLICATION_ID")
            ?: "1165706613961789445"
        ).trim()
val discordApplicationIdLong = discordApplicationId.toLongOrNull() ?: 1165706613961789445L
val discordRedirectScheme = "discord-$discordApplicationId"
val releaseKeystoreFile = rootProject.file("app/keystore/release.keystore")
val releaseStorePassword =
    localProperties.getProperty("STORE_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: System.getenv("STORE_PASSWORD")?.takeIf { it.isNotBlank() }
val releaseKeyAlias =
    localProperties.getProperty("ALIAS")?.takeIf { it.isNotBlank() }
        ?: System.getenv("ALIAS")?.takeIf { it.isNotBlank() }
val releaseKeyPassword =
    localProperties.getProperty("KEY_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() }

val hasReleaseSigningConfig =
    releaseKeystoreFile.isFile &&
            releaseStorePassword != null &&
            releaseKeyAlias != null &&
            releaseKeyPassword != null

val isCanary = findProperty("canary")?.toString()?.toBoolean() == true
val configuredAppVersionName =
    providers.gradleProperty("appVersionName").orNull?.trim()?.takeIf { it.isNotEmpty() } ?: "1.0"
val configuredAppVersionCode =
    providers.gradleProperty("appVersionCode").orNull?.toIntOrNull() ?: 8

android {
    namespace = "moe.rukamori.archivetune"
    compileSdk = 37

    defaultConfig {
    applicationId = "re.muwmix.yumaplayer"
        minSdk = 26
        targetSdk = 36
        versionCode = configuredAppVersionCode
        versionName = configuredAppVersionName

        manifestPlaceholders["appName"] = "@string/app_name"

        val nightlyVersionName = findProperty("nightlyVersionName")?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val canaryDate = nightlyVersionName?.replace(Regex("[^0-9]"), "")?.takeIf { it.isNotEmpty() }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        val lastfmApiKey =
            localProperties.getProperty("LASTFM_API_KEY")
                ?: System.getenv("LASTFM_API_KEY")
                ?: ""
        val lastfmSecret =
            localProperties.getProperty("LASTFM_SECRET")
                ?: System.getenv("LASTFM_SECRET")
                ?: ""
        buildConfigField("String", "LASTFM_API_KEY", "\"$lastfmApiKey\"")
        buildConfigField("String", "LASTFM_SECRET", "\"$lastfmSecret\"")

        val togetherBearerToken =
            localProperties.getProperty("TOGETHER_BEARER_TOKEN")
                ?: System.getenv("TOGETHER_BEARER_TOKEN")
                ?: ""
        buildConfigField("String", "TOGETHER_BEARER_TOKEN", "\"$togetherBearerToken\"")

        val canvasBearerToken =
            localProperties.getProperty("CANVAS_BEARER_TOKEN")
                ?: System.getenv("CANVAS_BEARER_TOKEN")
                ?: ""
        buildConfigField("String", "CANVAS_BEARER_TOKEN", "\"$canvasBearerToken\"")

        val canvasTidalToken =
            localProperties.getProperty("CANVAS_TIDAL_TOKEN")
                ?: System.getenv("CANVAS_TIDAL_TOKEN")
                ?: ""
        buildConfigField("String", "CANVAS_TIDAL_TOKEN", "\"$canvasTidalToken\"")

        val extractorBearer =
            localProperties.getProperty("EXTRACTOR_BEARER")
                ?: System.getenv("EXTRACTOR_BEARER")
                ?: ""
        buildConfigField("String", "EXTRACTOR_BEARER", "\"$extractorBearer\"")

        val nightlyBuildHash =
            (
                canaryDate
                    ?: localProperties.getProperty("NIGHTLY_BUILD_HASH")
                    ?: System.getenv("NIGHTLY_BUILD_HASH")
                    ?: ""
                ).trim()
        buildConfigField("String", "NIGHTLY_BUILD_HASH", "\"$nightlyBuildHash\"")
        buildConfigField("String", "DISTRIBUTION", "\"gms\"")
        buildConfigField("boolean", "UPDATER_AVAILABLE", "true")

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    flavorDimensions += listOf("distribution", "device", "abi")
    productFlavors {
        create("gms") {
            dimension = "distribution"
            isDefault = true
            buildConfigField("String", "DISTRIBUTION", "\"gms\"")
            buildConfigField("boolean", "UPDATER_AVAILABLE", "true")
            buildConfigField("String", "DISCORD_APPLICATION_ID", "\"$discordApplicationId\"")
            buildConfigField("long", "DISCORD_APPLICATION_ID_LONG", "${discordApplicationIdLong}L")
            buildConfigField("String", "DISCORD_REDIRECT_SCHEME", "\"$discordRedirectScheme\"")
            manifestPlaceholders["discordRedirectScheme"] = discordRedirectScheme
        }
        create("foss") {
            dimension = "distribution"
            buildConfigField("String", "DISTRIBUTION", "\"foss\"")
            buildConfigField("boolean", "UPDATER_AVAILABLE", "true")
            buildConfigField("String", "DISCORD_APPLICATION_ID", "\"$discordApplicationId\"")
            buildConfigField("long", "DISCORD_APPLICATION_ID_LONG", "${discordApplicationIdLong}L")
            buildConfigField("String", "DISCORD_REDIRECT_SCHEME", "\"$discordRedirectScheme\"")
            manifestPlaceholders["discordRedirectScheme"] = discordRedirectScheme
        }
        create("mobile") {
            dimension = "device"
            buildConfigField("String", "DEVICE", "\"mobile\"")
        }
        create("tv") {
            dimension = "device"
            buildConfigField("String", "DEVICE", "\"tv\"")
        }
        create("universal") {
            dimension = "abi"
            ndk {
                abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            }
            buildConfigField("String", "ARCHITECTURE", "\"universal\"")
        }
        create("arm64") {
            dimension = "abi"
            ndk { abiFilters += "arm64-v8a" }
            buildConfigField("String", "ARCHITECTURE", "\"arm64\"")
        }
        create("armeabi") {
            dimension = "abi"
            ndk { abiFilters += "armeabi-v7a" }
            buildConfigField("String", "ARCHITECTURE", "\"armeabi\"")
        }
        create("x86") {
            dimension = "abi"
            ndk { abiFilters += "x86" }
            buildConfigField("String", "ARCHITECTURE", "\"x86\"")
        }
        create("x86_64") {
            dimension = "abi"
            ndk { abiFilters += "x86_64" }
            buildConfigField("String", "ARCHITECTURE", "\"x86_64\"")
        }
    }

    signingConfigs {
        create("release") {
            if (hasReleaseSigningConfig) {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            // This branch is an isolated AI rebuild. Never install over the official app.
            applicationIdSuffix = if (isCanary) ".ia_rebuild.canary" else ".ia_rebuild"
            if (isCanary) {
                manifestPlaceholders["appName"] = "@string/app_name_canary"
            } else {
                manifestPlaceholders["appName"] = "@string/app_name"
            }

            signingConfig = if (hasReleaseSigningConfig) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }

            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }

        create("profile") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            isProfileable = true
        }

        debug {
            // Separate package from both the official release and legacy debug builds.
            applicationIdSuffix = ".ia_rebuild.debug"
            isDebuggable = true
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
        prefab = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        lintConfig = file("lint.xml")
        warningsAsErrors = false
        abortOnError = false
        checkDependencies = false
    }

    androidResources {
        generateLocaleConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
            keepDebugSymbols += listOf(
                "**/libandroidx.graphics.path.so",
                "**/libdatastore_shared_counter.so"
            )
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/NOTICE.md"
            excludes += "META-INF/CONTRIBUTORS.md"
            excludes += "META-INF/LICENSE.md"
        }
    }

}

kotlin {
    jvmToolchain(21)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}


/*
 * Bundle the Portuguese speech recognizer and male offline voice inside the APK.
 * Model downloads happen on the build runner, never on the user's phone.
 */
val keuVoiceAssetsDir = layout.buildDirectory.dir("generated/keumusicVoiceAssets/main").get().asFile
val prepareKeuVoiceAssets by tasks.registering {
    outputs.dir(keuVoiceAssetsDir)
    doLast {
        val assetsRoot = keuVoiceAssetsDir
        val whisperTarget = File(assetsRoot, "keumusic-voice/whisper-tiny")
        val piperTarget = File(assetsRoot, "keumusic-voice/piper-pt-br-cadu-medium")
        val complete = listOf(
            File(whisperTarget, "tiny-encoder.int8.onnx").let { it.isFile && it.length() > 10_000_000L },
            File(whisperTarget, "tiny-decoder.int8.onnx").let { it.isFile && it.length() > 80_000_000L },
            File(whisperTarget, "tiny-tokens.txt").let { it.isFile && it.length() > 700_000L },
            File(piperTarget, "pt_BR-cadu-medium.onnx").let { it.isFile && it.length() > 20_000_000L },
            File(piperTarget, "tokens.txt").let { it.isFile && it.length() > 500L },
            File(piperTarget, "espeak-ng-data/phontab").let { it.isFile && it.length() > 100L },
        ).all { it }
        if (complete) return@doLast

        val work = File(layout.buildDirectory.get().asFile, "keumusicVoiceModelBuild").apply {
            deleteRecursively()
            mkdirs()
        }

        fun download(url: String, name: String, expectedSha256: String? = null): File {
            val destination = File(work, name)
            val connection = URI(url).toURL().openConnection() as java.net.HttpURLConnection
            connection.connectTimeout = 30_000
            connection.readTimeout = 120_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "KeuMusic-Android-Build")
            try {
                connection.connect()
                check(connection.responseCode in 200..299) {
                    "Could not download bundled KeuMusic voice asset: HTTP ${connection.responseCode}"
                }
                connection.inputStream.use { input ->
                    destination.outputStream().buffered().use { output ->
                        val buffer = ByteArray(128 * 1024)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            total += count
                            if (total % (16L * 1024L * 1024L) < count) {
                                logger.lifecycle("KeuMusic voice assets: ${name} ${total / (1024 * 1024)} MB")
                            }
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            check(destination.isFile && destination.length() > 1_000_000L) {
                "Bundled KeuMusic asset download is incomplete: $name"
            }
            if (expectedSha256 != null) {
                val messageDigest = MessageDigest.getInstance("SHA-256")
                destination.inputStream().buffered().use { input ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        messageDigest.update(buffer, 0, count)
                    }
                }
                val digest = messageDigest.digest().joinToString("") { "%02x".format(it) }
                check(digest.equals(expectedSha256, ignoreCase = true)) {
                    "SHA-256 validation failed for bundled KeuMusic asset $name"
                }
            }
            return destination
        }

        fun extractTar(archive: File, destination: File) {
            destination.mkdirs()
            val process = ProcessBuilder(
                "tar", "-xjf", archive.absolutePath, "-C", destination.absolutePath,
            ).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            check(process.waitFor() == 0) { "Could not extract ${archive.name}: $output" }
        }

        fun extractZip(archive: File, destination: File) {
            destination.mkdirs()
            val process = ProcessBuilder(
                "unzip", "-q", archive.absolutePath, "-d", destination.absolutePath,
            ).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            check(process.waitFor() == 0) { "Could not extract ${archive.name}: $output" }
        }

        val whisperArchive = download(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.tar.bz2",
            "whisper-tiny.tar.bz2",
        )
        val whisperExtracted = File(work, "whisper-extracted")
        extractTar(whisperArchive, whisperExtracted)
        fun findFile(root: File, name: String): File =
            root.walkTopDown().firstOrNull { it.isFile && it.name == name }
                ?: error("Required bundled model file is missing: $name")
        whisperTarget.mkdirs()
        listOf("tiny-encoder.int8.onnx", "tiny-decoder.int8.onnx", "tiny-tokens.txt")
            .forEach { findFile(whisperExtracted, it).copyTo(File(whisperTarget, it), overwrite = true) }

        val piperArchive = download(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-pt_BR-cadu-medium.tar.bz2",
            "piper-cadu-medium.tar.bz2",
            "aba78157d4b89acc17ddef15a70f4b2474f4c189d4de6035002ac7fec9d5d303",
        )
        val piperExtracted = File(work, "piper-extracted")
        extractTar(piperArchive, piperExtracted)
        piperTarget.mkdirs()
        listOf("pt_BR-cadu-medium.onnx", "tokens.txt")
            .forEach { findFile(piperExtracted, it).copyTo(File(piperTarget, it), overwrite = true) }

        val espeakArchive = download(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/espeak-ng-data.zip",
            "espeak-ng-data.zip",
            "bc4525eafe31b4e3f5e43aea495f3169e97dd2544f1bbfe95514ce8a61baee39",
        )
        val espeakExtracted = File(work, "espeak-extracted")
        extractZip(espeakArchive, espeakExtracted)
        val phontab = findFile(espeakExtracted, "phontab")
        phontab.parentFile!!.copyRecursively(File(piperTarget, "espeak-ng-data"), overwrite = true)

        check(listOf(
            File(whisperTarget, "tiny-encoder.int8.onnx").let { it.isFile && it.length() > 10_000_000L },
            File(whisperTarget, "tiny-decoder.int8.onnx").let { it.isFile && it.length() > 80_000_000L },
            File(whisperTarget, "tiny-tokens.txt").let { it.isFile && it.length() > 700_000L },
            File(piperTarget, "pt_BR-cadu-medium.onnx").let { it.isFile && it.length() > 20_000_000L },
            File(piperTarget, "tokens.txt").let { it.isFile && it.length() > 500L },
            File(piperTarget, "espeak-ng-data/phontab").let { it.isFile && it.length() > 100L },
        ).all { it }) {
            "The bundled KeuMusic voice assets failed validation."
        }
        logger.lifecycle("Bundled offline Portuguese recognition and male voice assets are ready for the APK.")
    }
}

android.sourceSets.getByName("main").assets.srcDir(keuVoiceAssetsDir)
tasks.named("preBuild").configure {
    dependsOn(prepareKeuVoiceAssets)
}

val sherpaVersion = "1.13.8"
val sherpaAar = file("libs/sherpa-onnx-$sherpaVersion.aar")
val sherpaSha256 = "633c24321e06b1fe79feafa03ea16cbc0f8a286641e2da3559bac91bdb13bd96"

val fetchSherpaOnnx by tasks.registering {
    description = "Downloads the pinned sherpa-onnx Android runtime used by the KeuMusic AI voice engine."
    outputs.file(sherpaAar)
    doLast {
        val url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaVersion/sherpa-onnx-$sherpaVersion.aar"
        logger.lifecycle("Downloading $url")
        val part = File(sherpaAar.path + ".part")
        sherpaAar.parentFile.mkdirs()
        URI(url).toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
        val digest = MessageDigest.getInstance("SHA-256").digest(part.readBytes())
            .joinToString("") { "%02x".format(it) }
        if (digest != sherpaSha256) {
            part.delete()
            throw GradleException("sherpa-onnx download is corrupt (sha256 $digest)")
        }
        if (!part.renameTo(sherpaAar)) throw GradleException("Could not install sherpa-onnx AAR")
    }
}

dependencies {
    implementation(libs.media3.ui)

implementation(libs.androidx.foundation.layout)
    implementation(libs.animation.core)
    implementation(libs.foundation.layout)
    //    implementation(libs.app.update.ktx)
    implementation(libs.guava)
    implementation(libs.coroutines.guava)
    implementation(libs.concurrent.futures)

    implementation(libs.activity)
    implementation(libs.core.splashscreen)
    implementation(libs.navigation)
    implementation(libs.hilt.navigation)
    implementation(libs.datastore)
    implementation(libs.work.runtime)
    implementation("androidx.browser:browser:1.10.0")
    implementation("org.apache.commons:commons-compress:1.27.1")

    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.util)
    compileOnly("androidx.compose.ui:ui-tooling-preview:${libs.versions.compose.get()}")
    debugImplementation("androidx.compose.ui:ui-tooling-preview:${libs.versions.compose.get()}")
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.compose.animation)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.reorderable)

    implementation(libs.viewmodel)
    implementation(libs.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)

    implementation(libs.material3)
    implementation(libs.palette)
    implementation(libs.androidsvg)
    implementation(libs.aboutlibraries.core)
    implementation(libs.markwon.core)
    implementation(libs.markwon.ext.strikethrough)
    implementation(libs.markwon.ext.tables)
    implementation(libs.markwon.ext.tasklist)
    implementation(libs.markwon.html)
    implementation(libs.markwon.image)
    implementation(libs.markwon.linkify)
    implementation(libs.markwon.simple.ext)

    implementation(libs.coil)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.okhttp)

    implementation(libs.shimmer)
    implementation(libs.lottie.compose)
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.graphics.shapes)

    implementation(libs.google.material)

    // Glance Widget support
    implementation("androidx.glance:glance:1.1.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")

    implementation(libs.media3)
    implementation(libs.newpipe.extractor)
    implementation("androidx.media3:media3-exoplayer-hls:${libs.versions.media3.get()}")
    implementation("androidx.media3:media3-exoplayer-dash:${libs.versions.media3.get()}")
    implementation(libs.media3.session)
    implementation(libs.media3.okhttp)
    implementation("androidx.media3:media3-ui:${libs.versions.media3.get()}")
    implementation("androidx.media3:media3-ui-compose:${libs.versions.media3.get()}")
    add("gmsImplementation", libs.media3.cast)
    add("gmsImplementation", libs.mediarouter)
    implementation(libs.squigglyslider)

    implementation(libs.room.runtime)
    implementation(libs.kuromoji.ipadic)
    ksp(libs.room.compiler)
    implementation(libs.room.ktx)

    implementation(libs.apache.lang3)

    implementation(libs.hilt)
    implementation(libs.re2j)
    annotationProcessor(libs.kotlin.metadata.jvm)
    ksp(libs.hilt.compiler)
    ksp(libs.kotlin.metadata.jvm)

    implementation(project(":designsystem"))
    implementation(project(":database"))
    implementation(project(":core"))
    implementation(project(":core:audio-dsp"))
    implementation(project(":flaccore"))
    implementation(project(":lyrics:kugou"))
    implementation(project(":lyrics:lrclib"))
    implementation(project(":lyrics:simpmusic"))
    implementation(project(":lyrics:betterlyrics"))
    implementation(project(":lyrics:unison"))
    implementation(project(":lyrics:youlyplus"))
    implementation(project(":lastfm"))
    implementation(project(":canvas"))
    implementation(project(":shazamkit"))
    implementation(project(":spotifycore"))
    implementation(project(":moriextractor"))
    implementation(project(":morideobfuscator"))
    implementation(project(":morideobfuscator-quickjs"))
    implementation(project(":cipher-api"))

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.ktor.client.websockets)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.websockets)
    implementation(libs.ktor.server.content.negotiation)

    coreLibraryDesugaring(libs.desugaring)

    implementation(libs.timber)
    testImplementation(libs.junit)
    testImplementation(libs.turbine)
    testImplementation("io.mockk:mockk:1.13.8")
    testImplementation(libs.kotlinx.coroutines.test)
    implementation(libs.translator)
    implementation("androidx.lifecycle:lifecycle-process:2.11.0")
    implementation("androidx.compose.material3.adaptive:adaptive:1.3.0-rc01")
    implementation(libs.accompanist.lyrics.ui)
    implementation(libs.accompanist.lyrics.core)
    implementation(libs.webkit)
    implementation("org.json:json:20240303")
    implementation(libs.kopus)
    // Jarvis-derived offline wake-word and microphone engine (MIT; see THIRD_PARTY_LICENSES).
    implementation(files(sherpaAar).builtBy(fetchSherpaOnnx))
}

androidComponents {
    onVariants(selector().all()) { variant ->
        val capitalizedVariantName =
            variant.name.replaceFirstChar { character ->
                if (character.isLowerCase()) character.titlecase() else character.toString()
            }
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
        optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
        freeCompilerArgs.addAll(
            "-opt-in=kotlin.RequiresOptIn"
        )
        // Suppress warnings
//        suppressWarnings.set(true)
    }
}

configurations.configureEach {
    resolutionStrategy.force(
        "androidx.compose.runtime:runtime:${libs.versions.compose.get()}",
        "androidx.compose.foundation:foundation:${libs.versions.compose.get()}",
        "androidx.compose.ui:ui:${libs.versions.compose.get()}",
        "androidx.compose.ui:ui-util:${libs.versions.compose.get()}",
        "androidx.compose.ui:ui-tooling:${libs.versions.compose.get()}",
        "androidx.compose.animation:animation-graphics:${libs.versions.compose.get()}",
        "org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlinMetadata.get()}",
    )
}