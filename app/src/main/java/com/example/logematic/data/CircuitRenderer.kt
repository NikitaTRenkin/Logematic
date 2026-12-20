package com.example.logematic.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.CircuitIndex
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.GateType
import com.example.logematic.core.simulation.SimulationResult
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.floor

object CircuitRenderer {

    private const val OUTPUT_SCALE = 2f
    private const val PADDING_DP = 32f
    private const val GRID_STEP_DP = 24f
    private const val GATE_SIZE_DP = 72f
    private const val PORT_RADIUS_DP = 6.5f
    private const val PAD_INSIDE_DP = 8f

    fun renderToFile(
        context: Context,
        circuit: Circuit,
        simulation: SimulationResult?
    ): Uri? {
        if (circuit.components.isEmpty()) return null
        val density = context.resources.displayMetrics.density
        val bitmap = renderBitmap(circuit, simulation, density) ?: return null

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "schematic.png")
        return try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            bitmap.recycle()
        }
    }

    private fun renderBitmap(
        circuit: Circuit,
        simulation: SimulationResult?,
        density: Float
    ): Bitmap? {
        val index = CircuitIndex(circuit)
        val gateSize = GATE_SIZE_DP * density
        val padding = PADDING_DP * density

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = Float.MIN_VALUE
        var maxY = Float.MIN_VALUE
        circuit.components.forEach { comp ->
            minX = minOf(minX, comp.x)
            minY = minOf(minY, comp.y)
            maxX = maxOf(maxX, comp.x + gateSize)
            maxY = maxOf(maxY, comp.y + gateSize)
        }
        minX -= padding
        minY -= padding
        maxX += padding
        maxY += padding

        val width = ((maxX - minX) * OUTPUT_SCALE).toInt().coerceAtLeast(1)
        val height = ((maxY - minY) * OUTPUT_SCALE).toInt().coerceAtLeast(1)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(OUTPUT_SCALE, OUTPUT_SCALE)
        canvas.translate(-minX, -minY)

        canvas.drawRect(minX, minY, maxX, maxY, Paint().apply { color = Color.rgb(248, 249, 251) })

        val gridMinorPaint = Paint().apply {
            color = Color.argb(115, 201, 204, 212)
            strokeWidth = 1f
            style = Paint.Style.STROKE
        }
        val gridMajorPaint = Paint().apply {
            color = Color.argb(215, 201, 204, 212)
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
        }
        val step = GRID_STEP_DP * density
        var gx = floor(minX / step) * step
        while (gx <= maxX) {
            val major = (gx / step).toInt() % 4 == 0
            canvas.drawLine(gx, minY, gx, maxY, if (major) gridMajorPaint else gridMinorPaint)
            gx += step
        }
        var gy = floor(minY / step) * step
        while (gy <= maxY) {
            val major = (gy / step).toInt() % 4 == 0
            canvas.drawLine(minX, gy, maxX, gy, if (major) gridMajorPaint else gridMinorPaint)
            gy += step
        }

        val wireHigh = Color.rgb(255, 107, 53)
        val wireLow = Color.rgb(143, 163, 176)
        circuit.wires.forEach { wire ->
            val from = index.component(wire.fromComponentId) ?: return@forEach
            val to = index.component(wire.toComponentId) ?: return@forEach
            val start = getPortOffset(from, true, wire.fromOutputIndex, gateSize)
            val end = getPortOffset(to, false, wire.toInputIndex, gateSize)
            val isHigh = simulation?.outputValueOf(wire.fromComponentId, wire.fromOutputIndex) ?: false
            val color = if (simulation != null) {
                if (isHigh) wireHigh else wireLow
            } else {
                if (from.type == GateType.INPUT && from.inputState) wireHigh else wireLow
            }
            drawWire(canvas, start.first, start.second, end.first, end.second, color, density)
        }

        val gateColor = Color.WHITE
        val gateBorder = Color.argb(90, 66, 71, 78)

        circuit.components.forEach { comp ->
            val posX = comp.x
            val posY = comp.y
            val isCustom = comp.type == GateType.CUSTOM
            val baseFill = if (isCustom) Color.rgb(211, 249, 233) else gateColor
            val baseBorder = if (isCustom) Color.rgb(12, 166, 120) else gateBorder

            val high = if (simulation != null) {
                when (comp.type) {
                    GateType.INPUT, GateType.CLOCK -> comp.inputState
                    else -> simulation.stateOf(comp.id)?.value ?: false
                }
            } else false

            val fillColor = if (simulation != null) {
                if (high) blend(baseFill, wireHigh, 0.35f) else blend(baseFill, wireLow, 0.25f)
            } else baseFill
            val borderColor = if (simulation != null) {
                if (high) blend(baseBorder, wireHigh, 0.7f) else blend(baseBorder, wireLow, 0.6f)
            } else baseBorder

            val saveCount = canvas.save()
            val cx = posX + gateSize / 2f
            val cy = posY + gateSize / 2f
            if (comp.rotation != 0) {
                canvas.rotate(comp.rotation.toFloat(), cx, cy)
            }

            drawGateShape(canvas, comp, posX, posY, gateSize, fillColor, borderColor, density)

            val labelText = comp.label.ifEmpty { comp.type.label }
            val showValue = simulation != null && (
                    comp.type == GateType.INPUT ||
                            comp.type == GateType.OUTPUT ||
                            comp.type == GateType.D_TRIGGER ||
                            comp.type == GateType.SR_TRIGGER ||
                            comp.type == GateType.JK_TRIGGER ||
                            comp.type == GateType.T_TRIGGER ||
                            comp.type == GateType.SEVEN_SEGMENT ||
                            comp.type == GateType.BUZZER
                    )

            val stateText = if (showValue) {
                when (comp.type) {
                    GateType.SEVEN_SEGMENT -> {
                        val inputs = simulation?.stateOf(comp.id)?.inputValues ?: emptyList()
                        val digit = bcdToDigit(inputs)
                        "${comp.label.ifEmpty { "7Seg" }}: ${digit ?: "-"}"
                    }
                    GateType.BUZZER -> {
                        val active = simulation?.stateOf(comp.id)?.inputValues?.firstOrNull() == true
                        if (active) "${comp.label.ifEmpty { "Buzzer" }} ♪"
                        else comp.label.ifEmpty { "Buzzer" }
                    }
                    else -> {
                        val valStr = if (simulation?.stateOf(comp.id)?.value == true) " 1" else " 0"
                        "$labelText$valStr"
                    }
                }
            } else labelText

            val textSize = when (comp.type) {
                GateType.D_TRIGGER, GateType.SR_TRIGGER,
                GateType.JK_TRIGGER, GateType.T_TRIGGER,
                GateType.HALF_ADDER, GateType.FULL_ADDER -> 10f * density
                else -> 12f * density
            }
            val textPaint = Paint().apply {
                color = Color.rgb(26, 28, 30)
                this.textSize = textSize
                textAlign = Paint.Align.CENTER
                isAntiAlias = true
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val fm = textPaint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) / 2f
            canvas.drawText(stateText, cx, baseline, textPaint)

            val portRadius = PORT_RADIUS_DP * density
            val portInput = Color.rgb(12, 166, 120)
            val portOutput = Color.rgb(59, 91, 219)

            if (comp.inputPortCount > 0) {
                val stepY = gateSize / (comp.inputPortCount + 1)
                for (i in 0 until comp.inputPortCount) {
                    val py = posY + stepY * (i + 1)
                    val wire = index.incomingWire(comp.id, i)
                    val isHigh = wire != null && (simulation?.outputValueOf(wire.fromComponentId, wire.fromOutputIndex) ?: false)
                    val c = when {
                        simulation != null && isHigh -> wireHigh
                        simulation != null -> wireLow
                        else -> portInput
                    }
                    canvas.drawCircle(posX, py, portRadius, Paint().apply { color = c; isAntiAlias = true })
                    canvas.drawCircle(posX, py, portRadius, Paint().apply {
                        color = Color.WHITE
                        style = Paint.Style.STROKE
                        strokeWidth = 2.5f
                        isAntiAlias = true
                    })
                }
            }
            if (comp.outputPortCount > 0) {
                val stepY = gateSize / (comp.outputPortCount + 1)
                for (i in 0 until comp.outputPortCount) {
                    val py = posY + stepY * (i + 1)
                    val isHigh = simulation?.outputValueOf(comp.id, i) ?: false
                    val c = when {
                        simulation != null && isHigh -> wireHigh
                        simulation != null -> wireLow
                        else -> portOutput
                    }
                    canvas.drawCircle(posX + gateSize, py, portRadius, Paint().apply { color = c; isAntiAlias = true })
                    canvas.drawCircle(posX + gateSize, py, portRadius, Paint().apply {
                        color = Color.WHITE
                        style = Paint.Style.STROKE
                        strokeWidth = 2.5f
                        isAntiAlias = true
                    })
                }
            }

            canvas.restoreToCount(saveCount)
        }

        return bitmap
    }

    private fun blend(base: Int, overlay: Int, amount: Float): Int {
        val br = Color.red(base); val bg = Color.green(base); val bb = Color.blue(base)
        val or = Color.red(overlay); val og = Color.green(overlay); val ob = Color.blue(overlay)
        val r = (br + (or - br) * amount).toInt().coerceIn(0, 255)
        val g = (bg + (og - bg) * amount).toInt().coerceIn(0, 255)
        val b = (bb + (ob - bb) * amount).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun drawWire(
        canvas: Canvas, startX: Float, startY: Float, endX: Float, endY: Float,
        color: Int, density: Float
    ) {
        val path = Path()
        path.moveTo(startX, startY)
        val curveOffset = abs(endX - startX) * 0.5f
        path.cubicTo(startX + curveOffset, startY, endX - curveOffset, endY, endX, endY)
        canvas.drawPath(path, Paint().apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 3.5f * density
            isAntiAlias = true
            strokeCap = Paint.Cap.ROUND
        })
    }

    private fun getPortOffset(comp: Component, isOutput: Boolean, index: Int, gateSize: Float): Pair<Float, Float> {
        val cx = comp.x + gateSize / 2f
        val cy = comp.y + gateSize / 2f
        val half = gateSize / 2f

        val dx = if (isOutput) half else -half
        val dy = if (isOutput) {
            if (comp.outputPortCount > 1) {
                val stepY = gateSize / (comp.outputPortCount + 1)
                stepY * (index + 1) - half
            } else 0f
        } else {
            if (comp.inputPortCount > 1) {
                val stepY = gateSize / (comp.inputPortCount + 1)
                stepY * (index + 1) - half
            } else 0f
        }

        return when (comp.rotation % 360) {
            90 -> Pair(cx - dy, cy + dx)
            180 -> Pair(cx - dx, cy - dy)
            270 -> Pair(cx + dy, cy - dx)
            else -> Pair(cx + dx, cy + dy)
        }
    }

    private fun drawGateShape(
        canvas: Canvas, comp: Component, posX: Float, posY: Float, size: Float,
        fillColor: Int, borderColor: Int, density: Float
    ) {
        val pad = PAD_INSIDE_DP * density
        val left = posX + pad
        val top = posY + pad
        val right = posX + size - pad
        val bottom = posY + size - pad
        val cx = posX + size / 2f
        val cy = posY + size / 2f
        val corner = 8f * density

        val fillPaint = Paint().apply { color = fillColor; isAntiAlias = true }
        val strokePaint = Paint().apply {
            color = borderColor
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
            isAntiAlias = true
        }

        when (comp.type) {
            GateType.INPUT, GateType.CLOCK,
            GateType.OUTPUT,
            GateType.SEVEN_SEGMENT,
            GateType.BUZZER -> {
                val rect = RectF(left, top, right, bottom)
                canvas.drawRoundRect(rect, corner, corner, fillPaint)
                canvas.drawRoundRect(rect, corner, corner, strokePaint)
            }
            GateType.AND, GateType.NAND -> {
                val path = Path()
                path.moveTo(left, top)
                path.lineTo(cx, top)
                path.arcTo(RectF(left, top, right, bottom), -90f, 180f, false)
                path.lineTo(left, bottom)
                path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, strokePaint)
                if (comp.type == GateType.NAND) {
                    val bx = right + 4f * density
                    canvas.drawCircle(bx, cy, 4f * density, fillPaint)
                    canvas.drawCircle(bx, cy, 4f * density, strokePaint)
                }
            }
            GateType.OR, GateType.NOR, GateType.XOR, GateType.XNOR -> {
                val path = Path()
                path.moveTo(left, top)
                path.quadTo(cx, top, right, cy)
                path.quadTo(cx, bottom, left, bottom)
                path.quadTo(left + 14f * density, cy, left, top)
                path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, strokePaint)
                if (comp.type == GateType.XOR || comp.type == GateType.XNOR) {
                    val extra = Path()
                    extra.moveTo(left - 4f * density, top + 2f * density)
                    extra.quadTo(left + 10f * density, cy, left - 4f * density, bottom - 2f * density)
                    canvas.drawPath(extra, strokePaint)
                }
                if (comp.type == GateType.NOR || comp.type == GateType.XNOR) {
                    val bx = right + 4f * density
                    canvas.drawCircle(bx, cy, 4f * density, fillPaint)
                    canvas.drawCircle(bx, cy, 4f * density, strokePaint)
                }
            }
            GateType.NOT -> {
                val path = Path()
                path.moveTo(left, top)
                path.lineTo(right - 4f * density, cy)
                path.lineTo(left, bottom)
                path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, strokePaint)
                val bx = right
                canvas.drawCircle(bx, cy, 4f * density, fillPaint)
                canvas.drawCircle(bx, cy, 4f * density, strokePaint)
            }
            GateType.D_TRIGGER, GateType.SR_TRIGGER, GateType.JK_TRIGGER, GateType.T_TRIGGER -> {
                val rect = RectF(left, top, right, bottom)
                canvas.drawRoundRect(rect, corner, corner, fillPaint)
                canvas.drawRoundRect(rect, corner, corner, strokePaint)
                val symPaint = Paint().apply {
                    color = withAlpha(borderColor, 0.4f)
                    style = Paint.Style.STROKE
                    strokeWidth = 1.2f * density
                    isAntiAlias = true
                }
                val sx = left + 8f * density
                val sy = top + 8f * density
                val ss = 8f * density
                when (comp.type) {
                    GateType.D_TRIGGER -> {
                        canvas.drawLine(sx, sy, sx + ss, sy + ss / 2, symPaint)
                        canvas.drawLine(sx, sy + ss, sx + ss, sy + ss / 2, symPaint)
                    }
                    GateType.SR_TRIGGER -> {
                        canvas.drawLine(sx, sy + ss / 3, sx + ss, sy + ss / 3, symPaint)
                        canvas.drawLine(sx, sy + 2 * ss / 3, sx + ss, sy + 2 * ss / 3, symPaint)
                    }
                    GateType.JK_TRIGGER -> {
                        val gap = ss / 2.5f
                        canvas.drawLine(sx, sy, sx, sy + ss, symPaint)
                        canvas.drawLine(sx + gap, sy, sx + gap, sy + ss, symPaint)
                        canvas.drawLine(sx + 2 * gap, sy, sx + 2 * gap, sy + ss, symPaint)
                    }
                    GateType.T_TRIGGER -> {
                        canvas.drawLine(sx + ss / 2, sy, sx + ss / 2, sy + ss, symPaint)
                        canvas.drawLine(sx, sy, sx + ss, sy, symPaint)
                    }
                    else -> Unit
                }
            }
            GateType.MUX -> {
                val path = Path()
                path.moveTo(left, top)
                path.lineTo(right, top + 10f * density)
                path.lineTo(right, bottom - 10f * density)
                path.lineTo(left, bottom)
                path.close()
                canvas.drawPath(path, fillPaint)
                canvas.drawPath(path, strokePaint)
            }
            GateType.HALF_ADDER, GateType.FULL_ADDER -> {
                val rect = RectF(left, top, right, bottom)
                canvas.drawRoundRect(rect, corner, corner, fillPaint)
                canvas.drawRoundRect(rect, corner, corner, strokePaint)
                val symPaint = Paint().apply {
                    color = withAlpha(borderColor, 0.4f)
                    style = Paint.Style.STROKE
                    strokeWidth = 1.5f * density
                    isAntiAlias = true
                }
                val pcx = left + 10f * density
                val pcy = top + 10f * density
                val ps = 4f * density
                canvas.drawLine(pcx - ps, pcy, pcx + ps, pcy, symPaint)
                canvas.drawLine(pcx, pcy - ps, pcx, pcy + ps, symPaint)
            }
            GateType.CUSTOM -> {
                val rect = RectF(left, top, right, bottom)
                canvas.drawRoundRect(rect, corner, corner, fillPaint)
                canvas.drawRoundRect(rect, corner, corner, strokePaint)
                val inner = RectF(left + 4f * density, top + 4f * density, right - 4f * density, bottom - 4f * density)
                canvas.drawRoundRect(inner, corner * 0.75f, corner * 0.75f, Paint().apply {
                    color = withAlpha(borderColor, 0.5f)
                    style = Paint.Style.STROKE
                    strokeWidth = 1f * density
                    isAntiAlias = true
                })
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (Color.alpha(color) * alpha).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun bcdToDigit(inputs: List<Boolean>): Int? {
        if (inputs.size < 4) return null
        var value = 0
        if (inputs[0]) value += 1
        if (inputs[1]) value += 2
        if (inputs[2]) value += 4
        if (inputs[3]) value += 8
        return if (value in 0..9) value else null
    }
}