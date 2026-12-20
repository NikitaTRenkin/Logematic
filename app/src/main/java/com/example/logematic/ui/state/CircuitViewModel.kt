package com.example.logematic.ui.state

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.CustomGateDef
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire
import com.example.logematic.core.simulation.SimulationResult
import com.example.logematic.core.simulation.SequentialEngine
import com.example.logematic.core.simulation.Simulator
import com.example.logematic.core.simulation.TruthTableResult
import com.example.logematic.core.simulation.TruthTableGenerator
import com.example.logematic.data.CircuitJson
import com.example.logematic.data.CircuitLibrary
import com.example.logematic.data.CircuitPresets
import com.example.logematic.data.CircuitRenderer
import com.example.logematic.data.CircuitRepository
import com.example.logematic.data.CircuitSummary
import com.example.logematic.data.LessonCheckResult
import com.example.logematic.data.LessonProgressStore
import com.example.logematic.data.lessonSnapshot
import com.example.logematic.data.Lessons
import com.example.logematic.data.StoredCircuit
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

class CircuitViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = CircuitRepository(application)
    private val lessonProgress = LessonProgressStore(application)
    private var lessonCheckJob: Job? = null
    private val simulator = Simulator()
    private val sequentialEngine = SequentialEngine(simulator)
    private var clockJob: Job? = null
    private var evaluatedCircuit: Circuit? = null
    private var evaluatedResult: SimulationResult? = null

    // Проверка выполняется по ссылке на состояние схемы, чтобы не использовать устаревшие результаты.
    private fun evaluateCircuit(circuit: Circuit): SimulationResult {
        if (evaluatedCircuit === circuit) evaluatedResult?.let { return it }
        return simulator.evaluate(circuit).also {
            evaluatedCircuit = circuit
            evaluatedResult = it
        }
    }


    private var library: CircuitLibrary = CircuitLibrary("", emptyList())

    private val history = mutableListOf<Circuit>()
    private var historyIndex = -1
    private val maxHistory = 50

    private val _uiState = MutableStateFlow(CircuitUiState())
    val uiState: StateFlow<CircuitUiState> = _uiState.asStateFlow()

    init {
        val loaded = repository.loadLibrary()
        val completedLessons = lessonProgress.load()
        if (loaded != null && loaded.circuits.isNotEmpty()) {
            library = loaded
            val current = library.circuits
                .firstOrNull { it.circuit.id == library.currentCircuitId }?.circuit
                ?: library.circuits.first().circuit
            resetHistoryInternal(current)
            _uiState.value = CircuitUiState(
                palette = repository.availableGates(),
                completedLessonIds = completedLessons,
                storageError = repository.storageError,
                circuit = current,
                currentCircuitId = current.id,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue()
            )
        } else {
            val initial = defaultCircuit()
            library = CircuitLibrary(
                currentCircuitId = initial.id,
                circuits = listOf(StoredCircuit(initial, System.currentTimeMillis()))
            )
            persistLibrary()
            resetHistoryInternal(initial)
            _uiState.value = CircuitUiState(
                palette = repository.availableGates(),
                completedLessonIds = completedLessons,
                storageError = repository.storageError,
                circuit = initial,
                currentCircuitId = initial.id,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue()
            )
        }
    }

    private fun defaultCircuit(): Circuit = Circuit(
        name = "Пример",
        components = listOf(
            Component(id = "in1", type = GateType.INPUT, x = 120f, y = 120f, label = "A"),
            Component(id = "in2", type = GateType.INPUT, x = 120f, y = 312f, label = "B"),
            Component(id = "and1", type = GateType.AND, x = 408f, y = 216f, label = "AND"),
            Component(id = "out1", type = GateType.OUTPUT, x = 696f, y = 216f, label = "Q")
        )
    )

    private fun buildSummaries(): List<CircuitSummary> =
        library.circuits
            .sortedByDescending { it.updatedAt }
            .map {
                CircuitSummary(
                    id = it.circuit.id,
                    name = it.circuit.name.ifEmpty { "Без названия" },
                    componentCount = it.circuit.components.size,
                    updatedAt = it.updatedAt
                )
            }

    private fun persistLibrary() {
        repository.saveLibrary(library)
        _uiState.update { it.copy(storageError = repository.storageError) }
    }

    private fun saveCircuitToLibrary(circuit: Circuit) {
        val now = System.currentTimeMillis()
        library = library.copy(
            circuits = library.circuits.map { stored ->
                if (stored.circuit.id == circuit.id) StoredCircuit(circuit, now) else stored
            }
        )
        persistLibrary()
    }

    private fun resetHistoryInternal(circuit: Circuit) {
        history.clear()
        history.add(circuit)
        historyIndex = 0
    }

    private fun pushHistoryInternal(circuit: Circuit) {
        while (history.size > historyIndex + 1) {
            history.removeAt(history.lastIndex)
        }
        history.add(circuit)
        if (history.size > maxHistory) {
            history.removeAt(0)
        }
        historyIndex = history.lastIndex
    }

    private fun canUndoValue(): Boolean = historyIndex > 0
    private fun canRedoValue(): Boolean = historyIndex in 0 until history.lastIndex

    private fun applyCircuitChange(circuit: Circuit) {
        if (_uiState.value.blockEditStack.isEmpty()) {
            saveCircuitToLibrary(circuit)
        } else {
            propagateInternalToParent(circuit)
        }
        pushHistoryInternal(circuit)
    }

    private fun propagateInternalToParent(internalCircuit: Circuit) {
        val ctx = _uiState.value.blockEditStack.lastOrNull() ?: return
        val parentStored = library.circuits.firstOrNull { it.circuit.id == ctx.parentCircuitId } ?: return
        val parentCircuit = parentStored.circuit

        val newInnerInputs = internalCircuit.components.filter { it.type == GateType.INPUT }
        val newInnerOutputs = internalCircuit.components.filter { it.type == GateType.OUTPUT }

        val newComponents = parentCircuit.components.map { comp ->
            if (comp.id == ctx.blockId && comp.type == GateType.CUSTOM) {
                comp.copy(
                    dynamicInputCount = newInnerInputs.size,
                    dynamicOutputCount = newInnerOutputs.size
                )
            } else comp
        }

        val blockComp = newComponents.firstOrNull { it.id == ctx.blockId } ?: return
        val gateKey = blockComp.customGateId ?: return
        val def = parentCircuit.customGates[gateKey] ?: return

        val newGates = parentCircuit.customGates.toMutableMap()
        newGates[gateKey] = def.copy(
            inputIds = newInnerInputs.map { it.id },
            outputIds = newInnerOutputs.map { it.id },
            internalCircuit = internalCircuit
        )

        val newInputCount = newInnerInputs.size
        val newOutputCount = newInnerOutputs.size
        val newWires = parentCircuit.wires.filterNot { wire ->
            (wire.fromComponentId == ctx.blockId && wire.fromOutputIndex >= newOutputCount) ||
                    (wire.toComponentId == ctx.blockId && wire.toInputIndex >= newInputCount)
        }

        val newParent = parentCircuit.copy(
            components = newComponents,
            wires = newWires,
            customGates = newGates
        )
        saveCircuitToLibrary(newParent)
    }

    private fun addAndSelectNewCircuit(newCircuit: Circuit) {
        cancelLessonCheck()
        clockJob?.cancel()
        clockJob = null
        val now = System.currentTimeMillis()
        library = library.copy(
            currentCircuitId = newCircuit.id,
            circuits = library.circuits + StoredCircuit(newCircuit, now)
        )
        persistLibrary()
        resetHistoryInternal(newCircuit)
        _uiState.update {
            it.copy(
                circuit = newCircuit,
                currentCircuitId = newCircuit.id,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue(),
                simulation = null,
                isSimulating = false,
                isClockRunning = false,
                selectedComponentIds = emptySet(),
                pendingWireStart = null,
                selectedGateType = null,
                blockEditStack = emptyList(),
                timingHistory = emptyList(),
                lessonCheckResult = null,
                lessonCheckedCircuit = null,
                lessonCheckInProgress = false
            )
        }
    }

    // Временная диаграмма

    private fun appendTimingHistory(
        history: List<TimingSnapshot>,
        circuit: Circuit,
        result: SimulationResult?,
        isSimulating: Boolean
    ): List<TimingSnapshot> {
        if (!isSimulating || result == null) return history
        val stepIndex = (history.lastOrNull()?.stepIndex ?: -1) + 1
        val values = mutableMapOf<String, Boolean>()
        circuit.components.forEach { comp ->
            when (comp.type) {
                GateType.INPUT, GateType.CLOCK -> values[comp.id] = comp.inputState
                GateType.OUTPUT,
                GateType.D_TRIGGER, GateType.SR_TRIGGER,
                GateType.JK_TRIGGER, GateType.T_TRIGGER ->
                    result.valueOf(comp.id)?.takeIf { result.converged }?.let { values[comp.id] = it }
                else -> {}
            }
        }
        val snapshot = TimingSnapshot(stepIndex, values)
        val newList = history + snapshot
        return if (newList.size > 60) newList.drop(newList.size - 60) else newList
    }

    fun showTimingDialog() { _uiState.update { it.copy(showTimingDialog = true) } }
    fun dismissTimingDialog() { _uiState.update { it.copy(showTimingDialog = false) } }
    fun clearTimingHistory() { _uiState.update { it.copy(timingHistory = emptyList()) } }

    // Отмена и повтор действий

    fun undo() {
        if (historyIndex <= 0) return
        historyIndex--
        val circuit = history[historyIndex]
        if (_uiState.value.blockEditStack.isEmpty()) {
            saveCircuitToLibrary(circuit)
        } else {
            propagateInternalToParent(circuit)
        }
        val state = _uiState.value
        val newSim = if (state.isSimulating) evaluateCircuit(circuit) else state.simulation
        _uiState.update {
            it.copy(
                circuit = circuit,
                simulation = newSim,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue(),
                selectedComponentIds = emptySet(),
                pendingWireStart = null,
                snackbarMessage = "Отменено"
            )
        }
    }

    fun redo() {
        if (historyIndex >= history.lastIndex) return
        historyIndex++
        val circuit = history[historyIndex]
        if (_uiState.value.blockEditStack.isEmpty()) {
            saveCircuitToLibrary(circuit)
        } else {
            propagateInternalToParent(circuit)
        }
        val state = _uiState.value
        val newSim = if (state.isSimulating) evaluateCircuit(circuit) else state.simulation
        _uiState.update {
            it.copy(
                circuit = circuit,
                simulation = newSim,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue(),
                selectedComponentIds = emptySet(),
                pendingWireStart = null,
                snackbarMessage = "Повторено"
            )
        }
    }

    // Редактирование пользовательских блоков

    fun openCustomBlock(blockId: String) {
        val state = _uiState.value
        if (state.blockEditStack.isNotEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Вложенные блоки пока нельзя редактировать") }
            return
        }
        val comp = state.circuit.component(blockId) ?: return
        if (comp.type != GateType.CUSTOM) return
        val def = comp.customGateId?.let { state.circuit.customGates[it] } ?: return

        cancelLessonCheck()
        clockJob?.cancel()
        clockJob = null

        val blockLabel = comp.label.ifEmpty { "Блок" }

        val ctx = BlockEditContext(
            blockId = blockId,
            blockLabel = blockLabel,
            parentCircuitId = state.circuit.id,
            parentHistory = history.toList(),
            parentHistoryIndex = historyIndex
        )

        val rawInternal = def.internalCircuit
        val internal = if (rawInternal.name.isBlank() || rawInternal.name == "Untitled") {
            rawInternal.copy(name = blockLabel)
        } else {
            rawInternal
        }

        resetHistoryInternal(internal)

        _uiState.update {
            it.copy(
                circuit = internal,
                blockEditStack = it.blockEditStack + ctx,
                canUndo = canUndoValue(),
                canRedo = canRedoValue(),
                simulation = null,
                isSimulating = false,
                isClockRunning = false,
                selectedComponentIds = emptySet(),
                pendingWireStart = null,
                selectedGateType = null,
                componentToRename = null,
                activeLesson = null,
                lessonCheckResult = null,
                lessonCheckedCircuit = null,
                lessonCheckInProgress = false,
                isLessonPanelCollapsed = false,
                timingHistory = emptyList()
            )
        }
    }

    fun closeCustomBlock() {
        val state = _uiState.value
        val ctx = state.blockEditStack.lastOrNull() ?: return
        clockJob?.cancel()
        clockJob = null
        val parentStored = library.circuits.firstOrNull { it.circuit.id == ctx.parentCircuitId }
        val parentCircuit = parentStored?.circuit ?: return

        history.clear()
        history.addAll(ctx.parentHistory)
        historyIndex = ctx.parentHistoryIndex

        if (history.getOrNull(history.lastIndex) != parentCircuit) {
            pushHistoryInternal(parentCircuit)
        }
        saveCircuitToLibrary(parentCircuit)

        val newCanUndo = historyIndex > 0
        val newCanRedo = historyIndex in 0 until history.lastIndex

        _uiState.update {
            it.copy(
                circuit = parentCircuit,
                blockEditStack = it.blockEditStack.dropLast(1),
                canUndo = newCanUndo,
                canRedo = newCanRedo,
                simulation = null,
                isSimulating = false,
                isClockRunning = false,
                selectedComponentIds = emptySet(),
                pendingWireStart = null,
                selectedGateType = null,
                componentToRename = null,
                timingHistory = emptyList()
            )
        }
    }

    // Переименование блока

    fun startRenameCurrentBlock() {
        val state = _uiState.value
        val ctx = state.blockEditStack.lastOrNull() ?: return
        val parentStored = library.circuits.firstOrNull { it.circuit.id == ctx.parentCircuitId } ?: return
        val blockComp = parentStored.circuit.component(ctx.blockId) ?: return
        _uiState.update { it.copy(componentToRename = blockComp) }
    }

    fun startRenameSelectedBlock() {
        val state = _uiState.value
        if (state.selectedComponentIds.size != 1) return
        val comp = state.circuit.component(state.selectedComponentIds.first()) ?: return
        if (comp.type != GateType.CUSTOM) return
        _uiState.update { it.copy(componentToRename = comp) }
    }

    private fun renameBlock(blockId: String, newLabel: String) {
        val state = _uiState.value
        val ctx = state.blockEditStack.lastOrNull()
        val parentId = ctx?.parentCircuitId ?: state.circuit.id
        val parentStored = library.circuits.firstOrNull { it.circuit.id == parentId } ?: return
        val parentCircuit = parentStored.circuit
        val blockComp = parentCircuit.component(blockId) ?: return
        val gateKey = blockComp.customGateId ?: return
        val def = parentCircuit.customGates[gateKey] ?: return

        val finalLabel = newLabel.trim().ifEmpty { "Block" }
        val updatedInner = def.internalCircuit.copy(name = finalLabel)

        val newParent = parentCircuit.copy(
            components = parentCircuit.components.map { c ->
                if (c.id == blockId) c.copy(label = finalLabel) else c
            },
            customGates = parentCircuit.customGates + (gateKey to def.copy(
                name = finalLabel,
                internalCircuit = updatedInner
            ))
        )

        if (ctx != null) {
            saveCircuitToLibrary(newParent)
            val updatedStack = state.blockEditStack.mapIndexed { index, c ->
                if (index == state.blockEditStack.lastIndex) c.copy(blockLabel = finalLabel) else c
            }
            applyCircuitChange(updatedInner)
            _uiState.update {
                it.copy(
                    circuit = updatedInner,
                    blockEditStack = updatedStack,
                    componentToRename = null,
                    circuits = buildSummaries(),
                    canUndo = canUndoValue(),
                    canRedo = canRedoValue(),
                    snackbarMessage = "Блок переименован"
                )
            }
        } else {
            applyCircuitChange(newParent)
            _uiState.update {
                it.copy(
                    circuit = newParent,
                    componentToRename = null,
                    circuits = buildSummaries(),
                    canUndo = canUndoValue(),
                    canRedo = canRedoValue(),
                    snackbarMessage = "Блок переименован"
                )
            }
        }
    }

    // Обучение

    fun showLessonsDialog() { _uiState.update { it.copy(showLessonsDialog = true) } }
    fun dismissLessonsDialog() { _uiState.update { it.copy(showLessonsDialog = false) } }

    private fun cancelLessonCheck() {
        lessonCheckJob?.cancel()
        lessonCheckJob = null
    }

    fun openLesson(lessonId: String) {
        val lesson = Lessons.byId(lessonId) ?: return
        cancelLessonCheck()
        _uiState.update {
            it.copy(
                showLessonsDialog = false,
                activeLesson = lesson,
                lessonCheckResult = null,
                lessonCheckedCircuit = null,
                lessonCheckInProgress = false,
                isLessonPanelCollapsed = false
            )
        }
    }

    fun dismissActiveLesson() {
        cancelLessonCheck()
        _uiState.update {
            it.copy(
                activeLesson = null,
                lessonCheckResult = null,
                lessonCheckedCircuit = null,
                lessonCheckInProgress = false,
                isLessonPanelCollapsed = false
            )
        }
    }

    fun backToLessons() {
        dismissActiveLesson()
        _uiState.update { it.copy(showLessonsDialog = true) }
    }

    fun toggleLessonPanelCollapsed() {
        _uiState.update { it.copy(isLessonPanelCollapsed = !it.isLessonPanelCollapsed) }
    }

    fun startLessonPractice() {
        val lesson = _uiState.value.activeLesson ?: return
        // Создается независимый рабочий холст. Текущая схема остается в библиотеке.
        addAndSelectNewCircuit(Circuit(name = "Практика: ${lesson.title}"))
        _uiState.update {
            it.copy(snackbarMessage = "Создана отдельная схема для практики")
        }
    }

    fun loadLessonExample() {
        val lesson = _uiState.value.activeLesson ?: return
        val builder = lesson.exampleBuilder ?: run {
            _uiState.update { it.copy(snackbarMessage = "Для этого урока нет готового примера") }
            return
        }
        val built = builder().copy(name = "Урок: ${lesson.title}")
        addAndSelectNewCircuit(built)
        _uiState.update {
            it.copy(snackbarMessage = "Пример для урока загружен")
        }
    }

    fun checkActiveLesson() {
        val state = _uiState.value
        val lesson = state.activeLesson ?: return
        if (state.lessonCheckInProgress) return
        val snapshot = state.circuit.lessonSnapshot()
        _uiState.update {
            it.copy(lessonCheckInProgress = true, lessonCheckResult = null, lessonCheckedCircuit = null)
        }
        lessonCheckJob = viewModelScope.launch {
            val result = try {
                withContext(Dispatchers.Default) { lesson.validator(snapshot) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CircuitViewModel", "Lesson validation failed", e)
                LessonCheckResult.Failure("Не удалось выполнить проверку. Проверьте структуру схемы.")
            }
            val current = _uiState.value
            // Результат не сохраняется для ранее открытой схемы или другого урока.
            if (current.activeLesson?.id != lesson.id || current.circuit.lessonSnapshot() != snapshot) {
                _uiState.update {
                    it.copy(
                        lessonCheckInProgress = false,
                        snackbarMessage = "Схема изменилась во время проверки. Повторите проверку."
                    )
                }
                return@launch
            }
            val passed = result is LessonCheckResult.Success
            val completed = if (passed) current.completedLessonIds + lesson.id else current.completedLessonIds
            val saveFailed = passed && !lessonProgress.save(completed)
            _uiState.update {
                it.copy(
                    lessonCheckResult = result,
                    lessonCheckedCircuit = snapshot,
                    lessonCheckInProgress = false,
                    completedLessonIds = completed,
                    snackbarMessage = when {
                        saveFailed -> "Урок пройден, но сохранить прогресс не удалось."
                        passed -> "Урок пройден!"
                        else -> null
                    }
                )
            }
        }
    }

    // Библиотека схем

    fun showSchemesDialog() { _uiState.update { it.copy(showSchemesDialog = true) } }
    fun dismissSchemesDialog() { _uiState.update { it.copy(showSchemesDialog = false) } }

    fun switchToCircuit(id: String) {
        val stored = library.circuits.firstOrNull { it.circuit.id == id } ?: return
        cancelLessonCheck()
        clockJob?.cancel()
        clockJob = null
        library = library.copy(currentCircuitId = id)
        persistLibrary()
        resetHistoryInternal(stored.circuit)
        _uiState.update {
            it.copy(
                circuit = stored.circuit,
                currentCircuitId = id,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue(),
                simulation = null,
                isSimulating = false,
                isClockRunning = false,
                selectedComponentIds = emptySet(),
                pendingWireStart = null,
                selectedGateType = null,
                showSchemesDialog = false,
                blockEditStack = emptyList(),
                timingHistory = emptyList(),
                lessonCheckResult = null,
                lessonCheckedCircuit = null,
                lessonCheckInProgress = false,
                snackbarMessage = "Открыта: ${stored.circuit.name.ifEmpty { "Без названия" }}"
            )
        }
    }

    fun showNewSchemeDialog() { _uiState.update { it.copy(showSchemesDialog = false, showNewSchemeDialog = true) } }
    fun dismissNewSchemeDialog() { _uiState.update { it.copy(showNewSchemeDialog = false) } }

    fun createNewScheme(name: String) {
        val newCircuit = Circuit(name = name.ifBlank { "Схема" })
        addAndSelectNewCircuit(newCircuit)
        _uiState.update {
            it.copy(
                showNewSchemeDialog = false,
                showSchemesDialog = false,
                snackbarMessage = "Создана схема: ${newCircuit.name}"
            )
        }
    }

    fun startRenameScheme(summary: CircuitSummary) { _uiState.update { it.copy(schemeToRename = summary) } }
    fun dismissRenameScheme() { _uiState.update { it.copy(schemeToRename = null) } }

    fun confirmRenameScheme(newName: String) {
        val target = _uiState.value.schemeToRename ?: return
        val finalName = newName.ifBlank { "Без названия" }
        val now = System.currentTimeMillis()
        library = library.copy(
            circuits = library.circuits.map { stored ->
                if (stored.circuit.id == target.id) {
                    StoredCircuit(stored.circuit.copy(name = finalName), now)
                } else stored
            }
        )
        persistLibrary()
        val updatedCurrent = library.circuits
            .firstOrNull { it.circuit.id == library.currentCircuitId }?.circuit
        _uiState.update {
            it.copy(
                circuit = if (_uiState.value.blockEditStack.isEmpty()) updatedCurrent ?: it.circuit else it.circuit,
                circuits = buildSummaries(),
                schemeToRename = null,
                snackbarMessage = "Схема переименована"
            )
        }
    }

    fun duplicateScheme(id: String) {
        val stored = library.circuits.firstOrNull { it.circuit.id == id } ?: return
        val copy = stored.circuit.copy(
            id = UUID.randomUUID().toString(),
            name = "${stored.circuit.name.ifEmpty { "Схема" }} (копия)"
        )
        library = library.copy(
            circuits = library.circuits + StoredCircuit(copy, System.currentTimeMillis())
        )
        persistLibrary()
        _uiState.update {
            it.copy(
                circuits = buildSummaries(),
                snackbarMessage = "Схема продублирована"
            )
        }
    }

    fun startDeleteScheme(summary: CircuitSummary) { _uiState.update { it.copy(schemeToDelete = summary) } }
    fun dismissDeleteScheme() { _uiState.update { it.copy(schemeToDelete = null) } }

    fun confirmDeleteScheme() {
        val target = _uiState.value.schemeToDelete ?: return
        val remaining = library.circuits.filterNot { it.circuit.id == target.id }

        if (remaining.isEmpty()) {
            val fresh = Circuit(name = "Новая схема")
            clockJob?.cancel()
            clockJob = null
            library = CircuitLibrary(
                currentCircuitId = fresh.id,
                circuits = listOf(StoredCircuit(fresh, System.currentTimeMillis()))
            )
            persistLibrary()
            resetHistoryInternal(fresh)
            _uiState.update {
                it.copy(
                    circuit = fresh,
                    currentCircuitId = fresh.id,
                    circuits = buildSummaries(),
                    canUndo = canUndoValue(),
                    canRedo = canRedoValue(),
                    simulation = null,
                    isSimulating = false,
                    isClockRunning = false,
                    schemeToDelete = null,
                    blockEditStack = emptyList(),
                    timingHistory = emptyList(),
                    snackbarMessage = "Создана новая схема"
                )
            }
            return
        }

        val wasCurrent = library.currentCircuitId == target.id
        val newCurrentId = if (wasCurrent) remaining.first().circuit.id else library.currentCircuitId
        library = CircuitLibrary(currentCircuitId = newCurrentId, circuits = remaining)
        persistLibrary()

        if (wasCurrent) {
            clockJob?.cancel()
            clockJob = null
            val current = remaining.first().circuit
            resetHistoryInternal(current)
            _uiState.update {
                it.copy(
                    circuit = current,
                    currentCircuitId = newCurrentId,
                    circuits = buildSummaries(),
                    canUndo = canUndoValue(),
                    canRedo = canRedoValue(),
                    simulation = null,
                    isSimulating = false,
                    isClockRunning = false,
                    schemeToDelete = null,
                    blockEditStack = emptyList(),
                    timingHistory = emptyList(),
                    snackbarMessage = "Схема удалена"
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    circuits = buildSummaries(),
                    schemeToDelete = null,
                    snackbarMessage = "Схема удалена"
                )
            }
        }
    }

    // Экспорт изображения

    fun exportPng() {
        val state = _uiState.value
        if (state.circuit.components.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Схема пуста — нечего экспортировать") }
            return
        }
        val uri = CircuitRenderer.renderToFile(getApplication(), state.circuit, state.simulation)
        if (uri == null) {
            _uiState.update { it.copy(snackbarMessage = "Не удалось создать изображение") }
        } else {
            _uiState.update {
                it.copy(
                    shareImageRequest = ShareImageRequest(
                        uri = uri,
                        title = state.circuit.name.ifEmpty { "Схема" }
                    ),
                    snackbarMessage = "Изображение готово"
                )
            }
        }
    }

    fun consumeShareImageRequest() { _uiState.update { it.copy(shareImageRequest = null) } }

    // Вспомогательные операции

    fun showSnackbar(message: String) { _uiState.update { it.copy(snackbarMessage = message) } }
    fun consumeSnackbar() { _uiState.update { it.copy(snackbarMessage = null) } }
    fun toggleTheme() { _uiState.update { it.copy(isDarkTheme = !it.isDarkTheme) } }

    fun stepSimulation() {
        val state = _uiState.value
        val step = sequentialEngine.step(state.circuit, ::evaluateCircuit)
        val newCircuit = step.circuit
        val result = step.result

        if (newCircuit !== state.circuit) {
            if (state.blockEditStack.isEmpty()) saveCircuitToLibrary(newCircuit)
            else propagateInternalToParent(newCircuit)
        }

        val newTiming = appendTimingHistory(state.timingHistory, newCircuit, result, true)

        _uiState.update {
            it.copy(
                circuit = newCircuit,
                simulation = result,
                isSimulating = true,
                circuits = buildSummaries(),
                timingHistory = newTiming
            )
        }
    }

    fun toggleClock() {
        if (clockJob != null) {
            clockJob?.cancel()
            clockJob = null
            _uiState.update { it.copy(isClockRunning = false, snackbarMessage = "Автотакт остановлен") }
        } else {
            clockJob = viewModelScope.launch {
                _uiState.update { it.copy(isClockRunning = true, isSimulating = true, snackbarMessage = "Автотакт запущен") }
                while (isActive) {
                    stepSimulation()
                    delay(500)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        clockJob?.cancel()
    }

    fun setSelectedComponents(ids: Set<String>) {
        _uiState.update { it.copy(selectedComponentIds = ids) }
    }

    fun moveSelectedComponents(dx: Float, dy: Float) {
        val state = _uiState.value
        if (state.selectedComponentIds.isEmpty()) return
        var newCircuit = state.circuit
        state.selectedComponentIds.forEach { id ->
            newCircuit = newCircuit.updateComponent(id) { comp ->
                comp.copy(x = comp.x + dx, y = comp.y + dy)
            }
        }
        applyCircuitChange(newCircuit)
        _uiState.update {
            it.copy(
                circuit = newCircuit,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue()
            )
        }
    }

    fun deleteSelectedComponents() {
        val state = _uiState.value
        if (state.selectedComponentIds.isEmpty()) return
        val count = state.selectedComponentIds.size
        var newCircuit = state.circuit
        state.selectedComponentIds.forEach { id ->
            newCircuit = newCircuit.removeComponent(id)
        }
        val newSim = if (state.isSimulating) evaluateCircuit(newCircuit) else state.simulation
        applyCircuitChange(newCircuit)
        _uiState.update {
            it.copy(
                circuit = newCircuit,
                simulation = newSim,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue(),
                selectedComponentIds = emptySet(),
                snackbarMessage = "Удалено элементов: $count"
            )
        }
    }

    fun rotateSelectedComponents() {
        val state = _uiState.value
        if (state.selectedComponentIds.isEmpty()) return
        var newCircuit = state.circuit
        state.selectedComponentIds.forEach { id ->
            newCircuit = newCircuit.updateComponent(id) { comp ->
                comp.copy(rotation = (comp.rotation + 90) % 360)
            }
        }
        applyCircuitChange(newCircuit)
        _uiState.update {
            it.copy(
                circuit = newCircuit,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue(),
                snackbarMessage = "Повернуто на 90°"
            )
        }
    }

    fun groupSelectedComponents() {
        val state = _uiState.value
        val selectedIds = state.selectedComponentIds
        if (selectedIds.isEmpty()) return

        val allComps = state.circuit.components
        val selectedComps = allComps.filter { it.id in selectedIds }
        val remainingComps = allComps.filter { it.id !in selectedIds }

        val innerInputs = selectedComps.filter { it.type == GateType.INPUT }
        val innerOutputs = selectedComps.filter { it.type == GateType.OUTPUT }

        if (innerInputs.isEmpty() && innerOutputs.isEmpty()) {
            _uiState.update { it.copy(snackbarMessage = "Для блока нужны Вход и/или Выход") }
            return
        }

        val innerWires = state.circuit.wires.filter {
            it.fromComponentId in selectedIds && it.toComponentId in selectedIds
        }
        val innerCircuit = Circuit(
            name = "Block",
            components = selectedComps,
            wires = innerWires
        )

        val customId = UUID.randomUUID().toString()
        val def = CustomGateDef(
            id = customId,
            name = "Block",
            inputIds = innerInputs.map { it.id },
            outputIds = innerOutputs.map { it.id },
            internalCircuit = innerCircuit
        )

        val avgX = selectedComps.map { it.x }.average().toFloat()
        val avgY = selectedComps.map { it.y }.average().toFloat()

        val newComp = Component(
            id = UUID.randomUUID().toString(),
            type = GateType.CUSTOM,
            x = avgX,
            y = avgY,
            label = "Block",
            customGateId = customId,
            dynamicInputCount = innerInputs.size,
            dynamicOutputCount = innerOutputs.size
        )

        var newWires = state.circuit.wires.filter {
            it.fromComponentId !in selectedIds && it.toComponentId !in selectedIds
        }

        state.circuit.wires.forEach { wire ->
            if (wire.toComponentId in selectedIds) {
                val targetComp = selectedComps.find { it.id == wire.toComponentId }
                if (targetComp?.type == GateType.INPUT) {
                    val portIndex = innerInputs.indexOf(targetComp)
                    if (portIndex >= 0) {
                        newWires = newWires + Wire(
                            id = UUID.randomUUID().toString(),
                            fromComponentId = wire.fromComponentId,
                            fromOutputIndex = wire.fromOutputIndex,
                            toComponentId = newComp.id,
                            toInputIndex = portIndex
                        )
                    }
                }
            }
            if (wire.fromComponentId in selectedIds) {
                val sourceComp = selectedComps.find { it.id == wire.fromComponentId }
                if (sourceComp?.type == GateType.OUTPUT) {
                    val portIndex = innerOutputs.indexOf(sourceComp)
                    if (portIndex >= 0) {
                        newWires = newWires + Wire(
                            id = UUID.randomUUID().toString(),
                            fromComponentId = newComp.id,
                            fromOutputIndex = portIndex,
                            toComponentId = wire.toComponentId,
                            toInputIndex = wire.toInputIndex
                        )
                    }
                }
            }
        }

        val newCircuit = state.circuit.copy(
            components = remainingComps + newComp,
            wires = newWires,
            customGates = state.circuit.customGates + (customId to def)
        )

        applyCircuitChange(newCircuit)
        _uiState.update {
            it.copy(
                circuit = newCircuit,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue(),
                selectedComponentIds = emptySet(),
                simulation = null,
                snackbarMessage = "Создан пользовательский блок"
            )
        }
    }

    fun onPaletteItemClick(type: GateType) {
        _uiState.update {
            it.copy(
                selectedGateType = type,
                pendingWireStart = null,
                selectedComponentIds = emptySet()
            )
        }
    }

    fun onCanvasTap(x: Float, y: Float) {
        val state = _uiState.value
        if (state.pendingWireStart != null || state.selectedComponentIds.isNotEmpty()) {
            _uiState.update { it.copy(pendingWireStart = null, selectedComponentIds = emptySet()) }
            return
        }

        val selectedType = state.selectedGateType ?: return
        val newComponent = Component(
            id = UUID.randomUUID().toString(),
            type = selectedType,
            x = x,
            y = y,
            label = selectedType.label
        )
        val newCircuit = state.circuit.addComponent(newComponent)
        applyCircuitChange(newCircuit)
        _uiState.update {
            it.copy(
                circuit = newCircuit,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue(),
                selectedGateType = null
            )
        }
    }

    fun onComponentClick(componentId: String) {
        val state = _uiState.value
        val comp = state.circuit.component(componentId)
        if (comp?.type == GateType.INPUT) {
            val driven = state.circuit.updateComponent(componentId) { it.copy(inputState = !it.inputState) }
            val step = if (state.isSimulating)
                sequentialEngine.transition(state.circuit, driven, ::evaluateCircuit) else null
            val newCircuit = step?.circuit ?: driven
            val newSim = step?.result ?: state.simulation
            val newTiming = if (state.isSimulating) {
                appendTimingHistory(state.timingHistory, newCircuit, newSim, true)
            } else state.timingHistory
            applyCircuitChange(newCircuit)
            _uiState.update {
                it.copy(
                    circuit = newCircuit,
                    simulation = newSim,
                    circuits = buildSummaries(),
                    canUndo = canUndoValue(),
                    canRedo = canRedoValue(),
                    timingHistory = newTiming
                )
            }
        }
    }

    fun onComponentDrag(componentId: String, newX: Float, newY: Float) {
        val state = _uiState.value
        val newCircuit = state.circuit.updateComponent(componentId) { it.copy(x = newX, y = newY) }
        applyCircuitChange(newCircuit)
        _uiState.update {
            it.copy(
                circuit = newCircuit,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue()
            )
        }
    }

    fun onOutputPortClick(componentId: String, portIndex: Int) {
        _uiState.update { it.copy(pendingWireStart = Pair(componentId, portIndex), selectedGateType = null) }
    }

    fun onInputPortClick(componentId: String, inputIndex: Int) {
        val state = _uiState.value
        val start = state.pendingWireStart ?: return
        if (start.first == componentId) return

        val existingWire = state.circuit.wiresInto(componentId, inputIndex).firstOrNull()
        var newCircuit = state.circuit
        if (existingWire != null) newCircuit = newCircuit.removeWire(existingWire.id)

        val newWire = Wire(UUID.randomUUID().toString(), start.first, start.second, componentId, inputIndex)
        newCircuit = newCircuit.addWire(newWire)
        val newSim = if (state.isSimulating) evaluateCircuit(newCircuit) else state.simulation
        applyCircuitChange(newCircuit)
        _uiState.update {
            it.copy(
                circuit = newCircuit,
                simulation = newSim,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue(),
                pendingWireStart = null
            )
        }
    }

    fun onComponentDelete(componentId: String) {
        val state = _uiState.value
        val idsToDelete = if (state.selectedComponentIds.contains(componentId))
            state.selectedComponentIds else setOf(componentId)
        var newCircuit = state.circuit
        idsToDelete.forEach { id -> newCircuit = newCircuit.removeComponent(id) }
        val newSim = if (state.isSimulating) evaluateCircuit(newCircuit) else state.simulation
        applyCircuitChange(newCircuit)
        _uiState.update {
            it.copy(
                circuit = newCircuit,
                simulation = newSim,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue(),
                selectedComponentIds = emptySet(),
                snackbarMessage = "Компонент удалён"
            )
        }
    }

    fun toggleSimulation() {
        val state = _uiState.value
        if (state.isSimulating) {
            clockJob?.cancel()
            clockJob = null
            _uiState.update {
                it.copy(isSimulating = false, isClockRunning = false, pendingWireStart = null, simulation = null)
            }
        } else {
            val step = sequentialEngine.evaluate(state.circuit, ::evaluateCircuit)
            if (step.circuit !== state.circuit) {
                if (state.blockEditStack.isEmpty()) saveCircuitToLibrary(step.circuit)
                else propagateInternalToParent(step.circuit)
            }
            val result = step.result
            val newTiming = appendTimingHistory(state.timingHistory, step.circuit, result, true)
            _uiState.update {
                it.copy(
                    circuit = step.circuit,
                    circuits = buildSummaries(),
                    isSimulating = true,
                    simulation = result,
                    pendingWireStart = null,
                    timingHistory = newTiming
                )
            }
        }
    }

    fun onClearCanvasClick() { _uiState.update { it.copy(showClearConfirmation = true) } }
    fun dismissClearConfirmation() { _uiState.update { it.copy(showClearConfirmation = false) } }

    fun confirmClearCanvas() {
        clockJob?.cancel()
        clockJob = null
        val state = _uiState.value
        val cleared = state.circuit.copy(
            name = if (state.blockEditStack.isEmpty()) "" else state.circuit.name,
            components = emptyList(),
            wires = emptyList(),
            customGates = emptyMap()
        )
        applyCircuitChange(cleared)
        _uiState.update {
            it.copy(
                circuit = cleared,
                circuits = buildSummaries(),
                canUndo = canUndoValue(),
                canRedo = canRedoValue(),
                simulation = null,
                isSimulating = false,
                isClockRunning = false,
                pendingWireStart = null,
                selectedGateType = null,
                showClearConfirmation = false,
                selectedComponentIds = emptySet(),
                timingHistory = emptyList(),
                snackbarMessage = "Холст очищен"
            )
        }
    }

    fun onComponentDoubleTap(componentId: String) {
        val state = _uiState.value
        val comp = state.circuit.component(componentId) ?: return
        if (comp.type == GateType.CUSTOM && comp.customGateId != null) {
            openCustomBlock(componentId)
        } else {
            _uiState.update { it.copy(componentToRename = comp) }
        }
    }

    fun dismissRenameDialog() { _uiState.update { it.copy(componentToRename = null) } }

    fun confirmRename(newLabel: String) {
        val state = _uiState.value
        val comp = state.componentToRename ?: return
        if (comp.type == GateType.CUSTOM) {
            renameBlock(comp.id, newLabel)
        } else {
            val newCircuit = state.circuit.updateComponent(comp.id) { it.copy(label = newLabel) }
            applyCircuitChange(newCircuit)
            _uiState.update {
                it.copy(
                    circuit = newCircuit,
                    circuits = buildSummaries(),
                    canUndo = canUndoValue(),
                    canRedo = canRedoValue(),
                    componentToRename = null
                )
            }
        }
    }

    fun generateTruthTable() {
        val state = _uiState.value
        when (val table = TruthTableGenerator.analyze(state.circuit, simulator)) {
            is TruthTableResult.Success -> _uiState.update { it.copy(truthTable = table.rows) }
            is TruthTableResult.Failure -> _uiState.update {
                it.copy(truthTable = null, snackbarMessage = table.message)
            }
        }
    }

    fun dismissTruthTable() { _uiState.update { it.copy(truthTable = null) } }

    fun showShareDialog() { _uiState.update { it.copy(showShareDialog = true, shareText = "") } }
    fun dismissShareDialog() { _uiState.update { it.copy(showShareDialog = false) } }

    fun generateExportText() {
        try {
            val json = CircuitJson.encode(_uiState.value.circuit)
            _uiState.update { it.copy(shareText = json, snackbarMessage = "Код схемы сгенерирован") }
        } catch (e: Exception) {
            _uiState.update { it.copy(shareText = "Ошибка: ${e.message}", snackbarMessage = "Ошибка экспорта") }
        }
    }

    fun importCircuitFromText(jsonString: String) {
        try {
            val decoded = CircuitJson.decode(jsonString)
            val imported = decoded.copy(
                id = UUID.randomUUID().toString(),
                name = decoded.name.ifEmpty { "Импортированная схема" }
            )
            addAndSelectNewCircuit(imported)
            _uiState.update {
                it.copy(
                    showShareDialog = false,
                    snackbarMessage = "Схема успешно импортирована"
                )
            }
        } catch (e: Exception) {
            _uiState.update { it.copy(snackbarMessage = "Ошибка импорта: неверный формат") }
        }
    }

    fun showPresetsDialog() { _uiState.update { it.copy(showPresetsDialog = true) } }
    fun dismissPresetsDialog() { _uiState.update { it.copy(showPresetsDialog = false) } }

    fun loadPreset(presetId: String) {
        val preset = CircuitPresets.all.firstOrNull { it.id == presetId } ?: return
        val built = preset.build().copy(name = preset.name)
        addAndSelectNewCircuit(built)
        _uiState.update {
            it.copy(
                showPresetsDialog = false,
                snackbarMessage = "Загружен пример: ${preset.name}"
            )
        }
    }
}