import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Properties

val localProps =
    Properties().also { props ->
        rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(props::load)
    }

fun envOrLocal(key: String, default: String = "") = System.getenv(key) ?: localProps.getProperty(key) ?: default

plugins {
    id("com.android.application")
    alias(libs.plugins.legacy.kapt)
    id("com.google.devtools.ksp")
    id("kotlin-parcelize")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.sentry)
}

val getBuildDate by extra {
    fun(): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm").format(Date())
    }
}

val getCommitHash by extra {
    fun(): String {
        return try {
            val process = ProcessBuilder("git", "rev-parse", "--short", "HEAD")
                .redirectOutput(ProcessBuilder.Redirect.PIPE)
                .redirectError(ProcessBuilder.Redirect.PIPE)
                .start()
            process.inputStream.bufferedReader().readText().trim()
        } catch (e: Exception) {
            "unknown"
        }
    }
}

val getBranchName by extra {
    fun(): String {
        val envBranchName = System.getenv("GITHUB_HEAD_REF")
            ?: System.getenv("GITHUB_REF_NAME")

        return try {
            if (!envBranchName.isNullOrBlank()) {
                return envBranchName.replace(Regex("[/\\\\:*?\"<>|]"), "-")
            }
            val process = ProcessBuilder("git", "rev-parse", "--abbrev-ref", "HEAD")
                .redirectOutput(ProcessBuilder.Redirect.PIPE)
                .redirectError(ProcessBuilder.Redirect.PIPE)
                .start()
            val branchName = process.inputStream.bufferedReader().readText().trim()
            branchName.replace(Regex("[/\\\\:*?\"<>|]"), "-")
        } catch (e: Exception) {
            "unknown"
        }
    }
}

base {
    archivesName.set("dhis2-v" + libs.versions.vName.get())
}

android {

    signingConfigs {
        create("release") {
            keyAlias = System.getenv("SIGNING_KEY_ALIAS")
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            System.getenv("SIGNING_KEYSTORE_PATH")?.let { path ->
                storeFile = file(path)
            }
            storePassword = System.getenv("SIGNING_STORE_PASSWORD")
        }
        create("training") {
            keyAlias = System.getenv("TRAINING_KEY_ALIAS")
            keyPassword = System.getenv("TRAINING_KEY_PASSWORD")
            System.getenv("TRAINING_STORE_FILE")?.let { path ->
                storeFile = file(path)
            }
            storePassword = System.getenv("TRAINING_STORE_PASSWORD")
        }
        // Blank when CI skips the keystore decode (e.g. Dependabot runs): keep the default debug key.
        val customKeystorePath = System.getenv("DEBUG_KEYSTORE_PATH")?.takeUnless { it.isBlank() }
        if (customKeystorePath != null) {
            getByName("debug") {
                keyAlias = System.getenv("DEBUG_KEYSTORE_ALIAS")
                keyPassword = System.getenv("DEBUG_KEY_PASS")
                storeFile = file(customKeystorePath)
                storePassword = System.getenv("DEBUG_KEYSTORE_PASSWORD")
            }
        }
    }

    testOptions {
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
        animationsDisabled = true
    }

    sourceSets {
        getByName("androidTest") {
            java.setSrcDirs(listOf("src/androidTest/java"))
            resources.setSrcDirs(listOf("src/androidTest/java"))
        }
    }

    compileSdk = libs.versions.compileSdk.get().toInt()
    namespace = "org.dhis2"
    testNamespace = "org.dhis2.test"

    defaultConfig {
        applicationId = "com.dhis2"
        targetSdk = libs.versions.targetSdk.get().toInt()
        minSdk = libs.versions.minSdk.get().toInt()
        versionCode = libs.versions.vCode.get().toInt()
        versionName = libs.versions.vName.get()
        testInstrumentationRunner = "org.dhis2.Dhis2Runner"
        vectorDrawables.useSupportLibrary = true

        val bitriseSentryDSN = System.getenv("SENTRY_DSN") ?: ""

        buildConfigField("String", "SDK_VERSION", "\"" + libs.versions.dhis2sdk.get() + "\"")
        buildConfigField("String", "MATOMO_URL", "\"https://usage.analytics.dhis2.org/matomo.php\"")
        buildConfigField("long", "VERSION_CODE", "${defaultConfig.versionCode}")
        buildConfigField("String", "VERSION_NAME", "\"${defaultConfig.versionName}\"")
        buildConfigField("String", "SENTRY_DSN", "\"${bitriseSentryDSN}\"")

        // Open id configuration
        val openIdAuthScheme = envOrLocal("OPEN_ID_AUTH_SCHEME", "open.id.app.fallback")
        manifestPlaceholders["openIdAuthScheme"] = openIdAuthScheme

        val openIdType = envOrLocal("OPEN_ID_TYPE")
        buildConfigField("String", "OPEN_ID_TYPE", "\"$openIdType\"")

        val openIdServer = envOrLocal("OPEN_ID_SERVER")
        buildConfigField("String", "OPEN_ID_SERVER", "\"$openIdServer\"")

        val openIdClient = envOrLocal("OPEN_ID_CLIENT")
        buildConfigField("String", "OPEN_ID_CLIENT", "\"$openIdClient\"")

        val openIdRedirectUri = envOrLocal("OPEN_ID_REDIRECT_URI")
        buildConfigField("String", "OPEN_ID_REDIRECT_URI", "\"$openIdRedirectUri\"")

        val openIdDiscoveryUri = envOrLocal("OPEN_ID_DISCOVERY_URI")
        buildConfigField("String", "OPEN_ID_DISCOVERY_URI", "\"$openIdDiscoveryUri\"")

        val openIdAuthorizationUrl = envOrLocal("OPEN_ID_AUTHORIZATION_URL")
        buildConfigField("String", "OPEN_ID_AUTHORIZATION_URL", "\"$openIdAuthorizationUrl\"")

        val openIdTokenUrl = envOrLocal("OPEN_ID_TOKEN_URL")
        buildConfigField("String", "OPEN_ID_TOKEN_URL", "\"$openIdTokenUrl\"")

        val openIdButtonText = envOrLocal("OPEN_ID_BUTTON_TEXT")
        buildConfigField("String", "OPEN_ID_BUTTON_TEXT", "\"$openIdButtonText\"")

        val openIdPrompt = envOrLocal("OPEN_ID_PROMPT")
        buildConfigField("String", "OPEN_ID_PROMPT", "\"$openIdPrompt\"")
    }
    packaging {
        jniLibs {
            excludes.addAll(listOf("META-INF/licenses/**"))
        }
        resources {
            excludes.addAll(
                listOf(
                    "META-INF/LICENSE",
                    "META-INF/rxjava.properties",
                    "LICENSE.txt",
                    "META-INF/DEPENDENCIES",
                    "META-INF/ASL2.0",
                    "META-INF/NOTICE",
                    "META-INF/LICENSE",
                    "META-INF/rxjava.properties",
                    "**/attach_hotspot_windows.dll",
                    "META-INF/licenses/**",
                    "META-INF/AL2.0",
                    "META-INF/LGPL2.1",
                    "META-INF/proguard/androidx-annotations.pro",
                    "META-INF/gradle/incremental.annotation.processors"
                )
            )
            // Compose Multiplatform string resources from KMP modules can duplicate
            // when multiple modules package the same locale strings.xml as Java resources.
            pickFirsts.addAll(listOf("values*/**"))
        }
    }

    buildTypes {

        getByName("debug") {
            // custom application suffix which allows to
            // install debug and release builds at the same time
            applicationIdSuffix = ".debug"

            // Emits .ec execution data from androidTest runs, for jacocoReport.
            // Debug only; release builds are unaffected.
            enableAndroidTestCoverage = true

            buildConfigField("int", "MATOMO_ID", "2")
            buildConfigField("String", "BUILD_DATE", "\"" + getBuildDate() + "\"")
            buildConfigField("String", "GIT_SHA", "\"" + getCommitHash() + "\"")
        }
        getByName("release") {
            isShrinkResources = true
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )

            buildConfigField("int", "MATOMO_ID", "1")
            buildConfigField("String", "BUILD_DATE", "\"" + getBuildDate() + "\"")
            buildConfigField("String", "GIT_SHA", "\"" + getCommitHash() + "\"")
        }
    }
    flavorDimensions += listOf("default")

    productFlavors {
        create("dhis2") {
            signingConfig = signingConfigs.getByName("release")
        }
        create("dhis2PlayServices") {
            signingConfig = signingConfigs.getByName("release")
        }
        create("dhis2Training") {
            signingConfig = signingConfigs.getByName("training")
        }
    }

    sourceSets {
        getByName("dhis2Training") {
            kotlin.srcDir("src/dhis2/java")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        dataBinding = true
        viewBinding = true
        buildConfig = true
    }

    configurations.all {
        resolutionStrategy {
            preferProjectModules()
            force(
                "junit:junit:4.13.2",
                "com.squareup.okhttp3:okhttp:4.12.0",
                "com.squareup.okhttp3:mockwebserver:4.12.0",
                "com.squareup.okhttp3:logging-interceptor:4.12.0"
            )
            setForcedModules(
                "com.squareup.okhttp3:okhttp:4.12.0",
                "com.squareup.okhttp3:mockwebserver:4.12.0",
                "com.squareup.okhttp3:logging-interceptor:4.12.0"
            )
            cacheDynamicVersionsFor(0, TimeUnit.SECONDS)
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

androidComponents {
    onVariants { variant ->
        val buildType = variant.buildType
        val flavorName = variant.flavorName

        // Apply suffix only for training flavor in release buildType
        if (buildType == "release" && flavorName == "dhis2Training") {
            variant.applicationId.set("${variant.applicationId.get()}.training")
        }

        variant.outputs.forEach { output ->
            val suffix = when {
                buildType == "release" && flavorName == "dhis2Training" -> "-training"
                buildType == "release" && flavorName == "dhis2PlayServices" -> "-googlePlay"
                buildType == "debug" -> "-${getBranchName()}"
                else -> ""
            }
            output.outputFileName.set("dhis2-v${libs.versions.vName.get()}$suffix.apk")
        }

    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
    arg("room.expandProjection", "true")
    // Enable debug logs
    arg("ksp.logging.level", "DEBUG")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xcontext-parameters")
        freeCompilerArgs.add("-Xannotation-default-target=param-property")
    }
}

kapt {
    correctErrorTypes = true
}

dependencies {
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))
    implementation(project(":dhis_android_analytics"))
    implementation(project(":form"))
    implementation(project(":commons"))
    implementation(project(":dhis2_android_maps"))
    implementation(project(":compose-table"))
    implementation(project(":stock-usecase"))
    implementation(project(":dhis2-mobile-program-rules"))
    implementation(project(":tracker"))
    implementation(project(":aggregates"))
    implementation(project(":commonskmm"))
    implementation(project(":login"))
    implementation(project(":sync"))
    implementation(project(":home"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(platform(libs.koin.bom))
    implementation(libs.dhis2.expressionparser)
    implementation(libs.security.conscrypt)
    implementation(libs.security.rootbeer)
    implementation(libs.security.openId)
    implementation(libs.kotlin.serialization.json)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.androidx.work)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.material3)
    implementation(libs.google.guava)
    implementation(libs.lottie)
    implementation(libs.network.okhttp)
    implementation(libs.analytics.matomo)
    implementation(libs.analytics.rxlint)
    implementation(libs.analytics.customactivityoncrash)
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.lottie.compose)

    coreLibraryDesugaring(libs.desugar)

    "dhis2PlayServicesImplementation"(libs.google.auth)
    "dhis2PlayServicesImplementation"(libs.google.auth.apiphone)

    ksp(libs.dagger.compiler)

    testImplementation(libs.test.archCoreTesting)
    testImplementation(libs.test.testCore)
    testImplementation(libs.test.mockitoCore)
    testImplementation(libs.test.mockitoKotlin)
    testImplementation(libs.test.truth)
    testImplementation(libs.test.kotlinCoroutines)
    testImplementation(libs.test.turbine)
    testImplementation(libs.test.androidx.paging)
    testImplementation(libs.ktor.client.mock)
    androidTestUtil(libs.test.orchestrator)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(platform(libs.koin.bom))
    androidTestImplementation(libs.test.testRunner)
    androidTestImplementation(libs.test.espresso.intents)
    androidTestImplementation(libs.test.espresso.contrib)
    androidTestImplementation(libs.test.uiautomator)
    androidTestImplementation(libs.test.testCore)
    androidTestImplementation(libs.test.rules)
    androidTestImplementation(libs.test.junitKtx)
    androidTestImplementation(libs.test.mockitoCore)
    androidTestImplementation(libs.test.dexmaker.mockitoInline)
    androidTestImplementation(libs.test.mockitoKotlin)
    androidTestImplementation(libs.test.espresso.idlingresource)
    androidTestImplementation(libs.test.rx2.idler)
    androidTestImplementation(libs.test.compose.ui.test)
    androidTestImplementation(libs.test.hamcrest)
    androidTestImplementation(libs.koin.test)
    androidTestImplementation(libs.koin.test.junit4)
    debugImplementation(libs.test.ui.test.manifest)
}

sentry {
    org.set("dhis2")
    projectName.set("dhis2-android-capture")

    val sentryAuthToken = System.getenv("SENTRY_AUTH_TOKEN")
    if (!sentryAuthToken.isNullOrBlank()) {
        authToken.set(sentryAuthToken)

        // Enable ProGuard/R8 mapping upload for deobfuscation, maps are available in the build folder
        includeProguardMapping.set(true)
        // Upload the mapping on every release build
        autoUploadProguardMapping.set(true)
    } else {
        // When no auth token is available (e.g., local development), disable uploads
        includeProguardMapping.set(false)
        autoUploadProguardMapping.set(false)
    }

    // Disable native symbols upload (not needed for this project)
    uploadNativeSymbols.set(false)
    includeNativeSources.set(false)

    // Enable auto-installation of Sentry components (sentry-android SDK and okhttp, timber, fragment and compose integrations).
    autoInstallation {
        enabled.set(false)
        sentryVersion.set(libs.versions.sentry)
    }

    // Crash reports only: no bytecode instrumentation, so no database, file, network or Compose
    // spans and no Logcat breadcrumbs, which can carry data values.
    tracingInstrumentation {
        enabled.set(false)
    }

    // Disabled to avoid uploading source code to Sentry; rely on ProGuard/R8 mappings instead.
    includeSourceContext.set(false)

    // Telemetry
    telemetry.set(false)
}
