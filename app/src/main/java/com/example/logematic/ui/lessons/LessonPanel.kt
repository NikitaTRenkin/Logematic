package com.example.logematic.ui.lessons

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.logematic.data.Lesson
import com.example.logematic.data.LessonCheckResult
import com.example.logematic.data.Lessons

@Composable
internal fun LessonPanel(
    lesson: Lesson,
    circuitId: String,
    completedIds: Set<String>,
    result: LessonCheckResult?,
    checking: Boolean,
    collapsed: Boolean,
    onOpenLesson: (String) -> Unit,
    onTogglePanel: () -> Unit,
    onDismiss: () -> Unit,
    onPractice: () -> Unit,
    onExample: () -> Unit,
    onCheck: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dropdown by remember(lesson.id) { mutableStateOf(false) }
    var hints by remember(lesson.id, circuitId) { mutableStateOf(0) }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { dropdown = true }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            lesson.title, fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Сменить урок",
                            modifier = Modifier.size(20.dp))
                    }
                    DropdownMenu(expanded = dropdown, onDismissRequest = { dropdown = false }) {
                        Lessons.all.forEach { entry ->
                            DropdownMenuItem(
                                text = {
                                    Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                },
                                trailingIcon = {
                                    if (entry.id in completedIds) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = "Пройдено",
                                            tint = MaterialTheme.colorScheme.secondary)
                                    }
                                },
                                onClick = {
                                    dropdown = false
                                    onOpenLesson(entry.id)
                                }
                            )
                        }
                    }
                }
                IconButton(onClick = onTogglePanel, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (collapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                        contentDescription = if (collapsed) "Развернуть" else "Свернуть",
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Закрыть урок", modifier = Modifier.size(20.dp))
                }
            }

            if (!collapsed) {
                // Содержимое урока под заголовком прокручивается, чтобы панель
                // оставалась доступной на невысоких экранах в горизонтальной ориентации.
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(lesson.difficulty.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(lesson.description, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = onPractice,
                            enabled = !checking,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                        ) { Text("Практика", fontSize = 11.sp, maxLines = 1) }
                        if (lesson.exampleBuilder != null) {
                            FilledTonalButton(
                                onClick = onExample,
                                enabled = !checking,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                            ) { Text("Пример", fontSize = 11.sp, maxLines = 1) }
                        }
                    }

                    Button(
                        onClick = onCheck, enabled = !checking,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                    ) { Text(if (checking) "Проверка…" else "Проверить", fontSize = 12.sp) }

                    if (result != null) {
                        val success = result is LessonCheckResult.Success
                        val background = if (success) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.tertiaryContainer
                        val foreground = if (success) MaterialTheme.colorScheme.onSecondaryContainer
                            else MaterialTheme.colorScheme.onTertiaryContainer
                        Surface(shape = RoundedCornerShape(8.dp), color = background, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.Top) {
                                    Icon(if (success) Icons.Filled.CheckCircle else Icons.Filled.Error,
                                        contentDescription = if (success) "Пройдено" else "Не пройдено",
                                        tint = foreground, modifier = Modifier.size(16.dp))
                                    Text(result.message, style = MaterialTheme.typography.bodySmall,
                                        color = foreground, modifier = Modifier.weight(1f))
                                }
                                if (result.cases.isNotEmpty()) {
                                    TextButton(onClick = onDetails) {
                                        Text("Результаты: ${result.cases.count { it.passed }}/${result.cases.size}")
                                    }
                                }
                            }
                        }
                    }

                    TextButton(onClick = {
                        hints = if (hints >= lesson.steps.size) 0 else hints + 1
                    }, modifier = Modifier.fillMaxWidth(), enabled = lesson.steps.isNotEmpty()) {
                        Text(if (hints >= lesson.steps.size) "Скрыть подсказки"
                             else "Подсказка (${hints}/${lesson.steps.size})")
                    }
                    lesson.steps.take(hints).forEachIndexed { index, text ->
                        Text("${index + 1}. $text", style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(vertical = 2.dp))
                    }
                }
            }
        }
    }
}
