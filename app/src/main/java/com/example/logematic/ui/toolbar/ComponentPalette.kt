package com.example.logematic.ui.toolbar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.logematic.core.model.GateType

private data class PaletteCategory(
    val title: String,
    val gates: List<GateType>
)

@Composable
fun ComponentPalette(
    gates: List<GateType>,
    selectedGate: GateType?,
    onGateClick: (GateType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val categories = listOf(
        PaletteCategory(
            title = "ПОРТЫ",
            gates = listOf(GateType.INPUT, GateType.CLOCK, GateType.OUTPUT)
        ),
        PaletteCategory(
            title = "ЛОГИКА",
            gates = listOf(
                GateType.AND, GateType.OR, GateType.NOT,
                GateType.NAND, GateType.NOR, GateType.XOR, GateType.XNOR
            )
        ),
        PaletteCategory(
            title = "ПАМЯТЬ",
            gates = listOf(
                GateType.D_TRIGGER, GateType.SR_TRIGGER,
                GateType.JK_TRIGGER, GateType.T_TRIGGER
            )
        ),
        PaletteCategory(
            title = "ВЫЧИСЛЕНИЯ",
            gates = listOf(GateType.MUX, GateType.HALF_ADDER, GateType.FULL_ADDER)
        ),
        PaletteCategory(
            title = "ИНДИКАЦИЯ",
            gates = listOf(GateType.SEVEN_SEGMENT, GateType.BUZZER)
        )
    ).map { cat ->
        cat.copy(gates = cat.gates.filter { it in gates })
    }.filter { it.gates.isNotEmpty() }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 4.dp
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            categories.forEach { category ->
                item(key = "header_${category.title}") {
                    Text(
                        text = category.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 2.dp)
                    )
                }

                items(category.gates, key = { it.name }) { gate ->
                    PaletteItem(
                        gate = gate,
                        isSelected = gate == selectedGate,
                        onClick = { onGateClick(gate) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PaletteItem(
    gate: GateType,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    val contentColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GateMiniIcon(gate = gate, tint = contentColor)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = gateDisplayName(gate),
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 11.sp
            )
        }
    }
}

private fun gateDisplayName(gate: GateType): String = when (gate) {
    GateType.INPUT -> "Вход"
    GateType.CLOCK -> "Такт"
    GateType.OUTPUT -> "Выход"
    GateType.AND -> "AND"
    GateType.OR -> "OR"
    GateType.NOT -> "NOT"
    GateType.NAND -> "NAND"
    GateType.NOR -> "NOR"
    GateType.XOR -> "XOR"
    GateType.XNOR -> "XNOR"
    GateType.D_TRIGGER -> "D-Latch"
    GateType.SR_TRIGGER -> "SR-Latch"
    GateType.JK_TRIGGER -> "JK-FF"
    GateType.T_TRIGGER -> "T-FF"
    GateType.MUX -> "MUX 2:1"
    GateType.HALF_ADDER -> "Полусум"
    GateType.FULL_ADDER -> "Полн.сум"
    GateType.SEVEN_SEGMENT -> "7-сегм."
    GateType.BUZZER -> "Динамик"
    GateType.CUSTOM -> "Блок"
}

@Composable
private fun GateMiniIcon(
    gate: GateType,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.8.dp.toPx())
        val fillColor = tint.copy(alpha = 0.15f)
        val corner = CornerRadius(3.dp.toPx())

        when (gate) {
            GateType.INPUT, GateType.CLOCK -> {
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(w * 0.1f, h * 0.2f),
                    size = Size(w * 0.8f, h * 0.6f),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.1f, h * 0.2f),
                    size = Size(w * 0.8f, h * 0.6f),
                    cornerRadius = corner,
                    style = stroke
                )
                if (gate == GateType.CLOCK) {
                    val p = Path().apply {
                        moveTo(w * 0.2f, h * 0.65f)
                        lineTo(w * 0.2f, h * 0.35f)
                        lineTo(w * 0.5f, h * 0.35f)
                        lineTo(w * 0.5f, h * 0.65f)
                        lineTo(w * 0.8f, h * 0.65f)
                    }
                    drawPath(p, tint, style = Stroke(width = 1.5.dp.toPx()))
                } else {
                    drawCircle(tint, radius = w * 0.12f, center = Offset(w * 0.5f, h * 0.5f))
                }
            }

            GateType.OUTPUT -> {
                drawCircle(color = fillColor, radius = w * 0.35f, center = Offset(w * 0.5f, h * 0.5f))
                drawCircle(color = tint, radius = w * 0.35f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                drawCircle(tint, radius = w * 0.12f, center = Offset(w * 0.5f, h * 0.5f))
            }

            GateType.AND, GateType.NAND -> {
                val path = Path().apply {
                    moveTo(w * 0.15f, h * 0.2f)
                    lineTo(w * 0.5f, h * 0.2f)
                    arcTo(
                        rect = androidx.compose.ui.geometry.Rect(
                            left = w * 0.1f, top = h * 0.2f,
                            right = w * 0.9f, bottom = h * 0.8f
                        ),
                        startAngleDegrees = -90f,
                        sweepAngleDegrees = 180f,
                        forceMoveTo = false
                    )
                    lineTo(w * 0.15f, h * 0.8f)
                    close()
                }
                drawPath(path, fillColor)
                drawPath(path, tint, style = stroke)
                if (gate == GateType.NAND) {
                    drawCircle(tint, radius = w * 0.1f, center = Offset(w * 0.85f, h * 0.5f))
                }
            }

            GateType.OR, GateType.NOR, GateType.XOR, GateType.XNOR -> {
                val path = Path().apply {
                    moveTo(w * 0.15f, h * 0.2f)
                    quadraticTo(w * 0.45f, h * 0.2f, w * 0.7f, h * 0.5f)
                    quadraticTo(w * 0.45f, h * 0.8f, w * 0.15f, h * 0.8f)
                    quadraticTo(w * 0.35f, h * 0.5f, w * 0.15f, h * 0.2f)
                    close()
                }
                drawPath(path, fillColor)
                drawPath(path, tint, style = stroke)
                if (gate == GateType.XOR || gate == GateType.XNOR) {
                    val extra = Path().apply {
                        moveTo(w * 0.05f, h * 0.2f)
                        quadraticTo(w * 0.25f, h * 0.5f, w * 0.05f, h * 0.8f)
                    }
                    drawPath(extra, tint, style = stroke)
                }
                if (gate == GateType.NOR || gate == GateType.XNOR) {
                    drawCircle(tint, radius = w * 0.1f, center = Offset(w * 0.78f, h * 0.5f))
                }
            }

            GateType.NOT -> {
                val path = Path().apply {
                    moveTo(w * 0.2f, h * 0.25f)
                    lineTo(w * 0.7f, h * 0.5f)
                    lineTo(w * 0.2f, h * 0.75f)
                    close()
                }
                drawPath(path, fillColor)
                drawPath(path, tint, style = stroke)
                drawCircle(tint, radius = w * 0.1f, center = Offset(w * 0.8f, h * 0.5f))
            }

            GateType.D_TRIGGER, GateType.SR_TRIGGER,
            GateType.JK_TRIGGER, GateType.T_TRIGGER -> {
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(w * 0.15f, h * 0.2f),
                    size = Size(w * 0.7f, h * 0.6f),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.15f, h * 0.2f),
                    size = Size(w * 0.7f, h * 0.6f),
                    cornerRadius = corner,
                    style = stroke
                )
                when (gate) {
                    GateType.D_TRIGGER -> {
                        drawLine(tint, Offset(w * 0.25f, h * 0.4f), Offset(w * 0.35f, h * 0.5f), strokeWidth = 1.5.dp.toPx())
                        drawLine(tint, Offset(w * 0.25f, h * 0.6f), Offset(w * 0.35f, h * 0.5f), strokeWidth = 1.5.dp.toPx())
                    }
                    GateType.SR_TRIGGER -> {
                        drawLine(tint, Offset(w * 0.35f, h * 0.35f), Offset(w * 0.65f, h * 0.35f), strokeWidth = 1.5.dp.toPx())
                        drawLine(tint, Offset(w * 0.35f, h * 0.65f), Offset(w * 0.65f, h * 0.65f), strokeWidth = 1.5.dp.toPx())
                    }
                    GateType.JK_TRIGGER -> {
                        drawLine(tint, Offset(w * 0.35f, h * 0.35f), Offset(w * 0.35f, h * 0.65f), strokeWidth = 1.5.dp.toPx())
                        drawLine(tint, Offset(w * 0.5f, h * 0.35f), Offset(w * 0.5f, h * 0.65f), strokeWidth = 1.5.dp.toPx())
                        drawLine(tint, Offset(w * 0.65f, h * 0.35f), Offset(w * 0.65f, h * 0.65f), strokeWidth = 1.5.dp.toPx())
                    }
                    GateType.T_TRIGGER -> {
                        drawLine(tint, Offset(w * 0.35f, h * 0.35f), Offset(w * 0.65f, h * 0.35f), strokeWidth = 1.5.dp.toPx())
                        drawLine(tint, Offset(w * 0.5f, h * 0.35f), Offset(w * 0.5f, h * 0.65f), strokeWidth = 1.5.dp.toPx())
                    }
                    else -> Unit
                }
            }

            GateType.MUX -> {
                val path = Path().apply {
                    moveTo(w * 0.15f, h * 0.2f)
                    lineTo(w * 0.85f, h * 0.35f)
                    lineTo(w * 0.85f, h * 0.65f)
                    lineTo(w * 0.15f, h * 0.8f)
                    close()
                }
                drawPath(path, fillColor)
                drawPath(path, tint, style = stroke)
            }

            GateType.HALF_ADDER, GateType.FULL_ADDER -> {
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(w * 0.15f, h * 0.2f),
                    size = Size(w * 0.7f, h * 0.6f),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.15f, h * 0.2f),
                    size = Size(w * 0.7f, h * 0.6f),
                    cornerRadius = corner,
                    style = stroke
                )
                drawLine(tint, Offset(w * 0.5f, h * 0.35f), Offset(w * 0.5f, h * 0.65f), strokeWidth = 1.5.dp.toPx())
                drawLine(tint, Offset(w * 0.35f, h * 0.5f), Offset(w * 0.65f, h * 0.5f), strokeWidth = 1.5.dp.toPx())
            }

            GateType.SEVEN_SEGMENT -> {
                // Рамка индикатора
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(w * 0.15f, h * 0.1f),
                    size = Size(w * 0.7f, h * 0.8f),
                    cornerRadius = corner
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.15f, h * 0.1f),
                    size = Size(w * 0.7f, h * 0.8f),
                    cornerRadius = corner,
                    style = stroke
                )
                // Сегменты в форме восьмерки
                val sx = w * 0.3f
                val sy = h * 0.25f
                val sw = w * 0.4f
                val sh = h * 0.5f
                drawLine(tint, Offset(sx, sy), Offset(sx + sw, sy), strokeWidth = 1.5.dp.toPx())
                drawLine(tint, Offset(sx + sw, sy), Offset(sx + sw, sy + sh / 2), strokeWidth = 1.5.dp.toPx())
                drawLine(tint, Offset(sx + sw, sy + sh / 2), Offset(sx + sw, sy + sh), strokeWidth = 1.5.dp.toPx())
                drawLine(tint, Offset(sx, sy + sh), Offset(sx + sw, sy + sh), strokeWidth = 1.5.dp.toPx())
                drawLine(tint, Offset(sx, sy), Offset(sx, sy + sh / 2), strokeWidth = 1.5.dp.toPx())
                drawLine(tint, Offset(sx, sy + sh / 2), Offset(sx, sy + sh), strokeWidth = 1.5.dp.toPx())
                drawLine(tint, Offset(sx, sy + sh / 2), Offset(sx + sw, sy + sh / 2), strokeWidth = 1.5.dp.toPx())
            }

            GateType.BUZZER -> {
                drawCircle(
                    color = fillColor,
                    radius = w * 0.35f,
                    center = Offset(w * 0.5f, h * 0.5f)
                )
                drawCircle(
                    color = tint,
                    radius = w * 0.35f,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = stroke
                )
                // Звуковые волны
                drawArc(
                    color = tint,
                    startAngle = -60f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(w * 0.55f, h * 0.25f),
                    size = Size(w * 0.25f, h * 0.5f),
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawArc(
                    color = tint,
                    startAngle = -60f,
                    sweepAngle = 120f,
                    useCenter = false,
                    topLeft = Offset(w * 0.65f, h * 0.15f),
                    size = Size(w * 0.35f, h * 0.7f),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            GateType.CUSTOM -> Unit
        }
    }
}