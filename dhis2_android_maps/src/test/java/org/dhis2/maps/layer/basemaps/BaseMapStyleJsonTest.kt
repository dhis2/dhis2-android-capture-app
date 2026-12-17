package org.dhis2.maps.layer.basemaps

import android.content.Context
import org.dhis2.maps.utils.assertJsonEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.mockito.kotlin.mock

/**
 * [BaseMapManager.styleJson] turns a [BaseMapStyle] into the MapLibre style: raster styles become
 * a style JSON built from the data classes, styles with a URL are loaded from it. These tests pin
 * the style JSON as MapLibre receives it today, including the `minZoom` and `maxZoom` keys
 * (MapLibre spells them `minzoom` and `maxzoom`; changing that is not part of this migration).
 */
class BaseMapStyleJsonTest {
    private val baseMapManager = BaseMapManager(mock<Context>(), emptyList())

    @Test
    fun `builds the style JSON of a raster base map with its overlays`() {
        val style =
            BaseMapStyleBuilder.build(
                id = "Custom raster",
                tileUrls = listOf("https://tiles.example.org/{z}/{x}/{y}.png?key=a&lang=en"),
                attribution = "© Example <tiles>",
                overlays =
                    listOf(
                        Overlay("roads", listOf("https://roads.example.org/{z}/{x}/{y}.png"), "Roads 'beta'"),
                        Overlay("labels", listOf("https://a.example.org/{z}.png", "https://b.example.org/{z}.png"), "Labels"),
                    ),
                isDefault = false,
            )

        val builder = baseMapManager.styleJson(style)

        assertNull(builder.uri)
        assertJsonEquals(
            """
            {
              "version": 8,
              "sources": {
                "raster-tiles": {"type": "raster", "tiles": ["https://tiles.example.org/{z}/{x}/{y}.png?key=a&lang=en"], "tileSize": 256},
                "roads": {"type": "raster", "tiles": ["https://roads.example.org/{z}/{x}/{y}.png"], "tileSize": 256},
                "labels": {"type": "raster", "tiles": ["https://a.example.org/{z}.png", "https://b.example.org/{z}.png"], "tileSize": 256}
              },
              "layers": [
                {"id": "simple-tiles", "type": "raster", "source": "raster-tiles", "minZoom": 0, "maxZoom": 22},
                {"id": "roads", "type": "raster", "source": "roads", "minZoom": 0, "maxZoom": 22},
                {"id": "labels", "type": "raster", "source": "labels", "minZoom": 0, "maxZoom": 22}
              ],
              "id": "Custom raster",
              "glyphs": "https://fonts.openmaptiles.org/{fontstack}/{range}.pbf",
              "isDefault": false,
              "attribution": "© Example <tiles>, Roads 'beta', Labels"
            }
            """,
            builder.json,
        )
    }

    @Test
    fun `builds the style JSON of a raster base map without overlays and without a styleUrl key`() {
        val style =
            BaseMapStyleBuilder.build(
                id = OSM_DETAILED,
                tileUrls = listOf("https://tile.openstreetmap.org/{z}/{x}/{y}.png"),
                attribution = "© OpenStreetMap",
                overlays = emptyList(),
                isDefault = true,
            )

        assertJsonEquals(
            """
            {
              "version": 8,
              "sources": {
                "raster-tiles": {"type": "raster", "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"], "tileSize": 256}
              },
              "layers": [
                {"id": "simple-tiles", "type": "raster", "source": "raster-tiles", "minZoom": 0, "maxZoom": 22}
              ],
              "id": "OSM Detailed",
              "glyphs": "https://fonts.openmaptiles.org/{fontstack}/{range}.pbf",
              "isDefault": true,
              "attribution": "© OpenStreetMap"
            }
            """,
            baseMapManager.styleJson(style).json,
        )
    }

    @Test
    fun `always writes the default glyphs`() {
        val style =
            BaseMapStyle(
                version = 8,
                sources = emptyMap(),
                layers = emptyList(),
                id = "Other glyphs",
                glyphs = "https://glyphs.example.org/{fontstack}/{range}.pbf",
                isDefault = false,
                attribution = "",
            )

        assertJsonEquals(
            """
            {
              "version": 8,
              "sources": {},
              "layers": [],
              "id": "Other glyphs",
              "glyphs": "https://fonts.openmaptiles.org/{fontstack}/{range}.pbf",
              "isDefault": false,
              "attribution": ""
            }
            """,
            baseMapManager.styleJson(style).json,
        )
        assertEquals("https://glyphs.example.org/{fontstack}/{range}.pbf", style.glyphs)
    }

    @Test
    fun `loads a vector style from its URL instead of building JSON`() {
        val style =
            BaseMapStyleBuilder.build(
                id = "Vector",
                tileUrls = listOf("https://styles.example.org/vector.json?key=a&lang=en"),
                attribution = "© Example",
                overlays = emptyList(),
                isDefault = false,
                isVectorStyle = true,
            )

        val builder = baseMapManager.styleJson(style)

        assertEquals("https://styles.example.org/vector.json?key=a&lang=en", builder.uri)
        assertNull(builder.json)
    }

    @Test
    fun `loads the internal base map from the default style URL`() {
        val builder = baseMapManager.styleJson(BaseMapStyleBuilder.internalBaseMap())

        assertEquals(DEFAULT_STYLE_URL, builder.uri)
        assertNull(builder.json)
    }
}
