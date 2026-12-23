package com.example.logematic.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(tableName = "circuits")
data class CircuitRow(
    @PrimaryKey val id: String,
    val name: String,
    val updatedAt: Long,
    val ordinal: Int
)

// Номер в списке сохраняет порядок портов и позволяет открыть схему с повторяющимися идентификаторами для диагностики.
@Entity(
    tableName = "components",
    primaryKeys = ["circuitId", "ordinal"],
    foreignKeys = [ForeignKey(
        entity = CircuitRow::class, parentColumns = ["id"], childColumns = ["circuitId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class ComponentRow(
    val circuitId: String,
    val ordinal: Int,
    val id: String,
    val type: String,
    val x: Float,
    val y: Float,
    val label: String,
    val inputState: Boolean,
    val rotation: Int,
    val customGateId: String?,
    val dynamicInputCount: Int?,
    val dynamicOutputCount: Int?
)

@Entity(
    tableName = "wires",
    primaryKeys = ["circuitId", "ordinal"],
    foreignKeys = [ForeignKey(
        entity = CircuitRow::class, parentColumns = ["id"], childColumns = ["circuitId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class WireRow(
    val circuitId: String,
    val ordinal: Int,
    val id: String,
    val fromComponentId: String,
    val fromOutputIndex: Int,
    val toComponentId: String,
    val toInputIndex: Int
)

@Entity(
    tableName = "custom_gates",
    primaryKeys = ["circuitId", "gateKey"],
    foreignKeys = [ForeignKey(
        entity = CircuitRow::class, parentColumns = ["id"], childColumns = ["circuitId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class CustomGateRow(
    val circuitId: String,
    val gateKey: String,
    val definitionJson: String
)

@Entity(tableName = "lesson_progress")
data class LessonRow(@PrimaryKey val lessonId: String)

// Единственная строка создается в одной транзакции с первоначальным переносом библиотеки.
@Entity(
    tableName = "library_state",
    foreignKeys = [ForeignKey(
        entity = CircuitRow::class, parentColumns = ["id"], childColumns = ["currentCircuitId"]
    )],
    indices = [androidx.room.Index(value = ["currentCircuitId"])]
)
data class LibraryStateRow(val currentCircuitId: String, @PrimaryKey val slot: Int = 1)
