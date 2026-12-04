package org.dhis2.form.data

import org.dhis2.mobile.commons.serialization.appJson

/**
 * Elements are decoded as nullable, as Gson did: a `null` coordinate stays in the list instead of
 * failing the parse. The unchecked casts keep the existing [GeometryParser] signatures.
 */
@Suppress("UNCHECKED_CAST")
class GeometryParserImpl : GeometryParser {
    override fun parsePoint(coordinates: String): List<Double> = appJson.decodeFromString<List<Double?>>(coordinates) as List<Double>

    override fun parsePolygon(coordinates: String): List<List<List<Double>>> =
        appJson.decodeFromString<List<List<List<Double?>>>>(coordinates) as List<List<List<Double>>>

    override fun parseMultipolygon(coordinates: String): List<List<List<List<Double>>>> =
        appJson.decodeFromString<List<List<List<List<Double?>>>>>(coordinates) as List<List<List<List<Double>>>>
}
