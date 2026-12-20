package com.example.logematic.ui.canvas

import org.junit.Assert.*
import org.junit.Test

class CanvasViewportTest {
    private fun assertPoint(x: Float, y: Float, point: CanvasPoint) {
        assertEquals(x, point.x, 0.001f)
        assertEquals(y, point.y, 0.001f)
    }

    @Test fun `world to screen and back at shifted zoom`() {
        val viewport = CanvasViewport(1.75f, -250f, 85f)
        val screen = viewport.worldToScreen(-32f, 144f)
        assertPoint(-32f, 144f, viewport.screenToWorld(screen.x, screen.y))
    }

    @Test fun `pan translates screen coordinates without changing zoom`() {
        val viewport = CanvasViewport()
        val moved = viewport.transform(100f, 200f, -35f, 42f, 1f)
        assertEquals(1f, moved.zoom, 0f)
        assertPoint(-15f, 72f, moved.worldToScreen(20f, 30f))
    }

    @Test fun `zoom keeps the point below the gesture centroid`() {
        val viewport = CanvasViewport(0.7f, 20f, -10f)
        val world = viewport.screenToWorld(120f, 80f)
        val next = viewport.transform(120f, 80f, 0f, 0f, 1.5f)
        assertPoint(120f, 80f, next.worldToScreen(world.x, world.y))
    }

    @Test fun `combined pan and zoom move centroid by pan`() {
        val viewport = CanvasViewport(1.2f, -40f, 50f)
        val world = viewport.screenToWorld(100f, 90f)
        val next = viewport.transform(100f, 90f, -20f, 30f, 0.5f)
        assertPoint(80f, 120f, next.worldToScreen(world.x, world.y))
    }

    @Test fun `zoom clamps at both bounds while retaining anchor`() {
        val viewport = CanvasViewport()
        for (factor in listOf(100f, 0.01f)) {
            val next = viewport.transform(250f, 150f, 0f, 0f, factor)
            assertEquals(if (factor > 1f) CanvasViewport.MAX_ZOOM else CanvasViewport.MIN_ZOOM, next.zoom, 0f)
            assertPoint(250f, 150f, next.worldToScreen(250f, 150f))
        }
    }

    @Test fun `fit centers a circuit with negative coordinates and margin`() {
        val next = CanvasViewport.fit(-400f, -100f, 400f, 100f, 600f, 400f, 20f)
        assertEquals(0.7f, next.zoom, 0.001f)
        assertPoint(20f, 130f, next.worldToScreen(-400f, -100f))
        assertPoint(580f, 270f, next.worldToScreen(400f, 100f))
    }

    @Test fun `small circuit stays at full scale when fitted`() {
        val next = CanvasViewport.fit(30f, 40f, 130f, 140f, 600f, 400f, 20f)
        assertEquals(1f, next.zoom, 0f)
        assertPoint(300f, 200f, next.worldToScreen(80f, 90f))
    }

    @Test fun `invalid zoom factor leaves viewport unchanged`() {
        val viewport = CanvasViewport()
        assertEquals(viewport, viewport.transform(10f, 10f, 0f, 0f, Float.NaN))
        assertEquals(viewport, viewport.transform(10f, 10f, 0f, 0f, 0f))
    }
}
