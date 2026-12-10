package org.dhis2.utils.analytics

import okhttp3.HttpUrl

private const val API_SEGMENT = "api"
private const val TRACKER_SEGMENT = "tracker"
private const val HIDDEN = "*"
private val versionRegex = Regex("^\\d+$")

/**
 * Returns the part of this request's path that is safe to send to analytics: the `api` segment,
 * the api version and `tracker` segments when present, and the resource name. Host, context
 * path, query string and everything after the resource (uids, data store keys…) are dropped or
 * replaced by a single `*` segment, so no searched values or record identifiers leave the device.
 * For example, `https://host/ctx/api/tracker/trackedEntities/PQfMcpmXeFE?filter=…` is tracked as
 * `/api/tracker/trackedEntities` followed by the `*` segment.
 */
fun HttpUrl.toTrackedApiPath(): String {
    val segments = pathSegments.filter { it.isNotEmpty() }
    val apiIndex = segments.indexOf(API_SEGMENT)
    if (apiIndex < 0) return "/$HIDDEN"

    val remaining = ArrayDeque(segments.drop(apiIndex + 1))
    val tracked = mutableListOf(API_SEGMENT)
    if (remaining.firstOrNull()?.matches(versionRegex) == true) tracked += remaining.removeFirst()
    if (remaining.firstOrNull() == TRACKER_SEGMENT) tracked += remaining.removeFirst()
    remaining.removeFirstOrNull()?.let { tracked += it }
    if (remaining.isNotEmpty()) tracked += HIDDEN

    return tracked.joinToString(separator = "/", prefix = "/")
}
