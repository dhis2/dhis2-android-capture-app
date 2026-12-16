package org.dhis2.mobile.commons.reporting

import android.content.Context
import android.content.pm.ApplicationInfo
import io.sentry.Sentry
import io.sentry.SentryLevel
import io.sentry.SentryOptions.BeforeSendCallback
import io.sentry.android.core.SentryAndroid
import io.sentry.android.core.SentryAndroidOptions
import org.hisp.dhis.android.core.D2Manager
import timber.log.Timber

const val DATA_STORE_CRASH_PERMISSION_KEY = "analytics_permission"

class CrashReportControllerImpl(
    private val context: Context,
    private val sentryDsn: String,
    private val isDebug: Boolean = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
) : CrashReportController {
    override fun init() {
        val resolvedDsn = resolveSentryDsn()
        if (resolvedDsn.isBlank()) {
            Timber.w("Sentry DSN is empty. Skipping Sentry initialization.")
            return
        }
        SentryAndroid.init(context) { options: SentryAndroidOptions ->
            options.dsn = resolvedDsn
            options.environment = if (isDebug) "debug" else "production"
            options.isDebug = isDebug
            options.isAnrReportInDebug = true

            // Crash reports only. Tracing, profiling, session replay, screenshots, view hierarchy
            // and default PII are off by default and must stay off. Only lifecycle breadcrumbs.
            options.enableAllAutoBreadcrumbs(false)
            options.isEnableActivityLifecycleBreadcrumbs = true
            options.isEnableAppLifecycleBreadcrumbs = true

            options.beforeSend =
                BeforeSendCallback { event, _ -> if (SentryLevel.DEBUG == event.level) null else event }
        }
    }

    override fun close() {
        Sentry.close()
    }

    override fun trackServer(serverDhisVersion: String?) {
        if (isCrashReportPermissionGranted()) {
            Sentry.configureScope { scope ->
                scope.setTag(SERVER_VERSION, serverDhisVersion ?: "")
            }
        }
    }

    override fun trackError(exception: Exception) {
        if (isCrashReportPermissionGranted()) {
            Sentry.captureException(exception)
        }
    }

    companion object {
        const val SERVER_VERSION = "server_version"
    }

    private fun isCrashReportPermissionGranted(): Boolean =
        (
            D2Manager.isD2Instantiated() &&
                D2Manager
                    .getD2()
                    .dataStoreModule()
                    .localDataStore()
                    .value(DATA_STORE_CRASH_PERMISSION_KEY)
                    .blockingGet()
                    ?.value()
                    ?.toBoolean() == true
        ).also { granted ->
            if (!granted) {
                Timber.d("Tracking is disabled")
            }
        }

    private fun resolveSentryDsn(): String {
        if (sentryDsn.isNotBlank()) {
            return sentryDsn
        }

        return try {
            val buildConfigClass = Class.forName("${context.packageName}.BuildConfig")
            (buildConfigClass.getField("SENTRY_DSN")[null] as? String).orEmpty()
        } catch (_: ClassNotFoundException) {
            ""
        } catch (_: NoSuchFieldException) {
            ""
        } catch (_: IllegalAccessException) {
            ""
        } catch (_: SecurityException) {
            ""
        }
    }
}
