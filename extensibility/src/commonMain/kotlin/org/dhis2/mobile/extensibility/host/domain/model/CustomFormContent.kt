package org.dhis2.mobile.extensibility.host.domain.model

/** A custom form that can be shown: the extension it belongs to and its HTML. */
data class CustomFormContent(
    val extension: Extension,
    val html: String,
)
