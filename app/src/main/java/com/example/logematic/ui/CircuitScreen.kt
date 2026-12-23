package com.example.logematic.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Brightness7
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.logematic.core.diagnostics.CircuitDiagnostic
import com.example.logematic.core.diagnostics.CircuitDiagnostics
import com.example.logematic.core.diagnostics.DiagnosticSeverity
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.GateType
import com.example.logematic.core.simulation.TruthTableRow
import com.example.logematic.data.CircuitPresets
import com.example.logematic.data.CircuitSummary
import com.example.logematic.data.Lessons
import com.example.logematic.data.lessonSnapshot
import com.example.logematic.ui.canvas.CircuitCanvas
import com.example.logematic.ui.diagnostics.DiagnosticsDialog
import com.example.logematic.ui.lessons.LessonPanel
import com.example.logematic.ui.lessons.LessonResultsDialog
import com.example.logematic.ui.diagnostics.simulationDiagnosticMessage
import com.example.logematic.ui.state.CircuitUiState
import com.example.logematic.ui.state.CircuitViewModel
import com.example.logematic.ui.toolbar.ComponentPalette
import com.example.logematic.ui.timing.timingIntervals

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CircuitScreen(viewModel: CircuitViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if (state.openingLibrary || state.currentCircuitId == null) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (state.openingLibrary) {
                    LinearProgressIndicator()
                    Text("Открываем библиотеку схем", modifier = Modifier.padding(12.dp))
                } else {
                    Text(state.storageError.orEmpty(), textAlign = TextAlign.Center)
                    Button(onClick = viewModel::retryStorage) { Text("Повторить") }
                }
            }
        }
        return
    }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    LaunchedEffect(state.shareImageRequest) {
        val req = state.shareImageRequest ?: return@LaunchedEffect
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = req.mimeType
            putExtra(Intent.EXTRA_STREAM, req.uri)
            putExtra(Intent.EXTRA_SUBJECT, req.title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Поделиться схемой"))
        viewModel.consumeShareImageRequest()
    }

    CircuitScreenContent(
        state = state,
        clipboardManager = clipboardManager,
        onRetryStorage = viewModel::retryStorage,
        onToggleTheme = viewModel::toggleTheme,
        onToggleSimulation = viewModel::toggleSimulation,
        onStepSimulation = viewModel::stepSimulation,
        onToggleClock = viewModel::toggleClock,
        onRotateSelected = viewModel::rotateSelectedComponents,
        onGroupSelected = viewModel::groupSelectedComponents,
        onGenerateTruthTable = viewModel::generateTruthTable,
        onDismissTruthTable = viewModel::dismissTruthTable,
        onShowShareDialog = viewModel::showShareDialog,
        onDismissShareDialog = viewModel::dismissShareDialog,
        onGenerateExportText = viewModel::generateExportText,
        onImportCircuit = viewModel::importCircuitFromText,
        onPaletteItemClick = viewModel::onPaletteItemClick,
        onCanvasTap = viewModel::onCanvasTap,
        onComponentClick = viewModel::onComponentClick,
        onComponentDoubleTap = viewModel::onComponentDoubleTap,
        onComponentDrag = viewModel::onComponentDrag,
        onGroupDrag = viewModel::moveSelectedComponents,
        onBoxSelect = viewModel::setSelectedComponents,
        onOutputPortClick = viewModel::onOutputPortClick,
        onInputPortClick = viewModel::onInputPortClick,
        onComponentDelete = viewModel::onComponentDelete,
        onDeleteSelected = viewModel::deleteSelectedComponents,
        onClearCanvasClick = viewModel::onClearCanvasClick,
        onDismissClearConfirmation = viewModel::dismissClearConfirmation,
        onConfirmClearCanvas = viewModel::confirmClearCanvas,
        onDismissRenameDialog = viewModel::dismissRenameDialog,
        onConfirmRename = viewModel::confirmRename,
        onShowSnackbar = viewModel::showSnackbar,
        onConsumeSnackbar = viewModel::consumeSnackbar,
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onShowPresets = viewModel::showPresetsDialog,
        onDismissPresets = viewModel::dismissPresetsDialog,
        onLoadPreset = viewModel::loadPreset,
        onShowSchemes = viewModel::showSchemesDialog,
        onDismissSchemes = viewModel::dismissSchemesDialog,
        onSwitchScheme = viewModel::switchToCircuit,
        onShowNewScheme = viewModel::showNewSchemeDialog,
        onDismissNewScheme = viewModel::dismissNewSchemeDialog,
        onCreateNewScheme = viewModel::createNewScheme,
        onStartRenameScheme = viewModel::startRenameScheme,
        onDismissRenameScheme = viewModel::dismissRenameScheme,
        onConfirmRenameScheme = viewModel::confirmRenameScheme,
        onDuplicateScheme = viewModel::duplicateScheme,
        onStartDeleteScheme = viewModel::startDeleteScheme,
        onDismissDeleteScheme = viewModel::dismissDeleteScheme,
        onConfirmDeleteScheme = viewModel::confirmDeleteScheme,
        onExportPng = viewModel::exportPng,
        onShowLessons = viewModel::showLessonsDialog,
        onDismissLessons = viewModel::dismissLessonsDialog,
        onOpenLesson = viewModel::openLesson,
        onDismissActiveLesson = viewModel::dismissActiveLesson,
        onStartLessonPractice = viewModel::startLessonPractice,
        onLoadLessonExample = viewModel::loadLessonExample,
        onCheckLesson = viewModel::checkActiveLesson,
        onToggleLessonPanel = viewModel::toggleLessonPanelCollapsed,
        onCloseCustomBlock = viewModel::closeCustomBlock,
        onStartRenameCurrentBlock = viewModel::startRenameCurrentBlock,
        onStartRenameSelectedBlock = viewModel::startRenameSelectedBlock,
        onShowTiming = viewModel::showTimingDialog,
        onDismissTiming = viewModel::dismissTimingDialog,
        onClearTiming = viewModel::clearTimingHistory
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CircuitScreenContent(
    onRetryStorage: () -> Unit,
    state: CircuitUiState,
    clipboardManager: ClipboardManager,
    onToggleTheme: () -> Unit,
    onToggleSimulation: () -> Unit,
    onStepSimulation: () -> Unit,
    onToggleClock: () -> Unit,
    onRotateSelected: () -> Unit,
    onGroupSelected: () -> Unit,
    onGenerateTruthTable: () -> Unit,
    onDismissTruthTable: () -> Unit,
    onShowShareDialog: () -> Unit,
    onDismissShareDialog: () -> Unit,
    onGenerateExportText: () -> Unit,
    onImportCircuit: (String) -> Unit,
    onPaletteItemClick: (GateType) -> Unit,
    onCanvasTap: (Float, Float) -> Unit,
    onComponentClick: (String) -> Unit,
    onComponentDoubleTap: (String) -> Unit,
    onComponentDrag: (String, Float, Float) -> Unit,
    onGroupDrag: (Float, Float) -> Unit,
    onBoxSelect: (Set<String>) -> Unit,
    onOutputPortClick: (String, Int) -> Unit,
    onInputPortClick: (String, Int) -> Unit,
    onComponentDelete: (String) -> Unit,
    onDeleteSelected: () -> Unit,
    onClearCanvasClick: () -> Unit,
    onDismissClearConfirmation: () -> Unit,
    onConfirmClearCanvas: () -> Unit,
    onDismissRenameDialog: () -> Unit,
    onConfirmRename: (String) -> Unit,
    onShowSnackbar: (String) -> Unit,
    onConsumeSnackbar: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onShowPresets: () -> Unit,
    onDismissPresets: () -> Unit,
    onLoadPreset: (String) -> Unit,
    onShowSchemes: () -> Unit,
    onDismissSchemes: () -> Unit,
    onSwitchScheme: (String) -> Unit,
    onShowNewScheme: () -> Unit,
    onDismissNewScheme: () -> Unit,
    onCreateNewScheme: (String) -> Unit,
    onStartRenameScheme: (CircuitSummary) -> Unit,
    onDismissRenameScheme: () -> Unit,
    onConfirmRenameScheme: (String) -> Unit,
    onDuplicateScheme: (String) -> Unit,
    onStartDeleteScheme: (CircuitSummary) -> Unit,
    onDismissDeleteScheme: () -> Unit,
    onConfirmDeleteScheme: () -> Unit,
    onExportPng: () -> Unit,
    onShowLessons: () -> Unit,
    onDismissLessons: () -> Unit,
    onOpenLesson: (String) -> Unit,
    onDismissActiveLesson: () -> Unit,
    onStartLessonPractice: () -> Unit,
    onLoadLessonExample: () -> Unit,
    onCheckLesson: () -> Unit,
    onToggleLessonPanel: () -> Unit,
    onCloseCustomBlock: () -> Unit,
    onStartRenameCurrentBlock: () -> Unit,
    onStartRenameSelectedBlock: () -> Unit,
    onShowTiming: () -> Unit,
    onDismissTiming: () -> Unit,
    onClearTiming: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val topActionsScrollState = rememberScrollState()

    var showDiagnostics by remember(state.circuit.id) { mutableStateOf(false) }
    var requestedDiagnostic by remember(state.circuit.id) { mutableStateOf<CircuitDiagnostic?>(null) }
    var diagnosticFocusRequest by remember(state.circuit.id) { mutableStateOf(0) }

    // Успешный результат проверки не отображается после изменения структуры схемы.
    val visibleLessonResult = if (state.lessonCheckResult != null && state.lessonCheckedCircuit != null) {
        val snapshot = remember(state.circuit) { state.circuit.lessonSnapshot() }
        state.lessonCheckResult.takeIf { snapshot == state.lessonCheckedCircuit }
    } else null
    var showLessonResults by remember(state.activeLesson?.id, state.circuit.id) { mutableStateOf(false) }
    LaunchedEffect(state.lessonCheckResult) {
        showLessonResults = visibleLessonResult != null
    }
    LaunchedEffect(visibleLessonResult) {
        if (visibleLessonResult == null) showLessonResults = false
    }

    // Диагностика запускается только по запросу и не зависит от уровней сигналов и координат.
    // Автоматический такт и перемещение компонентов не вызывают повторную проверку графа.
    val diagnostics = if (showDiagnostics || requestedDiagnostic != null) {
        val topology = remember(state.circuit) {
            state.circuit.copy(components = state.circuit.components.map {
                it.copy(x = 0f, y = 0f, rotation = 0, inputState = false)
            })
        }
        remember(topology) { CircuitDiagnostics.analyze(topology) }
    } else emptyList()
    val focusedDiagnostic = requestedDiagnostic?.takeIf { it in diagnostics }
    LaunchedEffect(requestedDiagnostic, focusedDiagnostic) {
        if (requestedDiagnostic != null && focusedDiagnostic == null) requestedDiagnostic = null
    }

    val insideBlock = state.blockEditStack.isNotEmpty()

    if (insideBlock) {
        BackHandler(onBack = onCloseCustomBlock)
    }

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            onConsumeSnackbar()
        }
    }

    val statusColor: Color
    val statusText: String
    when {
        state.simulation?.converged == false -> {
            statusColor = MaterialTheme.colorScheme.error
            statusText = "Ошибка симуляции"
        }
        state.isClockRunning -> {
            statusColor = MaterialTheme.colorScheme.tertiary
            statusText = "Автотакт"
        }
        state.simulation != null -> {
            statusColor = MaterialTheme.colorScheme.secondary
            statusText = "Симуляция"
        }
        state.pendingWireStart != null -> {
            statusColor = MaterialTheme.colorScheme.tertiary
            statusText = "К входу"
        }
        state.selectedGateType != null -> {
            statusColor = MaterialTheme.colorScheme.primary
            statusText = "На холст"
        }
        state.selectedComponentIds.isNotEmpty() -> {
            statusColor = MaterialTheme.colorScheme.primary
            statusText = "Выбрано: ${state.selectedComponentIds.size}"
        }
        else -> {
            statusColor = MaterialTheme.colorScheme.outline
            statusText = "Готов"
        }
    }

    val editingBlockLabel = state.blockEditStack.lastOrNull()?.blockLabel
    val subtitle = when {
        editingBlockLabel != null -> "$statusText · блок: $editingBlockLabel"
        state.circuit.name.isNotBlank() -> "$statusText · ${state.circuit.name.trim()}"
        else -> statusText
    }

    val selectedSingle = state.selectedComponentIds.size == 1
    val selectedComp = if (selectedSingle)
        state.circuit.component(state.selectedComponentIds.first()) else null
    val canRenameBlock = !insideBlock && selectedComp?.type == GateType.CUSTOM

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Logematic",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "1.1",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    Row(
                        modifier = Modifier.horizontalScroll(topActionsScrollState),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onUndo, enabled = state.canUndo) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Отменить")
                        }
                        IconButton(onClick = onRedo, enabled = state.canRedo) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Повторить")
                        }

                        IconButton(onClick = onGenerateTruthTable) {
                            Icon(
                                Icons.Filled.TableChart,
                                contentDescription = "Таблица истинности",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }

                        IconButton(onClick = onShowTiming) {
                            Icon(
                                Icons.Filled.ShowChart,
                                contentDescription = "Временная диаграмма",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }

                        IconButton(onClick = { showDiagnostics = true }) {
                            Icon(Icons.Filled.FactCheck, contentDescription = "Диагностика схемы",
                                tint = MaterialTheme.colorScheme.secondary)
                        }

                        IconButton(
                            onClick = onGroupSelected,
                            enabled = state.selectedComponentIds.size > 1
                        ) {
                            Icon(
                                Icons.Filled.Widgets,
                                contentDescription = "Сгруппировать в блок",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }

                        IconButton(
                            onClick = onRotateSelected,
                            enabled = state.selectedComponentIds.isNotEmpty()
                        ) {
                            Icon(
                                Icons.Filled.RotateRight,
                                contentDescription = "Повернуть на 90°",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = onStepSimulation) {
                                    Icon(
                                        Icons.Filled.SkipNext,
                                        contentDescription = "Шаг",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = onToggleSimulation) {
                                    Icon(
                                        imageVector = if (state.isSimulating) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                        contentDescription = if (state.isSimulating) "Стоп" else "Пуск",
                                        tint = if (state.isSimulating)
                                            MaterialTheme.colorScheme.error
                                        else
                                            MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = onToggleClock) {
                                    Icon(
                                        Icons.Filled.Timer,
                                        contentDescription = "Часы",
                                        tint = if (state.isClockRunning)
                                            MaterialTheme.colorScheme.error
                                        else
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Меню")
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Обучение") },
                                    leadingIcon = { Icon(Icons.Filled.School, null) },
                                    enabled = !insideBlock,
                                    onClick = {
                                        menuExpanded = false
                                        onShowLessons()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Мои схемы") },
                                    leadingIcon = { Icon(Icons.Filled.FolderOpen, null) },
                                    enabled = !insideBlock,
                                    onClick = {
                                        menuExpanded = false
                                        onShowSchemes()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Примеры схем") },
                                    leadingIcon = { Icon(Icons.Filled.LibraryBooks, null) },
                                    enabled = !insideBlock,
                                    onClick = {
                                        menuExpanded = false
                                        onShowPresets()
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Переименовать блок") },
                                    leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                    enabled = canRenameBlock,
                                    onClick = {
                                        menuExpanded = false
                                        onStartRenameSelectedBlock()
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Поделиться кодом") },
                                    leadingIcon = { Icon(Icons.Filled.Share, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onShowShareDialog()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Экспорт в PNG") },
                                    leadingIcon = { Icon(Icons.Filled.Image, null) },
                                    onClick = {
                                        menuExpanded = false
                                        onExportPng()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (state.isDarkTheme) "Светлая тема" else "Тёмная тема") },
                                    leadingIcon = {
                                        Icon(
                                            if (state.isDarkTheme) Icons.Filled.Brightness7 else Icons.Filled.Brightness4,
                                            null
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onToggleTheme()
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (state.selectedComponentIds.isNotEmpty()) "Удалить выделенное"
                                            else "Очистить холст",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Delete,
                                            null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        if (state.selectedComponentIds.isNotEmpty()) onDeleteSelected()
                                        else onClearCanvasClick()
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (state.simulation?.converged == false) {
                val message = simulationDiagnosticMessage(state.simulation?.issue)
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            state.storageError?.let { message ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f).padding(12.dp)
                        )
                        TextButton(onClick = onRetryStorage) { Text("Повторить") }
                    }
                }
            }
            if (insideBlock) {
                val ctx = state.blockEditStack.last()
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onCloseCustomBlock,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Назад",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Редактирование блока: ${ctx.blockLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onStartRenameCurrentBlock,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "Переименовать блок",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ComponentPalette(
                    gates = state.palette,
                    selectedGate = state.selectedGateType,
                    onGateClick = onPaletteItemClick,
                    modifier = Modifier
                        .width(124.dp)
                        .fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    CircuitCanvas(
                        circuit = state.circuit,
                        simulation = state.simulation,
                        pendingWireStart = state.pendingWireStart,
                        selectedComponentIds = state.selectedComponentIds,
                        onCanvasTap = onCanvasTap,
                        onComponentClick = onComponentClick,
                        onComponentDoubleTap = onComponentDoubleTap,
                        onComponentDrag = onComponentDrag,
                        onGroupDrag = onGroupDrag,
                        onBoxSelect = onBoxSelect,
                        onOutputPortClick = onOutputPortClick,
                        onInputPortClick = onInputPortClick,
                        onComponentDelete = onComponentDelete,
                        diagnosticComponentIds = focusedDiagnostic?.componentIds.orEmpty(),
                        diagnosticWireIds = focusedDiagnostic?.wireIds.orEmpty(),
                        diagnosticIsError = focusedDiagnostic?.severity == DiagnosticSeverity.ERROR,
                        diagnosticFocusRequest = diagnosticFocusRequest,
                        onClearDiagnosticFocus = { requestedDiagnostic = null }
                    )

                    if (state.circuit.components.isEmpty() && state.activeLesson == null) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TouchApp,
                                contentDescription = null,
                                modifier = Modifier.size(56.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Холст пуст",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Выберите компонент в палитре слева\nили откройте меню → «Обучение»",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    state.activeLesson?.let { lesson ->
                        LessonPanel(
                            lesson = lesson,
                            circuitId = state.circuit.id,
                            completedIds = state.completedLessonIds,
                            result = visibleLessonResult,
                            checking = state.lessonCheckInProgress,
                            collapsed = state.isLessonPanelCollapsed,
                            onOpenLesson = onOpenLesson,
                            onTogglePanel = onToggleLessonPanel,
                            onDismiss = onDismissActiveLesson,
                            onPractice = onStartLessonPractice,
                            onExample = onLoadLessonExample,
                            onCheck = onCheckLesson,
                            onDetails = { showLessonResults = true },
                            modifier = Modifier.align(Alignment.TopEnd)
                                .padding(8.dp).padding(bottom = 56.dp)
                                .widthIn(max = 340.dp).fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (showLessonResults && visibleLessonResult != null && state.activeLesson != null) {
            val nextLesson = Lessons.all.dropWhile { it.id != state.activeLesson.id }.drop(1).firstOrNull()
            LessonResultsDialog(
                lessonTitle = state.activeLesson.title,
                result = visibleLessonResult,
                onDismiss = { showLessonResults = false },
                onNext = nextLesson?.let { next ->
                    { showLessonResults = false; onOpenLesson(next.id) }
                }
            )
        }

        if (state.showLessonsDialog) {
            AlertDialog(
                onDismissRequest = onDismissLessons,
                title = { Text("Обучение") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        val completed = Lessons.all.count { it.id in state.completedLessonIds }
                        Text("Пройдено $completed из ${Lessons.all.size}",
                            style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { completed.toFloat() / Lessons.all.size },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Lessons.all.forEach { lesson ->
                            val completed = lesson.id in state.completedLessonIds
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (completed)
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                else
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable { onOpenLesson(lesson.id) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = lesson.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(lesson.difficulty.label,
                                            color = MaterialTheme.colorScheme.secondary,
                                            style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            text = lesson.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (completed) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = "Пройдено",
                                            tint = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismissLessons) { Text("Закрыть") }
                }
            )
        }

        if (state.showSchemesDialog) {
            AlertDialog(
                onDismissRequest = onDismissSchemes,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Мои схемы", modifier = Modifier.weight(1f))
                        TextButton(onClick = onShowNewScheme) { Text("+ Новая") }
                    }
                },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (state.circuits.isEmpty()) {
                            Text("Пока нет ни одной схемы.")
                        } else {
                            state.circuits.forEach { summary ->
                                val isCurrent = summary.id == state.currentCircuitId
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isCurrent)
                                        MaterialTheme.colorScheme.primaryContainer
                                    else
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clickable { onSwitchScheme(summary.id) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = summary.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${summary.componentCount} компон." +
                                                        if (isCurrent) " · текущая" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onStartRenameScheme(summary) }) {
                                            Icon(Icons.Filled.Edit, "Переименовать", modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = { onDuplicateScheme(summary.id) }) {
                                            Icon(Icons.Filled.ContentCopy, "Дублировать", modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = { onStartDeleteScheme(summary) }) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                "Удалить",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismissSchemes) { Text("Закрыть") }
                }
            )
        }

        if (state.showNewSchemeDialog) {
            var nameValue by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = onDismissNewScheme,
                title = { Text("Новая схема") },
                text = {
                    OutlinedTextField(
                        value = nameValue,
                        onValueChange = { nameValue = it },
                        label = { Text("Название") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(onClick = { onCreateNewScheme(nameValue) }) { Text("Создать") }
                },
                dismissButton = {
                    TextButton(onClick = onDismissNewScheme) { Text("Отмена") }
                }
            )
        }

        if (state.schemeToRename != null) {
            var nameValue by remember(state.schemeToRename.id) { mutableStateOf(state.schemeToRename.name) }
            AlertDialog(
                onDismissRequest = onDismissRenameScheme,
                title = { Text("Переименовать схему") },
                text = {
                    OutlinedTextField(
                        value = nameValue,
                        onValueChange = { nameValue = it },
                        label = { Text("Название") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(onClick = { onConfirmRenameScheme(nameValue) }) { Text("Сохранить") }
                },
                dismissButton = {
                    TextButton(onClick = onDismissRenameScheme) { Text("Отмена") }
                }
            )
        }

        if (state.schemeToDelete != null) {
            AlertDialog(
                onDismissRequest = onDismissDeleteScheme,
                title = { Text("Удалить схему?") },
                text = { Text("Удалить «${state.schemeToDelete.name}»? Это действие нельзя отменить.") },
                confirmButton = {
                    TextButton(onClick = onConfirmDeleteScheme) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismissDeleteScheme) { Text("Отмена") }
                }
            )
        }

        if (state.showPresetsDialog) {
            AlertDialog(
                onDismissRequest = onDismissPresets,
                title = { Text("Примеры схем") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        CircuitPresets.all.forEach { preset ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable { onLoadPreset(preset.id) }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = preset.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = onDismissPresets) { Text("Закрыть") } }
            )
        }

        if (state.showShareDialog) {
            var textValue by remember { mutableStateOf(state.shareText) }

            Dialog(
                onDismissRequest = onDismissShareDialog,
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .wrapContentHeight()
                        .padding(8.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Обмен схемой", style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("1. Нажмите «Экспорт», чтобы получить код.", style = MaterialTheme.typography.bodySmall)
                        Text("2. Или вставьте код друга и нажмите «Импорт».", style = MaterialTheme.typography.bodySmall)
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = textValue,
                            onValueChange = { textValue = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 80.dp, max = 100.dp),
                            textStyle = MaterialTheme.typography.bodySmall,
                            placeholder = { Text("Код схемы (JSON)") }
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    onGenerateExportText()
                                    textValue = state.shareText
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Экспорт", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                            Button(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(textValue))
                                    onShowSnackbar("Скопировано в буфер")
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Копия", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                            Button(
                                onClick = {
                                    val pasted = clipboardManager.getText()?.text ?: ""
                                    textValue = pasted
                                    onShowSnackbar("Вставлено из буфера")
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Вставить", maxLines = 1, style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onDismissShareDialog) { Text("Отмена") }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(onClick = {
                                onImportCircuit(textValue)
                                onDismissShareDialog()
                            }) { Text("Импортировать") }
                        }
                    }
                }
            }
        }

        if (state.truthTable != null) {
            AlertDialog(
                onDismissRequest = onDismissTruthTable,
                title = { Text("Таблица истинности") },
                text = {
                    if (state.truthTable!!.isEmpty()) {
                        Text("Схема должна иметь от 1 до 6 входов и хотя бы один выход.")
                    } else {
                        val inputNames = state.truthTable!!.first().inputs.keys.map { id: String ->
                            state.circuit.component(id)?.label ?: "In"
                        }
                        val outputNames = state.truthTable!!.first().outputs.keys.map { id: String ->
                            state.circuit.component(id)?.label ?: "Out"
                        }

                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                inputNames.forEach { name: String ->
                                    Text(name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                }
                                outputNames.forEach { name: String ->
                                    Text(
                                        name,
                                        modifier = Modifier.weight(1f),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            HorizontalDivider()

                            state.truthTable!!.forEach { row: TruthTableRow ->
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                    row.inputs.values.forEach { isHigh: Boolean ->
                                        Text(text = if (isHigh) "1" else "0", modifier = Modifier.weight(1f))
                                    }
                                    row.outputs.values.forEach { isHigh: Boolean ->
                                        Text(
                                            text = if (isHigh) "1" else "0",
                                            modifier = Modifier.weight(1f),
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = onDismissTruthTable) { Text("Закрыть") } }
            )
        }

        if (showDiagnostics) {
            DiagnosticsDialog(
                issues = diagnostics,
                simulation = state.simulation,
                onFocus = { issue ->
                    requestedDiagnostic = issue
                    diagnosticFocusRequest++
                    showDiagnostics = false
                },
                onDismiss = { showDiagnostics = false }
            )
        }

        if (state.showTimingDialog) {
            TimingDialog(
                state = state,
                onDismiss = onDismissTiming,
                onClear = onClearTiming
            )
        }

        if (state.showClearConfirmation) {
            AlertDialog(
                onDismissRequest = onDismissClearConfirmation,
                title = { Text("Очистить холст?") },
                text = { Text("Вы уверены, что хотите удалить все компоненты и провода текущей схемы?") },
                confirmButton = {
                    TextButton(onClick = onConfirmClearCanvas) {
                        Text("Очистить", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { TextButton(onClick = onDismissClearConfirmation) { Text("Отмена") } }
            )
        }

        if (state.componentToRename != null) {
            val componentToRename = state.componentToRename
            var textValue by remember(componentToRename.id) { mutableStateOf(componentToRename.label) }
            AlertDialog(
                onDismissRequest = onDismissRenameDialog,
                title = {
                    Text(
                        if (componentToRename.type == GateType.CUSTOM) "Переименовать блок"
                        else "Переименовать"
                    )
                },
                text = {
                    OutlinedTextField(
                        value = textValue,
                        onValueChange = { textValue = it },
                        label = { Text("Название") },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(onClick = { onConfirmRename(textValue) }) { Text("Сохранить") }
                },
                dismissButton = {
                    TextButton(onClick = onDismissRenameDialog) { Text("Отмена") }
                }
            )
        }
    }
}

@Composable
private fun TimingDialog(
    state: CircuitUiState,
    onDismiss: () -> Unit,
    onClear: () -> Unit
) {
    val observedComponents = state.circuit.components.filter { comp ->
        when (comp.type) {
            GateType.INPUT, GateType.CLOCK, GateType.OUTPUT,
            GateType.D_TRIGGER, GateType.SR_TRIGGER,
            GateType.JK_TRIGGER, GateType.T_TRIGGER -> true
            else -> false
        }
    }

    val history = state.timingHistory

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Временная диаграмма",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onClear) { Text("Очистить") }
                    TextButton(onClick = onDismiss) { Text("Закрыть") }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (history.isEmpty() || observedComponents.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (observedComponents.isEmpty())
                                "Нет наблюдаемых компонентов.\nДобавьте Вход, Выход или триггер."
                            else
                                "Запустите симуляцию (Пуск) и нажимайте Шаг или Часы,\nчтобы записать сигналы.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    val scrollState = rememberScrollState()
                    val verticalScrollState = rememberScrollState()
                    val signalColor = MaterialTheme.colorScheme.primary
                    val gridColor = MaterialTheme.colorScheme.outlineVariant
                    val unknownColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    val rowHeight = 38.dp
                    val cellWidth = with(LocalDensity.current) { 28.dp.roundToPx().toDp() }
                    val plotWidth = cellWidth * history.size

                    Text(
                        "1 — высокий уровень, 0 — низкий, пунктир — нет достоверных данных. Ось X — шаг записи.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxSize().verticalScroll(verticalScrollState)
                    ) {
                        // Подписи и сигналы прокручиваются по вертикали вместе.
                        Column(modifier = Modifier.width(110.dp)) {
                            Box(
                                modifier = Modifier.height(20.dp).fillMaxWidth(),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text("Шаг", style = MaterialTheme.typography.labelSmall)
                            }
                            observedComponents.forEach { comp ->
                                Row(
                                    modifier = Modifier
                                        .height(rowHeight)
                                        .fillMaxWidth()
                                        .padding(end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = comp.label.ifEmpty { comp.type.label },
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = typeShort(comp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Column(
                                        modifier = Modifier.padding(start = 4.dp).height(rowHeight),
                                        verticalArrangement = Arrangement.SpaceEvenly
                                    ) {
                                        Text("1", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp)
                                        Text("0", style = MaterialTheme.typography.labelSmall, fontSize = 9.sp)
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f).horizontalScroll(scrollState)
                        ) {
                            Row(modifier = Modifier.height(20.dp).width(plotWidth)) {
                                history.forEachIndexed { index, snap ->
                                    Box(
                                        modifier = Modifier.width(cellWidth),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (snap.stepIndex % 5 == 0 || index == 0) {
                                            Text(
                                                text = snap.stepIndex.toString(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            observedComponents.forEach { comp ->
                                val intervals = timingIntervals(history.map { it.values[comp.id] })
                                Canvas(
                                    modifier = Modifier.width(plotWidth).height(rowHeight)
                                ) {
                                    val cellW = size.width / intervals.size
                                    val rowH = size.height
                                    val highY = rowH * 0.25f
                                    val lowY = rowH * 0.75f
                                    fun y(value: Boolean) = if (value) highY else lowY

                                    for (levelY in listOf(highY, lowY)) {
                                        drawLine(gridColor, Offset(0f, levelY), Offset(size.width, levelY), 1f)
                                    }
                                    for (i in 0..intervals.size) {
                                        val x = i * cellW
                                        val major = i < history.size && history[i].stepIndex % 5 == 0
                                        drawLine(
                                            gridColor.copy(alpha = if (major) 0.9f else 0.45f),
                                            Offset(x, 0f), Offset(x, rowH),
                                            if (major) 1.5f else 1f
                                        )
                                    }
                                    val stroke = 2.dp.toPx()
                                    intervals.forEachIndexed { index, interval ->
                                        val x = index * cellW
                                        val level = interval.level
                                        if (level != null) {
                                            drawLine(
                                                signalColor, Offset(x, y(level)),
                                                Offset(x + cellW, y(level)), stroke
                                            )
                                            interval.transitionFrom?.let { previous ->
                                                drawLine(signalColor, Offset(x, y(previous)), Offset(x, y(level)), stroke)
                                            }
                                        } else {
                                            // Отсутствующая запись не должна отображаться как нулевой сигнал или переход.
                                            val middle = rowH / 2f
                                            drawLine(unknownColor, Offset(x + cellW * 0.15f, middle), Offset(x + cellW * 0.4f, middle), stroke)
                                            drawLine(unknownColor, Offset(x + cellW * 0.6f, middle), Offset(x + cellW * 0.85f, middle), stroke)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun typeShort(comp: Component): String = when (comp.type) {
    GateType.INPUT -> "IN"
    GateType.CLOCK -> "CLK"
    GateType.OUTPUT -> "OUT"
    GateType.D_TRIGGER -> "D"
    GateType.SR_TRIGGER -> "SR"
    GateType.JK_TRIGGER -> "JK"
    GateType.T_TRIGGER -> "T"
    else -> ""
}