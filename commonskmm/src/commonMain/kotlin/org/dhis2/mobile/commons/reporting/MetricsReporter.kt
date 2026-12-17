package org.dhis2.mobile.commons.reporting

interface MetricsReporter {
    /** Counts one occurrence, e.g. a failure or a completed save. */
    fun count(
        name: String,
        attributes: Map<String, String> = emptyMap(),
    )
}

/** For platforms with no reporting tool, and for previews. */
object NoOpMetricsReporter : MetricsReporter {
    override fun count(
        name: String,
        attributes: Map<String, String>,
    ) = Unit
}
