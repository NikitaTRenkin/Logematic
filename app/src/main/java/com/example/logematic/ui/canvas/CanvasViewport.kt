package com.example.logematic.ui.canvas

import kotlin.math.min

internal data class CanvasPoint(val x: Float, val y: Float)

/** Координаты модели остаются неизменными. Область просмотра управляет только отображением. */
internal data class CanvasViewport(
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
) {
    fun worldToScreen(x: Float, y: Float) =
        CanvasPoint(x * zoom + offsetX, y * zoom + offsetY)

    fun screenToWorld(x: Float, y: Float) =
        CanvasPoint((x - offsetX) / zoom, (y - offsetY) / zoom)

    /** При масштабировании точка схемы под центром жеста остается на месте. */
    fun transform(anchorX: Float, anchorY: Float, panX: Float, panY: Float, factor: Float): CanvasViewport {
        if (!factor.isFinite() || factor <= 0f) return this
        val nextZoom = (zoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val ratio = nextZoom / zoom
        return CanvasViewport(
            nextZoom,
            anchorX + panX - (anchorX - offsetX) * ratio,
            anchorY + panY - (anchorY - offsetY) * ratio,
        )
    }

    companion object {
        const val MIN_ZOOM = 0.3f
        const val MAX_ZOOM = 3f

        fun fit(
            left: Float, top: Float, right: Float, bottom: Float,
            width: Float, height: Float, margin: Float
        ): CanvasViewport {
            if (width <= 0f || height <= 0f || right <= left || bottom <= top) return CanvasViewport()
            val usableWidth = (width - 2 * margin).coerceAtLeast(1f)
            val usableHeight = (height - 2 * margin).coerceAtLeast(1f)
            // Небольшая схема не увеличивается сверх исходного масштаба.
            val zoom = min(usableWidth / (right - left), usableHeight / (bottom - top))
                .coerceIn(MIN_ZOOM, 1f)
            return CanvasViewport(
                zoom,
                width / 2f - (left + right) / 2f * zoom,
                height / 2f - (top + bottom) / 2f * zoom,
            )
        }
    }
}
