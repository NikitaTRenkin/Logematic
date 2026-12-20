package com.example.logematic.ui.diagnostics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.logematic.core.diagnostics.CircuitDiagnostic
import com.example.logematic.core.diagnostics.DiagnosticSeverity
import com.example.logematic.core.simulation.SimulationIssue
import com.example.logematic.core.simulation.SimulationResult

internal fun simulationDiagnosticMessage(issue: SimulationIssue?): String = when (issue) {
    SimulationIssue.OSCILLATION -> "Обратная связь: сигналы колеблются."
    SimulationIssue.ITERATION_LIMIT -> "Достигнут предел итераций симуляции."
    SimulationIssue.INVALID_CUSTOM_BLOCK -> "Проверьте определение и порты пользовательского блока."
    SimulationIssue.NESTING_LIMIT -> "Превышена допустимая глубина вложенных блоков."
    SimulationIssue.SR_CONFLICT -> "Недопустимое состояние SR: S = R = 1. Предыдущее Q сохранено."
    SimulationIssue.LATCH_UNSTABLE -> "Защёлки не стабилизируются. Проверьте обратные связи."
    null -> "Схема не стабилизировалась."
}

@Composable
internal fun DiagnosticsDialog(
    issues: List<CircuitDiagnostic>,
    simulation: SimulationResult?,
    onFocus: (CircuitDiagnostic) -> Unit,
    onDismiss: () -> Unit,
) {
    val errors = issues.count { it.severity == DiagnosticSeverity.ERROR }
    val warnings = issues.size - errors
    val errorColor = MaterialTheme.colorScheme.error
    val warningColor = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f)
        Color(0xFFFFCC80) else Color(0xFFB36B00)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.92f)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Диагностика схемы", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Закрыть") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Ошибок структуры: $errors", color = if (errors == 0) MaterialTheme.colorScheme.onSurfaceVariant else errorColor,
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                    Text("Предупреждений: $warnings", color = if (warnings == 0) MaterialTheme.colorScheme.onSurfaceVariant else warningColor,
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(8.dp))
                // Сообщения симуляции включены в прокручиваемую область, чтобы длинные описания
                // не вытесняли список ошибок в горизонтальной ориентации.
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        val failed = simulation?.converged == false
                        val message = when {
                            failed -> "Последняя симуляция: " + simulationDiagnosticMessage(simulation?.issue)
                            simulation != null -> "Последний результат симуляции: устойчив."
                            else -> "Симуляция ещё не запущена."
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (failed) MaterialTheme.colorScheme.errorContainer
                                    else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(message, modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (failed) MaterialTheme.colorScheme.onErrorContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (issues.isEmpty()) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(vertical = 12.dp)
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary)
                                Text("Структурных проблем не найдено.", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                    items(issues) { issue ->
                        val isError = issue.severity == DiagnosticSeverity.ERROR
                        val color: Color = if (isError) errorColor else warningColor
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Icon(if (isError) Icons.Filled.Error else Icons.Filled.Warning,
                                contentDescription = if (isError) "Ошибка" else "Предупреждение",
                                tint = color)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(issue.title, style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(2.dp))
                                Text(issue.detail, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (issue.componentIds.isNotEmpty()) {
                                    TextButton(onClick = { onFocus(issue) }) { Text("Показать на схеме") }
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    item {
                        Text(
                            "Диагностика проверяет структуру открытой схемы, а не все возможные комбинации сигналов. " +
                                "Предупреждения могут быть намеренными решениями. Для проверки внутренних цепей откройте блок.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
