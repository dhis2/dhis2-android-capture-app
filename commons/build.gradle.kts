import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.library")
    alias(libs.plugins.legacy.kapt)
    id("com.google.devtools.ksp")
    id("kotlin-parcelize")
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}


android {
    compileSdk = libs.versions.compileSdk.get().toInt()
    namespace = "org.dhis2.commons"

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testOptions.targetSdk = libs.versions.targetSdk.get().toInt()
        vectorDrawables.useSupportLibrary = true

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        getByName("debug") {
        }
        getByName("release") {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    flavorDimensions += listOf("default")

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        dataBinding = true
        viewBinding = true
    }

    configurations.all {
        resolutionStrategy.cacheChangingModulesFor(0, TimeUnit.SECONDS)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

kapt {
    correctErrorTypes = true
}

dependencies {
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))
    api(project(":commonskmm"))

    api(libs.dhis2.android.sdk) {
        this.isChanging = true
    }

    api(libs.dhis2.ruleengine) {
        exclude("junit", "junit")
    }


    api(libs.androidx.coreKtx)
    api(libs.androidx.appcompat)
    api(libs.androidx.fragmentKtx)
    api(libs.androidx.viewModelKtx)
    api(libs.androidx.recyclerView)
    api(platform(libs.androidx.compose.bom))
    debugApi(libs.androidx.compose.uitooling)
    api(libs.androidx.compose.preview)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.livedata)
    api(libs.androidx.compose.paging)
    api(platform(libs.koin.bom))
    api(libs.koin.core)
    api(libs.koin.compose)
    api(libs.koin.composeVM)
    api(libs.google.material)
    api(libs.androidx.material3)
    api(libs.androidx.material3.window)
    api(libs.androidx.material3.adaptative.android)
    api(libs.google.gson)
    api(libs.dagger)
    ksp(libs.dagger.compiler)
    api(libs.barcodeScanner.zxing)
    api(libs.rx.java)
    api(libs.rx.android)
    api(libs.analytics.timber)
    api(libs.github.glide)
    ksp(libs.github.glide.compiler)
    api(libs.barcodeScanner.zxing.android) {
        exclude("com.google.zxing", "core")
    }
    testImplementation(libs.test.junit)
    testImplementation(libs.test.mockitoCore)
    testImplementation(libs.test.mockitoKotlin)
    androidTestImplementation(libs.test.mockitoCore)
    androidTestImplementation(libs.test.mockitoKotlin)
    androidTestImplementation(libs.test.dexmaker.mockitoInline)
    androidTestImplementation(libs.test.junit.ext)
    androidTestImplementation(libs.test.espresso)
    androidTestImplementation(libs.test.espresso.idlingresource)
    api(libs.test.espresso.idlingresource)
    api(libs.test.espresso.idlingconcurrent)
    api(libs.analytics.sentry)
    api(libs.analytics.sentry.compose)
    api(libs.dhis2.mobile.designsystem) {
        isChanging = true
    }
    implementation(libs.kotlinx.datetime)
    constraints {
        // The app no longer uses joda-time, but the SDK's expression parser still brings in
        // 2.9.9 (2017). Keep the version that ships recent, since joda bundles its own time zone
        // data. Remove this once the SDK drops joda-time.
        implementation(libs.dates.jodatime)
    }
    api(libs.commons.text)
    coreLibraryDesugaring(libs.desugar)
}
