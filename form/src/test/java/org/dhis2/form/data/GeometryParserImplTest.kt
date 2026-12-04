package org.dhis2.form.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GeometryParserImplTest {
    private val parser = GeometryParserImpl()

    @Test
    fun `parsePoint reads longitude and latitude`() {
        assertEquals(listOf(0.1, 0.0), parser.parsePoint("[0.1,0.0]"))
    }

    @Test
    fun `parsePoint reads integers as doubles`() {
        assertEquals(listOf(1.0, 2.0), parser.parsePoint("[1,2]"))
    }

    @Test
    fun `parsePoint reads negative values and scientific notation`() {
        assertEquals(listOf(-3.7038, 1.0E-5), parser.parsePoint("[-3.7038,1.0E-5]"))
    }

    @Test
    fun `parsePoint ignores whitespace`() {
        assertEquals(listOf(1.5, 2.5), parser.parsePoint(" [ 1.5 ,\n 2.5 ] "))
    }

    @Test
    fun `parsePoint keeps null elements`() {
        assertEquals(listOf(null, 1.0), parser.parsePoint("[null,1.0]"))
    }

    @Test
    fun `parsePoint fails on malformed input`() {
        assertThrows(Exception::class.java) { parser.parsePoint("[1.0,") }
    }

    @Test
    fun `parsePoint fails on input that is not an array`() {
        assertThrows(Exception::class.java) { parser.parsePoint("{\"lng\":1.0}") }
    }

    @Test
    fun `parsePolygon reads every ring`() {
        assertEquals(
            listOf(
                listOf(listOf(0.0, 0.0), listOf(1.0, 0.0), listOf(0.0, 1.0), listOf(0.0, 0.0)),
                listOf(listOf(0.2, 0.2), listOf(0.3, 0.2), listOf(0.2, 0.3), listOf(0.2, 0.2)),
            ),
            parser.parsePolygon(
                "[[[0.0,0.0],[1.0,0.0],[0.0,1.0],[0.0,0.0]],[[0.2,0.2],[0.3,0.2],[0.2,0.3],[0.2,0.2]]]",
            ),
        )
    }

    @Test
    fun `parsePolygon fails on malformed input`() {
        assertThrows(Exception::class.java) { parser.parsePolygon("[[[0.0,0.0],[1.0,0.0]]") }
    }

    @Test
    fun `parseMultipolygon reads every polygon`() {
        assertEquals(
            listOf(
                listOf(listOf(listOf(0.0, 0.0), listOf(1.0, 0.0), listOf(0.0, 1.0), listOf(0.0, 0.0))),
                listOf(listOf(listOf(5, 5), listOf(6, 5), listOf(5, 6), listOf(5, 5)).map { it.map(Int::toDouble) }),
            ),
            parser.parseMultipolygon(
                "[[[[0.0,0.0],[1.0,0.0],[0.0,1.0],[0.0,0.0]]],[[[5,5],[6,5],[5,6],[5,5]]]]",
            ),
        )
    }

    @Test
    fun `parseMultipolygon fails on malformed input`() {
        assertThrows(Exception::class.java) { parser.parseMultipolygon("[[[[0.0,0.0]]]") }
    }
}
