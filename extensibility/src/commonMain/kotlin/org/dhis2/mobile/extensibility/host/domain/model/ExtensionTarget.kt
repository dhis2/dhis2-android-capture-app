package org.dhis2.mobile.extensibility.host.domain.model

sealed interface ExtensionTarget {
    data class DataSet(
        val dataSetUid: String,
    ) : ExtensionTarget
}
