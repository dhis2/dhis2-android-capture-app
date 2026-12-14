package org.dhis2.mobile.commons.reporting

/**
 * The attribute keys every metric uses. Keys are lowercase, dot-namespaced snake_case.
 * Values come from the enums below, never from free text, so each attribute keeps a small,
 * fixed set of values that can be grouped by in Sentry.
 *
 * Never add a key whose value is a UID, a period, a user-entered value or anything else
 * that identifies a record, a person or a place.
 */
object MetricAttributes {
    // Set once at init
    const val APP_FLAVOR = "app.flavor"

    // Set by ReportingSession at login or account switch, removed at logout
    const val SERVER_VERSION = "dhis2.server.version"
    const val SERVER_VERSION_FULL = "dhis2.server.version_full"

    // Passed on each call
    const val FEATURE = "app.feature"
    const val PROGRAM_TYPE = "dhis2.program.type"
    const val FORM_KIND = "dhis2.form.kind"
    const val FORM_TYPE = "dhis2.form.type"
    const val PERIOD_TYPE = "dhis2.period.type"
    const val OPERATION = "operation"
    const val RESULT = "result"
    const val ERROR_TYPE = "error.type"
    const val SYNC_TYPE = "sync.type"
    const val SYNC_TRIGGER = "sync.trigger"
    const val SEARCH_MODE = "search.mode"
    const val EXTENSION_TYPE = "extension.type"
    const val FAILURE_REASON = "failure.reason"
}

/** A value from a fixed list, sent as the attribute's string value. */
interface MetricValue {
    val value: String
}

enum class AppFlavor(
    override val value: String,
) : MetricValue {
    DHIS2("dhis2"),
    PLAY_SERVICES("play_services"),
    TRAINING("training"),
    ;

    companion object {
        /** Maps the app's build flavour name (`BuildConfig.FLAVOR`); null for an unknown one. */
        fun fromBuildFlavor(flavor: String): AppFlavor? =
            when (flavor) {
                "dhis2" -> DHIS2
                "dhis2PlayServices" -> PLAY_SERVICES
                "dhis2Training" -> TRAINING
                else -> null
            }
    }
}

enum class Feature(
    override val value: String,
) : MetricValue {
    TRACKER("tracker"),
    EVENT("event"),
    DATASET("dataset"),
    SEARCH("search"),
    SYNC("sync"),
    LOGIN("login"),
    HOME("home"),
}

enum class FormKind(
    override val value: String,
    val feature: Feature,
) : MetricValue {
    ENROLLMENT("enrollment", Feature.TRACKER),
    EVENT("event", Feature.EVENT),
    DATASET("dataset", Feature.DATASET),
    SEARCH("search", Feature.SEARCH),
}

/** The form type set on the data set or program stage. */
enum class FormType(
    override val value: String,
) : MetricValue {
    DEFAULT("default"),
    SECTION("section"),
    CUSTOM("custom"),
}

enum class MetricResult(
    override val value: String,
) : MetricValue {
    SUCCESS("success"),
    ERROR("error"),
    VALIDATION_FAILED("validation_failed"),
    BLOCKED_BY_RULE("blocked_by_rule"),
    MISSING_MANDATORY("missing_mandatory"),
}

/** Builds an attribute map from typed values: `attributesOf(MetricAttributes.RESULT to MetricResult.SUCCESS)`. */
fun attributesOf(vararg pairs: Pair<String, MetricValue>): Map<String, String> = pairs.associate { (key, value) -> key to value.value }
