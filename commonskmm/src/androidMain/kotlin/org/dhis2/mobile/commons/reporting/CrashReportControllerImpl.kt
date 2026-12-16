package org.dhis2.mobile.commons.reporting

import android.content.Context
import android.content.pm.ApplicationInfo
import io.sentry.Breadcrumb
import io.sentry.Sentry
import io.sentry.SentryLevel
import io.sentry.SentryMetricsEvent
import io.sentry.SentryOptions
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
    private val appFlavor: AppFlavor? = null,
) : CrashReportController {
    override fun init() {
        val resolvedDsn = resolveSentryDsn()
        if (resolvedDsn.isBlank()) {
            Timber.w("Sentry DSN is empty. Skipping Sentry initialization.")
            return
        }
        SentryAndroid.init(context) { options: SentryAndroidOptions? ->
            options!!.setDsn(resolvedDsn)
            options.isAnrReportInDebug = true
            options.beforeSend =
                BeforeSendCallback { event, _ ->
                    if (SentryLevel.DEBUG == event.level) null else event
                }
            options.environment = if (isDebug) "debug" else "production"
            options.isDebug = isDebug
            options.isAttachViewHierarchy = true
            options.setTracesSampleRate(if (isDebug) 1.0 else 0.1)
            options.setProfilesSampleRate(if (isDebug) 1.0 else 0.1)
            options.metrics.beforeSend =
                SentryOptions.Metrics.BeforeSendMetricCallback { metric, _ ->
                    filterMetric(metric, consentGranted = isCrashReportPermissionGranted())
                }
        }
        // Scope attributes: added to every metric (and log) sent from now on.
        appFlavor?.let { Sentry.setAttribute(MetricAttributes.APP_FLAVOR, it.value) }
    }

    override fun close() {
        Sentry.close()
    }

    override fun trackServer(serverDhisVersion: String?) {
        if (isCrashReportPermissionGranted()) {
            Sentry.configureScope { scope ->
                scope.setTag(SERVER_VERSION, serverDhisVersion ?: "")
            }
            if (serverDhisVersion.isNullOrBlank()) {
                clearServerAttributes()
            } else {
                // Tags only reach errors; metrics read scope attributes.
                Sentry.setAttribute(MetricAttributes.SERVER_VERSION, minorVersion(serverDhisVersion))
                Sentry.setAttribute(MetricAttributes.SERVER_VERSION_FULL, serverDhisVersion)
            }
        }
    }

    override fun clearServer() {
        Sentry.configureScope { scope -> scope.removeTag(SERVER_VERSION) }
        clearServerAttributes()
    }

    private fun clearServerAttributes() {
        Sentry.removeAttribute(MetricAttributes.SERVER_VERSION)
        Sentry.removeAttribute(MetricAttributes.SERVER_VERSION_FULL)
    }

    override fun trackError(
        exception: Exception,
        message: String?,
    ) {
        if (isCrashReportPermissionGranted()) {
            val breadcrumb = Breadcrumb()
            message?.let {
                breadcrumb.type = "Info"
                breadcrumb.message = message
                Sentry.addBreadcrumb(breadcrumb)
            }
            Sentry.captureException(exception)
        }
    }

    override fun addBreadCrumb(
        category: String,
        message: String,
    ) {
        if (isCrashReportPermissionGranted()) {
            val breadcrumb = Breadcrumb()
            breadcrumb.type = "info"
            breadcrumb.category = category
            breadcrumb.message = message
            Sentry.addBreadcrumb(breadcrumb)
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

/**
 * Attributes Sentry adds to every metric that are not wanted there: `user.id` is a persistent
 * per-install identifier (kept on errors for crash-free user stats), `user.name` / `user.email`
 * would only appear if `Sentry.setUser` were ever called, and `device.family` duplicates
 * `device.model`.
 */
internal val METRIC_ATTRIBUTES_NOT_SENT = setOf("user.id", "user.name", "user.email", "device.family")

/**
 * What the metrics `beforeSend` does: drops the metric without consent, otherwise removes
 * [METRIC_ATTRIBUTES_NOT_SENT]. Event processors have already run, so the map is what gets sent.
 */
internal fun filterMetric(
    metric: SentryMetricsEvent,
    consentGranted: Boolean,
): SentryMetricsEvent? {
    if (!consentGranted) return null
    metric.attributes?.keys?.removeAll(METRIC_ATTRIBUTES_NOT_SENT)
    return metric
}

/** "2.41.3" becomes "2.41", so charts group by minor version rather than one row per patch. */
internal fun minorVersion(fullVersion: String): String = fullVersion.split('.').take(2).joinToString(".")
