import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xcontext-parameters")
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "org.dhis2.mobile.commons"
        compileSdk = libs.versions.compileSdk.get().toInt()
        minSdk = libs.versions.minSdk.get().toInt()
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        androidResources { enable = true }
        withHostTestBuilder {}.configure {
            isReturnDefaultValues = true
        }
        withDeviceTestBuilder {}.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    jvm("desktop")

    iosArm64()
    iosSimulatorArm64()

    // jvmCommonMain holds the JVM-only code shared by android and desktop, so commonMain stays
    // compilable for iOS.
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("jvmCommon") {
                withJvm()
                withCompilations { it.platformType == KotlinPlatformType.androidJvm }
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.material3.window)
            implementation(libs.lifecycle.runtime.compose)

            // Koin
            api(project.dependencies.platform(libs.koin.bom))
            api(libs.koin.core)
            implementation(libs.ktxml)
            implementation(libs.koin.compose)
            implementation(libs.koin.composeVM)

            // Design system
            implementation(libs.dhis2.mobile.designsystem)

            //dates
            implementation(libs.kotlinx.datetime)

            // JSON (shared appJson instance)
            api(libs.kotlin.serialization.json)

            //Coil
            api(libs.coil)
        }
        getByName("jvmCommonMain").dependencies {
            api(libs.coil.network)
        }
        iosMain.dependencies {
            api(libs.coil.network.ktor)
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.koin.test)
            implementation(libs.test.kotlinCoroutines)
        }

        androidMain.dependencies {
            implementation(project.dependencies.platform(libs.androidx.compose.bom))
            implementation(libs.dhis2.android.sdk)
            implementation(libs.androidx.exifinterface)
            implementation(libs.test.espresso.idlingresource)
            api(libs.analytics.timber)
            implementation(libs.androidx.browser)
            // Sentry
            api(libs.analytics.sentry)
            implementation(libs.androidx.work)
            compileOnly(libs.androidx.compose.preview)
            compileOnly(libs.androidx.compose.uitooling)
        }

        getByName("androidHostTest") {
            // Compose resources are packaged as Android assets, which host tests can't read.
            // Expose them on the classpath so tests can resolve real strings.
            resources.srcDir(
                provider { tasks.getByName("copyAndroidMainComposeResourcesToAndroidAssets").outputs.files },
            )
            dependencies {
                // Mockito is JVM-only, so it stays out of commonTest, which also compiles for iOS.
                implementation(libs.test.mockitoKotlin)
            }
        }

        getByName("androidDeviceTest") {
            dependencies {
                implementation(libs.test.junit.ext)
                implementation(libs.test.espresso)
                implementation(libs.test.espresso.idlingresource)
            }
        }

        val desktopMain by getting {
            dependencies {
                implementation(libs.compose.desktop.common)
            }
        }
    }

}

compose.resources {
    publicResClass = true
    packageOfResClass = "org.dhis2.mobile.commons.resources"
    generateResClass = always
}

dependencies {
    coreLibraryDesugaring(libs.desugar)
}
