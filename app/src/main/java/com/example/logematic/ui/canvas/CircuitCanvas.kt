package com.example.logematic.ui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.CircuitIndex
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.GateType
import com.example.logematic.core.simulation.SimulationResult
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Composable
fun CircuitCanvas(
    circuit: Circuit,
    simulation: SimulationResult?,
    pendingWireStart: Pair<String, Int>?,
    selectedComponentIds: Set<String>,
    onCanvasTap: (Float, Float) -> Unit,
    onComponentClick: (String) -> Unit,
    onComponentDoubleTap: (String) -> Unit,
    onComponentDrag: (String, Float, Float) -> Unit,
    onGroupDrag: (Float, Float) -> Unit,
    onBoxSelect: (Set<String>) -> Unit,
    onOutputPortClick: (String, Int) -> Unit,
    onInputPortClick: (String, Int) -> Unit,
    onComponentDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
    diagnosticComponentIds: Set<String> = emptySet(),
    diagnosticWireIds: Set<String> = emptySet(),
    diagnosticIsError: Boolean = false,
    diagnosticFocusRequest: Int = 0,
    onClearDiagnosticFocus: () -> Unit = {},
) {
    val bg = MaterialTheme.colorScheme.surfaceVariant
    val gridMinorColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val gridMajorColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
    val gateColor = MaterialTheme.colorScheme.surface
    val gateBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val selectionColor = MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val shadowColor = if (isDark) Color.Black.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.12f)

    val customGateColor = MaterialTheme.colorScheme.secondaryContainer
    val customBorderColor = MaterialTheme.colorScheme.secondary

    val portInputColor = MaterialTheme.colorScheme.secondary
    val portOutputColor = MaterialTheme.colorScheme.primary
    val pendingPortColor = MaterialTheme.colorScheme.tertiary
    val wireHighColor = Color(0xFFFF6B35)
    val wireLowColor = Color(0xFF8FA3B0)
    val wireNeutralColor = MaterialTheme.colorScheme.primary

    var draggedComponentId by remember(circuit.id) { mutableStateOf<String?>(null) }
    var isDraggingGroup by remember(circuit.id) { mutableStateOf(false) }
    var dragOffset by remember(circuit.id) { mutableStateOf(Offset.Zero) }

    var selectionStart by remember(circuit.id) { mutableStateOf<Offset?>(null) }
    var selectionEnd by remember(circuit.id) { mutableStateOf<Offset?>(null) }

    var viewport by remember(circuit.id) { mutableStateOf(CanvasViewport()) }
    var navigationMode by remember(circuit.id) { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current

    val index = remember(circuit) { CircuitIndex(circuit) }
    val currentCircuit by rememberUpdatedState(circuit)
    val currentSelectedIds by rememberUpdatedState(selectedComponentIds)

    val gateWidthDp = 72.dp
    val gateHeightDp = 72.dp
    val portRadiusDp = 6.5.dp
    val hitRadiusDp = 24.dp
    val gridStepDp = 24.dp
    val diagnosticColor = if (diagnosticIsError) MaterialTheme.colorScheme.error
        else if (isDark) Color(0xFFFFCC80) else Color(0xFFB36B00)

    // Переход к диагностируемому элементу меняет только область просмотра, но не выделение.
    LaunchedEffect(circuit.id, diagnosticFocusRequest, canvasSize) {
        if (diagnosticComponentIds.isNotEmpty() && canvasSize.width > 0 && canvasSize.height > 0) {
            val targets = circuit.components.filter {
                it.id in diagnosticComponentIds && it.x.isFinite() && it.y.isFinite()
            }
            if (targets.isNotEmpty()) {
                val gateW = with(density) { gateWidthDp.toPx() }
                val gateH = with(density) { gateHeightDp.toPx() }
                viewport = CanvasViewport.fit(
                    targets.minOf { it.x }, targets.minOf { it.y },
                    targets.maxOf { it.x + gateW }, targets.maxOf { it.y + gateH },
                    canvasSize.width.toFloat(),
                    (canvasSize.height.toFloat() - with(density) { 56.dp.toPx() }).coerceAtLeast(1f),
                    with(density) { 32.dp.toPx() }
                )
            }
        }
    }

    val currentCanvasTap by rememberUpdatedState(onCanvasTap)
    val currentComponentClick by rememberUpdatedState(onComponentClick)
    val currentComponentDoubleTap by rememberUpdatedState(onComponentDoubleTap)
    val currentComponentDrag by rememberUpdatedState(onComponentDrag)
    val currentGroupDrag by rememberUpdatedState(onGroupDrag)
    val currentBoxSelect by rememberUpdatedState(onBoxSelect)
    val currentOutputPortClick by rememberUpdatedState(onOutputPortClick)
    val currentInputPortClick by rememberUpdatedState(onInputPortClick)
    val currentComponentDelete by rememberUpdatedState(onComponentDelete)

    Box(modifier = modifier.fillMaxSize().clipToBounds()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .background(bg)
                .onSizeChanged { canvasSize = it }
                .pointerInput(circuit.id, navigationMode) {
                    if (navigationMode) {
                        detectTransformGestures(panZoomLock = true) { centroid, pan, zoomChange, _ ->
                            viewport = viewport.transform(centroid.x, centroid.y, pan.x, pan.y, zoomChange)
                        }
                    } else detectTapGestures(
                        onLongPress = { screenOffset ->
                            val offset = viewport.screenToWorld(screenOffset.x, screenOffset.y).let { Offset(it.x, it.y) }
                            val w = gateWidthDp.toPx()
                            val h = gateHeightDp.toPx()
                            val hitComponent = currentCircuit.components.lastOrNull { comp ->
                                offset.x >= comp.x && offset.x <= comp.x + w &&
                                        offset.y >= comp.y && offset.y <= comp.y + h
                            }
                            hitComponent?.let { currentComponentDelete(it.id) }
                        },
                        onDoubleTap = { screenOffset ->
                            val offset = viewport.screenToWorld(screenOffset.x, screenOffset.y).let { Offset(it.x, it.y) }
                            val w = gateWidthDp.toPx()
                            val h = gateHeightDp.toPx()
                            val hitComponent = currentCircuit.components.lastOrNull { comp ->
                                offset.x >= comp.x && offset.x <= comp.x + w &&
                                        offset.y >= comp.y && offset.y <= comp.y + h
                            }
                            hitComponent?.let { currentComponentDoubleTap(it.id) }
                        },
                        onTap = { screenOffset ->
                            val offset = viewport.screenToWorld(screenOffset.x, screenOffset.y).let { Offset(it.x, it.y) }
                            if (draggedComponentId != null) return@detectTapGestures

                            val w = gateWidthDp.toPx()
                            val h = gateHeightDp.toPx()
                            val hitRadius = minOf(hitRadiusDp.toPx(), hitRadiusDp.toPx() / viewport.zoom)

                            var closestDist = Float.MAX_VALUE
                            var closestCompId: String? = null
                            var closestPortIndex = -1
                            var isOutputPort = false

                            for (comp in currentCircuit.components) {
                                if (comp.outputPortCount > 0) {
                                    for (i in 0 until comp.outputPortCount) {
                                        val pos = getPortOffset(comp, true, i, w, h)
                                        val dist = distance(offset, pos)
                                        if (dist < hitRadius && dist < closestDist) {
                                            closestDist = dist
                                            closestCompId = comp.id
                                            closestPortIndex = i
                                            isOutputPort = true
                                        }
                                    }
                                }
                                if (comp.inputPortCount > 0) {
                                    for (i in 0 until comp.inputPortCount) {
                                        val pos = getPortOffset(comp, false, i, w, h)
                                        val dist = distance(offset, pos)
                                        if (dist < hitRadius && dist < closestDist) {
                                            closestDist = dist
                                            closestCompId = comp.id
                                            closestPortIndex = i
                                            isOutputPort = false
                                        }
                                    }
                                }
                            }

                            if (closestCompId != null) {
                                if (isOutputPort) currentOutputPortClick(closestCompId, closestPortIndex)
                                else currentInputPortClick(closestCompId, closestPortIndex)
                                return@detectTapGestures
                            }

                            val clickedComp = currentCircuit.components.lastOrNull { comp ->
                                offset.x >= comp.x && offset.x <= comp.x + w &&
                                        offset.y >= comp.y && offset.y <= comp.y + h
                            }
                            if (clickedComp != null) {
                                currentComponentClick(clickedComp.id)
                                return@detectTapGestures
                            }

                            val step = gridStepDp.toPx()
                            val snapX = (offset.x - w / 2).snapToGrid(step)
                            val snapY = (offset.y - h / 2).snapToGrid(step)
                            currentCanvasTap(snapX, snapY)
                        }
                    )
                }
                .pointerInput(circuit.id, navigationMode) {
                    if (!navigationMode) detectDragGestures(
                        onDragStart = { screenOffset ->
                            val offset = viewport.screenToWorld(screenOffset.x, screenOffset.y).let { Offset(it.x, it.y) }
                            val w = gateWidthDp.toPx()
                            val h = gateHeightDp.toPx()

                            val hitComponent = currentCircuit.components.lastOrNull { comp ->
                                offset.x >= comp.x && offset.x <= comp.x + w &&
                                        offset.y >= comp.y && offset.y <= comp.y + h
                            }

                            if (hitComponent != null) {
                                draggedComponentId = hitComponent.id
                                isDraggingGroup = currentSelectedIds.contains(hitComponent.id)
                            } else {
                                selectionStart = offset
                                selectionEnd = offset
                                currentBoxSelect(emptySet())
                            }
                            dragOffset = Offset.Zero
                        },
                        onDrag = { change, screenDrag ->
                            change.consume()
                            val dragAmount = screenDrag / viewport.zoom
                            if (draggedComponentId != null) {
                                dragOffset = Offset(dragOffset.x + dragAmount.x, dragOffset.y + dragAmount.y)
                            } else if (selectionStart != null) {
                                val currentEnd = selectionEnd ?: selectionStart!!
                                selectionEnd = Offset(currentEnd.x + dragAmount.x, currentEnd.y + dragAmount.y)
                            }
                        },
                        onDragEnd = {
                            if (draggedComponentId != null) {
                                if (isDraggingGroup) {
                                    currentGroupDrag(dragOffset.x, dragOffset.y)
                                } else {
                                    val comp = currentCircuit.component(draggedComponentId!!)
                                    if (comp != null) {
                                        val step = gridStepDp.toPx()
                                        val finalX = (comp.x + dragOffset.x).snapToGrid(step)
                                        val finalY = (comp.y + dragOffset.y).snapToGrid(step)
                                        currentComponentDrag(draggedComponentId!!, finalX, finalY)
                                    }
                                }
                            } else if (selectionStart != null && selectionEnd != null) {
                                val rect = selectionRect(selectionStart!!, selectionEnd!!)
                                val selected = currentCircuit.components.filter { comp ->
                                    val compRect = Rect(comp.x, comp.y, comp.x + gateWidthDp.toPx(), comp.y + gateHeightDp.toPx())
                                    rect.overlaps(compRect)
                                }.map { it.id }.toSet()
                                currentBoxSelect(selected)
                            }
                            draggedComponentId = null
                            isDraggingGroup = false
                            dragOffset = Offset.Zero
                            selectionStart = null
                            selectionEnd = null
                        },
                        onDragCancel = {
                            draggedComponentId = null
                            isDraggingGroup = false
                            dragOffset = Offset.Zero
                            selectionStart = null
                            selectionEnd = null
                        }
                    )
                }
        ) {
            val w = gateWidthDp.toPx()
            val h = gateHeightDp.toPx()
            val portRadius = portRadiusDp.toPx()
            val step = gridStepDp.toPx()

            // Сетка экрана выравнивается по преобразованному началу координат схемы.
            fun drawGrid(spacing: Float, color: Color, stroke: Float) {
                var x = ((viewport.offsetX % spacing) + spacing) % spacing
                while (x <= size.width) {
                    drawLine(color, Offset(x, 0f), Offset(x, size.height), stroke)
                    x += spacing
                }
                var y = ((viewport.offsetY % spacing) + spacing) % spacing
                while (y <= size.height) {
                    drawLine(color, Offset(0f, y), Offset(size.width, y), stroke)
                    y += spacing
                }
            }
            val screenStep = step * viewport.zoom
            if (screenStep >= 8.dp.toPx()) drawGrid(screenStep, gridMinorColor, 1f)
            drawGrid(screenStep * 4f, gridMajorColor, 1.5f)

            // Для отрисовки и определения выбранного элемента используются одни координаты схемы.
            withTransform({
                translate(viewport.offsetX, viewport.offsetY)
                scale(viewport.zoom, viewport.zoom, pivot = Offset.Zero)
            }) {
                // Рамка выделения
                if (selectionStart != null && selectionEnd != null) {
                    val rect = selectionRect(selectionStart!!, selectionEnd!!)
                    drawRect(color = selectionColor.copy(alpha = 0.12f), topLeft = rect.topLeft, size = rect.size, style = Fill)
                    drawRect(color = selectionColor, topLeft = rect.topLeft, size = rect.size, style = Stroke(width = 2.dp.toPx()))
                }

                // Провода
                circuit.wires.forEach { wire ->
                    val fromComp = index.component(wire.fromComponentId) ?: return@forEach
                    val toComp = index.component(wire.toComponentId) ?: return@forEach
                    if (wire.fromOutputIndex !in 0 until fromComp.outputPortCount ||
                        wire.toInputIndex !in 0 until toComp.inputPortCount) return@forEach

                    val isFromDragging = fromComp.id == draggedComponentId || (isDraggingGroup && currentSelectedIds.contains(fromComp.id))
                    val isToDragging = toComp.id == draggedComponentId || (isDraggingGroup && currentSelectedIds.contains(toComp.id))

                    val fromCompPos = fromComp.copy(
                        x = fromComp.x + if (isFromDragging) dragOffset.x else 0f,
                        y = fromComp.y + if (isFromDragging) dragOffset.y else 0f
                    )
                    val toCompPos = toComp.copy(
                        x = toComp.x + if (isToDragging) dragOffset.x else 0f,
                        y = toComp.y + if (isToDragging) dragOffset.y else 0f
                    )

                    val start = getPortOffset(fromCompPos, true, wire.fromOutputIndex, w, h)
                    val end = getPortOffset(toCompPos, false, wire.toInputIndex, w, h)

                    val isHigh = simulation?.outputValueOf(wire.fromComponentId, wire.fromOutputIndex) ?: false
                    val color = if (simulation != null) {
                        if (isHigh) wireHighColor else wireLowColor
                    } else {
                        if (fromComp.type == GateType.INPUT && fromComp.inputState) wireHighColor else wireLowColor
                    }

                    // Цвет сохраняет логический уровень сигнала, а диагностируемый провод получает обводку.
                    if (wire.id in diagnosticWireIds) {
                        drawWire(start.x, start.y, end.x, end.y, diagnosticColor, widthDp = 8f)
                    }
                    drawWire(start.x, start.y, end.x, end.y, color)
                }

                // Временный провод
                if (pendingWireStart != null) {
                    val startComp = index.component(pendingWireStart.first)
                    if (startComp != null) {
                        val isDragging = startComp.id == draggedComponentId ||
                            (isDraggingGroup && currentSelectedIds.contains(startComp.id))
                        val startPos = getPortOffset(
                            if (isDragging) startComp.copy(x = startComp.x + dragOffset.x, y = startComp.y + dragOffset.y) else startComp,
                            true, pendingWireStart.second, w, h
                        )
                        drawWire(startPos.x, startPos.y, startPos.x + 40f, startPos.y, pendingPortColor.copy(alpha = 0.7f))
                    }
                }

                // Компоненты
                circuit.components.forEach { component ->
                    val isDragging = component.id == draggedComponentId
                    val isGroupDragging = isDraggingGroup && currentSelectedIds.contains(component.id)
                    val posX = component.x + if (isDragging || isGroupDragging) dragOffset.x else 0f
                    val posY = component.y + if (isDragging || isGroupDragging) dragOffset.y else 0f

                    val isSelected = currentSelectedIds.contains(component.id)
                    val center = Offset(posX + w / 2, posY + h / 2)
                    val isCustom = component.type == GateType.CUSTOM

                    val baseFill = if (isCustom) customGateColor else gateColor
                    val baseBorder = if (isCustom) customBorderColor else gateBorderColor

                    val high: Boolean = if (simulation != null) {
                        when (component.type) {
                            GateType.INPUT, GateType.CLOCK -> component.inputState
                            else -> simulation.stateOf(component.id)?.value ?: false
                        }
                    } else false

                    val fillColor = if (simulation != null) {
                        if (high) lerp(baseFill, wireHighColor, 0.35f)
                        else lerp(baseFill, wireLowColor, 0.25f)
                    } else baseFill

                    val borderColor = if (simulation != null) {
                        if (high) lerp(baseBorder, wireHighColor, 0.7f)
                        else lerp(baseBorder, wireLowColor, 0.6f)
                    } else baseBorder

                    val labelText = component.label.ifEmpty { component.type.label }
                    val showValue = simulation != null && (
                            component.type == GateType.INPUT ||
                                    component.type == GateType.OUTPUT ||
                                    component.type == GateType.D_TRIGGER ||
                                    component.type == GateType.SR_TRIGGER ||
                                    component.type == GateType.JK_TRIGGER ||
                                    component.type == GateType.T_TRIGGER ||
                                    component.type == GateType.SEVEN_SEGMENT ||
                                    component.type == GateType.BUZZER
                            )

                    val stateText = if (showValue) {
                        when (component.type) {
                            GateType.SEVEN_SEGMENT -> {
                                val inputs = simulation?.stateOf(component.id)?.inputValues ?: emptyList()
                                val digit = bcdToDigit(inputs)
                                "${component.label.ifEmpty { "7Seg" }}: ${digit ?: "-"}"
                            }
                            GateType.BUZZER -> {
                                val active = simulation?.stateOf(component.id)?.inputValues?.firstOrNull() == true
                                if (active) "${component.label.ifEmpty { "Buzzer" }} ♪"
                                else component.label.ifEmpty { "Buzzer" }
                            }
                            else -> {
                                val valStr = if (simulation?.stateOf(component.id)?.value == true) " 1" else " 0"
                                "$labelText$valStr"
                            }
                        }
                    } else labelText

                    val labelTextSize = when (component.type) {
                        GateType.D_TRIGGER, GateType.SR_TRIGGER,
                        GateType.JK_TRIGGER, GateType.T_TRIGGER,
                        GateType.HALF_ADDER, GateType.FULL_ADDER -> 10.dp.toPx()
                        else -> 12.dp.toPx()
                    }

                    if (isSelected) {
                        drawRoundRect(
                            color = selectionColor.copy(alpha = 0.25f),
                            topLeft = Offset(posX - 6f, posY - 6f),
                            size = Size(w + 12f, h + 12f),
                            cornerRadius = CornerRadius(14.dp.toPx())
                        )
                        drawRoundRect(
                            color = selectionColor,
                            topLeft = Offset(posX - 4f, posY - 4f),
                            size = Size(w + 8f, h + 8f),
                            cornerRadius = CornerRadius(13.dp.toPx()),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    if (component.id in diagnosticComponentIds) {
                        val pad = 9.dp.toPx()
                        drawRoundRect(
                            color = diagnosticColor,
                            topLeft = Offset(posX - pad, posY - pad),
                            size = Size(w + 2 * pad, h + 2 * pad),
                            cornerRadius = CornerRadius(14.dp.toPx()),
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }

                    rotate(degrees = component.rotation.toFloat(), pivot = center) {
                        translate(top = 2.dp.toPx()) {
                            drawGateShape(
                                component = component,
                                posX = posX, posY = posY, w = w, h = h,
                                fillColor = shadowColor,
                                borderColor = shadowColor,
                                strokeWidth = 1.5.dp.toPx(),
                                isShadow = true,
                                accentColor = shadowColor
                            )
                        }

                        drawGateShape(
                            component = component,
                            posX = posX, posY = posY, w = w, h = h,
                            fillColor = fillColor,
                            borderColor = borderColor,
                            strokeWidth = 1.5.dp.toPx(),
                            isShadow = false,
                            accentColor = borderColor
                        )

                        drawIntoCanvas { canvas ->
                            val paint = android.graphics.Paint().apply {
                                color = textColor
                                textSize = labelTextSize
                                textAlign = android.graphics.Paint.Align.CENTER
                                isAntiAlias = true
                                typeface = android.graphics.Typeface.create(
                                    android.graphics.Typeface.DEFAULT,
                                    android.graphics.Typeface.BOLD
                                )
                            }
                            val textHeight = paint.descent() - paint.ascent()
                            val textOffset = (textHeight / 2 - paint.descent())
                            canvas.nativeCanvas.drawText(stateText, posX + w / 2, posY + h / 2 + textOffset, paint)
                        }

                        if (component.inputPortCount > 0) {
                            val stepY = h / (component.inputPortCount + 1)
                            for (i in 0 until component.inputPortCount) {
                                val py = posY + stepY * (i + 1)
                                val wire = index.incomingWire(component.id, i)
                                val isHigh = wire != null && (simulation?.outputValueOf(wire.fromComponentId, wire.fromOutputIndex) ?: false)

                                val currentPortColor = when {
                                    simulation != null && isHigh -> wireHighColor
                                    simulation != null -> wireLowColor
                                    pendingWireStart != null -> wireNeutralColor
                                    else -> portInputColor
                                }

                                drawCircle(color = currentPortColor, radius = portRadius, center = Offset(posX, py))
                                drawCircle(color = Color.White, radius = portRadius, center = Offset(posX, py), style = Stroke(width = 2.5f))
                            }
                        }

                        if (component.outputPortCount > 0) {
                            val stepY = h / (component.outputPortCount + 1)
                            for (i in 0 until component.outputPortCount) {
                                val py = posY + stepY * (i + 1)
                                val isPending = pendingWireStart?.first == component.id && pendingWireStart.second == i
                                val isHigh = simulation?.outputValueOf(component.id, i) ?: false

                                val currentPortColor = when {
                                    isPending -> pendingPortColor
                                    simulation != null && isHigh -> wireHighColor
                                    simulation != null -> wireLowColor
                                    else -> portOutputColor
                                }

                                drawCircle(color = currentPortColor, radius = portRadius, center = Offset(posX + w, py))
                                drawCircle(color = Color.White, radius = portRadius, center = Offset(posX + w, py), style = Stroke(width = 2.5f))
                            }
                        }
                    }
                }
            } // Преобразование координат
        } // Область рисования

        if (diagnosticComponentIds.isNotEmpty()) {
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                shape = RoundedCornerShape(12.dp),
                tonalElevation = 4.dp,
                shadowElevation = 4.dp
            ) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp)) {
                    Text(if (diagnosticIsError) "Ошибка" else "Предупреждение",
                        color = diagnosticColor, style = MaterialTheme.typography.labelMedium)
                    IconButton(onClick = onClearDiagnosticFocus) {
                        Icon(Icons.Filled.Close, contentDescription = "Снять подсветку диагностики")
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
            shape = RoundedCornerShape(12.dp),
            tonalElevation = 4.dp,
            shadowElevation = 4.dp
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)
            ) {
                FilterChip(
                    selected = navigationMode,
                    onClick = { navigationMode = !navigationMode },
                    label = { Text(if (navigationMode) "Обзор" else "Правка") }
                )
                IconButton(
                    enabled = viewport.zoom > CanvasViewport.MIN_ZOOM,
                    onClick = {
                        viewport = viewport.transform(canvasSize.width / 2f, canvasSize.height / 2f, 0f, 0f, 1f / 1.25f)
                    }
                ) { Icon(Icons.Filled.Remove, contentDescription = "Уменьшить масштаб") }
                Text("${(viewport.zoom * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                IconButton(
                    enabled = viewport.zoom < CanvasViewport.MAX_ZOOM,
                    onClick = {
                        viewport = viewport.transform(canvasSize.width / 2f, canvasSize.height / 2f, 0f, 0f, 1.25f)
                    }
                ) { Icon(Icons.Filled.Add, contentDescription = "Увеличить масштаб") }
                IconButton(onClick = {
                    viewport = if (circuit.components.isEmpty()) CanvasViewport() else {
                        val gateW = with(density) { gateWidthDp.toPx() }
                        val gateH = with(density) { gateHeightDp.toPx() }
                        CanvasViewport.fit(
                            circuit.components.minOf { it.x },
                            circuit.components.minOf { it.y },
                            circuit.components.maxOf { it.x + gateW },
                            circuit.components.maxOf { it.y + gateH },
                            canvasSize.width.toFloat(),
                            canvasSize.height.toFloat() - with(density) { 56.dp.toPx() },
                            with(density) { 24.dp.toPx() }
                        )
                    }
                }) { Icon(Icons.Filled.FitScreen, contentDescription = "Вписать схему в экран") }
            }
        }
    } // Контейнер
}

private fun selectionRect(start: Offset, end: Offset): Rect = Rect(
    left = minOf(start.x, end.x),
    top = minOf(start.y, end.y),
    right = maxOf(start.x, end.x),
    bottom = maxOf(start.y, end.y)
)

private fun DrawScope.drawGateShape(
    component: Component,
    posX: Float,
    posY: Float,
    w: Float,
    h: Float,
    fillColor: Color,
    borderColor: Color,
    strokeWidth: Float,
    isShadow: Boolean,
    accentColor: Color,
) {
    val pad = 8.dp.toPx()
    val left = posX + pad
    val top = posY + pad
    val right = posX + w - pad
    val bottom = posY + h - pad
    val cx = posX + w / 2
    val cy = posY + h / 2
    val corner = CornerRadius(8.dp.toPx())

    fun drawFillAndStroke(path: Path) {
        drawPath(path, fillColor)
        if (!isShadow) drawPath(path, borderColor, style = Stroke(width = strokeWidth))
    }

    when (component.type) {
        GateType.INPUT, GateType.CLOCK,
        GateType.OUTPUT,
        GateType.SEVEN_SEGMENT,
        GateType.BUZZER -> {
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = corner
            )
            if (!isShadow) {
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    cornerRadius = corner,
                    style = Stroke(width = strokeWidth)
                )
            }
        }

        GateType.AND, GateType.NAND -> {
            val path = Path().apply {
                moveTo(left, top)
                lineTo(cx, top)
                arcTo(
                    rect = Rect(left, top, right, bottom),
                    startAngleDegrees = -90f,
                    sweepAngleDegrees = 180f,
                    forceMoveTo = false
                )
                lineTo(left, bottom)
                close()
            }
            drawFillAndStroke(path)

            if (!isShadow && component.type == GateType.NAND) {
                val bubbleCenter = Offset(right + 4.dp.toPx(), cy)
                drawCircle(fillColor, 4.dp.toPx(), bubbleCenter)
                drawCircle(borderColor, 4.dp.toPx(), bubbleCenter, style = Stroke(width = strokeWidth))
            }
        }

        GateType.OR, GateType.NOR, GateType.XOR, GateType.XNOR -> {
            val path = Path().apply {
                moveTo(left, top)
                quadraticTo(cx, top, right, cy)
                quadraticTo(cx, bottom, left, bottom)
                quadraticTo(left + 14.dp.toPx(), cy, left, top)
                close()
            }
            drawFillAndStroke(path)

            if (!isShadow) {
                if (component.type == GateType.XOR || component.type == GateType.XNOR) {
                    val extra = Path().apply {
                        moveTo(left - 4.dp.toPx(), top + 2.dp.toPx())
                        quadraticTo(left + 10.dp.toPx(), cy, left - 4.dp.toPx(), bottom - 2.dp.toPx())
                    }
                    drawPath(extra, borderColor, style = Stroke(width = strokeWidth))
                }
                if (component.type == GateType.NOR || component.type == GateType.XNOR) {
                    val bubbleCenter = Offset(right + 4.dp.toPx(), cy)
                    drawCircle(fillColor, 4.dp.toPx(), bubbleCenter)
                    drawCircle(borderColor, 4.dp.toPx(), bubbleCenter, style = Stroke(width = strokeWidth))
                }
            }
        }

        GateType.NOT -> {
            val path = Path().apply {
                moveTo(left, top)
                lineTo(right - 4.dp.toPx(), cy)
                lineTo(left, bottom)
                close()
            }
            drawFillAndStroke(path)
            if (!isShadow) {
                val bubbleCenter = Offset(right, cy)
                drawCircle(fillColor, 4.dp.toPx(), bubbleCenter)
                drawCircle(borderColor, 4.dp.toPx(), bubbleCenter, style = Stroke(width = strokeWidth))
            }
        }

        GateType.D_TRIGGER, GateType.SR_TRIGGER,
        GateType.JK_TRIGGER, GateType.T_TRIGGER -> {
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = corner
            )
            if (!isShadow) {
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    cornerRadius = corner,
                    style = Stroke(width = strokeWidth)
                )
                val symColor = borderColor.copy(alpha = 0.4f)
                val sx = left + 8.dp.toPx()
                val sy = top + 8.dp.toPx()
                val ss = 8.dp.toPx()
                when (component.type) {
                    GateType.D_TRIGGER -> {
                        drawLine(symColor, Offset(sx, sy), Offset(sx + ss, sy + ss / 2), strokeWidth = 1.2.dp.toPx())
                        drawLine(symColor, Offset(sx, sy + ss), Offset(sx + ss, sy + ss / 2), strokeWidth = 1.2.dp.toPx())
                    }
                    GateType.SR_TRIGGER -> {
                        drawLine(symColor, Offset(sx, sy + ss / 3), Offset(sx + ss, sy + ss / 3), strokeWidth = 1.2.dp.toPx())
                        drawLine(symColor, Offset(sx, sy + 2 * ss / 3), Offset(sx + ss, sy + 2 * ss / 3), strokeWidth = 1.2.dp.toPx())
                    }
                    GateType.JK_TRIGGER -> {
                        val gap = ss / 2.5f
                        drawLine(symColor, Offset(sx, sy), Offset(sx, sy + ss), strokeWidth = 1.2.dp.toPx())
                        drawLine(symColor, Offset(sx + gap, sy), Offset(sx + gap, sy + ss), strokeWidth = 1.2.dp.toPx())
                        drawLine(symColor, Offset(sx + 2 * gap, sy), Offset(sx + 2 * gap, sy + ss), strokeWidth = 1.2.dp.toPx())
                    }
                    GateType.T_TRIGGER -> {
                        drawLine(symColor, Offset(sx + ss / 2, sy), Offset(sx + ss / 2, sy + ss), strokeWidth = 1.2.dp.toPx())
                        drawLine(symColor, Offset(sx, sy), Offset(sx + ss, sy), strokeWidth = 1.2.dp.toPx())
                    }
                    else -> Unit
                }
            }
        }

        GateType.MUX -> {
            val path = Path().apply {
                moveTo(left, top)
                lineTo(right, top + 10.dp.toPx())
                lineTo(right, bottom - 10.dp.toPx())
                lineTo(left, bottom)
                close()
            }
            drawFillAndStroke(path)
        }

        GateType.HALF_ADDER, GateType.FULL_ADDER -> {
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = corner
            )
            if (!isShadow) {
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    cornerRadius = corner,
                    style = Stroke(width = strokeWidth)
                )
                val plusColor = borderColor.copy(alpha = 0.4f)
                val pcx = left + 10.dp.toPx()
                val pcy = top + 10.dp.toPx()
                val ps = 4.dp.toPx()
                drawLine(plusColor, Offset(pcx - ps, pcy), Offset(pcx + ps, pcy), strokeWidth = 1.5.dp.toPx())
                drawLine(plusColor, Offset(pcx, pcy - ps), Offset(pcx, pcy + ps), strokeWidth = 1.5.dp.toPx())
            }
        }

        GateType.CUSTOM -> {
            drawRoundRect(
                color = fillColor,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = corner
            )
            if (!isShadow) {
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    cornerRadius = corner,
                    style = Stroke(width = strokeWidth)
                )
                drawRoundRect(
                    color = borderColor.copy(alpha = 0.5f),
                    topLeft = Offset(left + 4.dp.toPx(), top + 4.dp.toPx()),
                    size = Size(right - left - 8.dp.toPx(), bottom - top - 8.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }
    }
}

private fun getPortOffset(comp: Component, isOutput: Boolean, index: Int, w: Float, h: Float): Offset {
    val cx = comp.x + w / 2
    val cy = comp.y + h / 2
    val halfW = w / 2
    val halfH = h / 2

    val dx = if (isOutput) halfW else -halfW
    val dy = if (isOutput) {
        if (comp.outputPortCount > 1) {
            val stepY = h / (comp.outputPortCount + 1)
            stepY * (index + 1) - halfH
        } else 0f
    } else {
        if (comp.inputPortCount > 1) {
            val stepY = h / (comp.inputPortCount + 1)
            stepY * (index + 1) - halfH
        } else 0f
    }

    return when (comp.rotation % 360) {
        90 -> Offset(cx - dy, cy + dx)
        180 -> Offset(cx - dx, cy - dy)
        270 -> Offset(cx + dy, cy - dx)
        else -> Offset(cx + dx, cy + dy)
    }
}

private fun DrawScope.drawWire(
    startX: Float, startY: Float, endX: Float, endY: Float, color: Color,
    widthDp: Float = 3.5f
) {
    val path = Path().apply {
        moveTo(startX, startY)
        val curveOffset = abs(endX - startX) * 0.5f
        cubicTo(startX + curveOffset, startY, endX - curveOffset, endY, endX, endY)
    }
    drawPath(path = path, color = color, style = Stroke(width = widthDp.dp.toPx()))
}

private fun distance(p1: Offset, p2: Offset): Float {
    return sqrt((p1.x - p2.x).pow(2) + (p1.y - p2.y).pow(2))
}

private fun Float.snapToGrid(gridSize: Float): Float {
    return (this / gridSize).roundToInt() * gridSize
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