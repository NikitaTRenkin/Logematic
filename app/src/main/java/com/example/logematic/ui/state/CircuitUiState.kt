package com.example.logematic.ui.state

import android.net.Uri
import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.GateType
import com.example.logematic.core.simulation.SimulationResult
import com.example.logematic.core.simulation.TruthTableRow
import com.example.logematic.data.CircuitSummary
import com.example.logematic.data.Lesson
import com.example.logematic.data.LessonCheckResult

data class ShareImageRequest(
    val uri: Uri,
    val title: String,
    val mimeType: String = "image/png"
)

data class BlockEditContext(
    val blockId: String,
    val blockLabel: String,
    val parentCircuitId: String,
    val parentHistory: List<Circuit>,
    val parentHistoryIndex: Int
)

data class TimingSnapshot(
    val stepIndex: Int,
    val values: Map<String, Boolean>,
)

data class CircuitUiState(
    val openingLibrary: Boolean = true,
    val palette: List<GateType> = emptyList(),
    val circuit: Circuit = Circuit(),
    val isSimulating: Boolean = false,
    val simulation: SimulationResult? = null,
    val selectedGateType: GateType? = null,
    val pendingWireStart: Pair<String, Int>? = null,
    val showClearConfirmation: Boolean = false,
    val componentToRename: Component? = null,
    val selectedComponentIds: Set<String> = emptySet(),
    val isDarkTheme: Boolean = false,
    val isClockRunning: Boolean = false,
    val truthTable: List<TruthTableRow>? = null,
    val showShareDialog: Boolean = false,
    val shareText: String = "",
    val snackbarMessage: String? = null,
    val storageError: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val showPresetsDialog: Boolean = false,

    val circuits: List<CircuitSummary> = emptyList(),
    val currentCircuitId: String? = null,
    val showSchemesDialog: Boolean = false,
    val showNewSchemeDialog: Boolean = false,
    val schemeToRename: CircuitSummary? = null,
    val schemeToDelete: CircuitSummary? = null,

    val shareImageRequest: ShareImageRequest? = null,

    val showLessonsDialog: Boolean = false,
    val activeLesson: Lesson? = null,
    val lessonCheckResult: LessonCheckResult? = null,
    val lessonCheckedCircuit: Circuit? = null,
    val lessonCheckInProgress: Boolean = false,
    val completedLessonIds: Set<String> = emptySet(),
    val isLessonPanelCollapsed: Boolean = false,

    val blockEditStack: List<BlockEditContext> = emptyList(),

    val showTimingDialog: Boolean = false,
    val timingHistory: List<TimingSnapshot> = emptyList(),
)