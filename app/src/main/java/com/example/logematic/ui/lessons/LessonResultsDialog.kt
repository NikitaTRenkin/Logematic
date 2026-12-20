package com.example.logematic.ui.lessons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.logematic.data.LessonCheckResult

@Composable
internal fun LessonResultsDialog(
    lessonTitle: String,
    result: LessonCheckResult,
    onDismiss: () -> Unit,
    onNext: (() -> Unit)? = null,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.92f),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Результаты проверки", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Закрыть") }
                }
                Text(lessonTitle, style = MaterialTheme.typography.titleSmall)
                val total = result.cases.size
                val correct = result.cases.count { it.passed }
                if (total > 0) {
                    Text("Пройдено $correct из $total", style = MaterialTheme.typography.titleMedium,
                        color = if (correct == total) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error)
                    LinearProgressIndicator(progress = { correct.toFloat() / total }, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item { Text(result.message, style = MaterialTheme.typography.bodyMedium) }
                    items(result.cases) { case ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Icon(if (case.passed) Icons.Filled.CheckCircle else Icons.Filled.Error,
                                contentDescription = if (case.passed) "Верно" else "Неверно",
                                tint = if (case.passed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(case.scenario, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.titleSmall)
                                Text("Ожидалось: ${case.expected}", style = MaterialTheme.typography.bodySmall)
                                Text("Получено: ${case.actual}", style = MaterialTheme.typography.bodySmall,
                                    color = if (case.passed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    item {
                        Text("Проверка выполнена на копии схемы. Состояние сигналов на холсте не изменилось.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (onNext != null && result is LessonCheckResult.Success) {
                    Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) {
                        Text("Следующий урок")
                    }
                }
            }
        }
    }
}
