package org.dhis2.maps.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

/**
 * The coordinate strings are stored in the SDK database and sent to the server, so they are
 * compared as exact strings.
 */
class CoordinateUtilsTest {
    @Test
    fun `geometryCoordinates returns null when geometry is null`() {
        assertNull(CoordinateUtils.geometryCoordinates(null))
    }

    @Test
    fun `geometryCoordinates returns null for an unsupported geometry type`() {
        val line = LineString.fromLngLats(listOf(Point.fromLngLat(0.0, 0.0), Point.fromLngLat(1.0, 1.0)))

        assertNull(CoordinateUtils.geometryCoordinates(line))
    }

    @Test
    fun `geometryCoordinates returns truncated JSON coordinates for Point`() {
        val point = Point.fromLngLat(10.123456789, 20.987654321)

        assertEquals("[10.12345,20.98765]", CoordinateUtils.geometryCoordinates(point))
    }

    @Test
    fun `geometryCoordinates writes negative and whole Point coordinates`() {
        val point = Point.fromLngLat(-3.7038, 40.0)

        assertEquals("[-3.7038,40.0]", CoordinateUtils.geometryCoordinates(point))
    }

    @Test
    fun `geometryCoordinates writes tiny Point coordinates in scientific notation`() {
        val point = Point.fromLngLat(0.00001, -0.00002)

        assertEquals("[1.0E-5,-2.0E-5]", CoordinateUtils.geometryCoordinates(point))
    }

    @Test
    fun `geometryCoordinates closes open polygon ring when first and last coordinates differ`() {
        val pointA = Point.fromLngLat(0.0, 0.0)
        val pointB = Point.fromLngLat(1.0, 0.0)
        val pointC = Point.fromLngLat(0.0, 1.0)
        val polygon = Polygon.fromLngLats(listOf(listOf(pointA, pointB, pointC)))

        assertEquals(
            "[[[0.0,0.0],[1.0,0.0],[0.0,1.0],[0.0,0.0]]]",
            CoordinateUtils.geometryCoordinates(polygon),
        )
    }

    @Test
    fun `geometryCoordinates does not duplicate closing coordinate when polygon ring is already closed`() {
        val pointA = Point.fromLngLat(0.0, 0.0)
        val pointB = Point.fromLngLat(1.0, 0.0)
        val pointC = Point.fromLngLat(0.0, 1.0)
        val polygon = Polygon.fromLngLats(listOf(listOf(pointA, pointB, pointC, pointA)))

        assertEquals(
            "[[[0.0,0.0],[1.0,0.0],[0.0,1.0],[0.0,0.0]]]",
            CoordinateUtils.geometryCoordinates(polygon),
        )
    }

    @Test
    fun `geometryCoordinates truncates and closes every ring of a polygon with a hole`() {
        val outer =
            listOf(
                Point.fromLngLat(-10.1234567, -10.0),
                Point.fromLngLat(10.0, -10.0),
                Point.fromLngLat(10.0, 10.0),
                Point.fromLngLat(-10.1234567, 10.0),
            )
        val hole =
            listOf(
                Point.fromLngLat(-1.0, -1.0),
                Point.fromLngLat(1.0, -1.0),
                Point.fromLngLat(0.0, 0.00001),
            )
        val polygon = Polygon.fromLngLats(listOf(outer, hole))

        assertEquals(
            "[[[-10.12345,-10.0],[10.0,-10.0],[10.0,10.0],[-10.12345,10.0],[-10.12345,-10.0]]," +
                "[[-1.0,-1.0],[1.0,-1.0],[0.0,1.0E-5],[-1.0,-1.0]]]",
            CoordinateUtils.geometryCoordinates(polygon),
        )
    }
}
