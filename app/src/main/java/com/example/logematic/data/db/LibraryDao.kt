package com.example.logematic.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library_state WHERE slot = 1")
    fun state(): LibraryStateRow?

    @Query("SELECT * FROM circuits ORDER BY ordinal")
    fun circuits(): List<CircuitRow>

    @Query("SELECT * FROM components ORDER BY circuitId, ordinal")
    fun components(): List<ComponentRow>

    @Query("SELECT * FROM wires ORDER BY circuitId, ordinal")
    fun wires(): List<WireRow>

    @Query("SELECT * FROM custom_gates ORDER BY circuitId, gateKey")
    fun gates(): List<CustomGateRow>

    @Query("SELECT lessonId FROM lesson_progress")
    fun completed(): List<String>

    @Upsert fun putState(row: LibraryStateRow)
    @Upsert fun putCircuit(row: CircuitRow)
    @Upsert fun putComponents(rows: List<ComponentRow>)
    @Upsert fun putWires(rows: List<WireRow>)
    @Upsert fun putGates(rows: List<CustomGateRow>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun complete(rows: List<LessonRow>)

    @Query("DELETE FROM circuits WHERE id = :id")
    fun deleteCircuit(id: String)

    @Query("DELETE FROM components WHERE circuitId = :id AND ordinal >= :size")
    fun trimComponents(id: String, size: Int)

    @Query("DELETE FROM wires WHERE circuitId = :id AND ordinal >= :size")
    fun trimWires(id: String, size: Int)

    @Query("DELETE FROM custom_gates WHERE circuitId = :id AND gateKey = :gateKey")
    fun deleteGate(id: String, gateKey: String)
}
