package org.dhis2.mobile.about.domain.model

/**
 * Build information only the app module knows (from its BuildConfig), provided to the About
 * repository through Koin.
 *
 * @param versionName app version name, e.g. "3.5.0".
 * @param commitHash git commit the app was built from, if known.
 * @param sdkVersion DHIS2 SDK version, e.g. "1.15.0" or "1.15.0-20260807.131307-73".
 * @param build label of the build flavour, e.g. "Training".
 */
data class AppBuildInfo(
    val versionName: String,
    val commitHash: String?,
    val sdkVersion: String,
    val build: String,
)
