package com.movra.android.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class MediaSizingTest {

    private val maxW = 900
    private val maxH = 1200

    @Test
    fun landscapeFillsWidth() {
        assertEquals(900 to 506, fitMediaSize(16f / 9f, maxW, maxH))
    }

    @Test
    fun squareFillsWidth() {
        assertEquals(900 to 900, fitMediaSize(1f, maxW, maxH))
    }

    @Test
    fun tallPortraitShrinksWidthToKeepRatio() {
        val (w, h) = fitMediaSize(9f / 16f, maxW, maxH)
        assertEquals(1200, h)
        assertEquals(675, w)
    }

    @Test
    fun smallScreenStillKeepsRatio() {
        val (w, h) = fitMediaSize(3f / 4f, 300, 240)
        assertEquals(240, h)
        assertEquals(180, w)
    }

    @Test
    fun extremePanoramaIsLetterboxedNotCropped() {
        // Height floor keeps it tappable; ContentScale.Fit letterboxes inside.
        assertEquals(900 to 200, fitMediaSize(20f, maxW, maxH, minWidth = 300, minHeight = 200))
    }

    @Test
    fun invalidRatioFallsBackToSquare() {
        assertEquals(900 to 900, fitMediaSize(Float.NaN, maxW, maxH))
    }

    @Test
    fun aspectRatioRequiresBothSides() {
        assertEquals(2f, aspectRatioOf(200, 100))
        assertNull(aspectRatioOf(0, 100))
        assertNull(aspectRatioOf(200, 0))
    }

    @Test
    fun tgsJsonIsUnzipped() {
        val json = """{"v":"5.5.2","fr":60}"""
        val gz = ByteArrayOutputStream().also { out ->
            GZIPOutputStream(out).use { it.write(json.toByteArray()) }
        }.toByteArray()
        assertEquals(json, readTgsJson(gz))
        assertEquals(json, readTgsJson(json.toByteArray()))
    }
}
