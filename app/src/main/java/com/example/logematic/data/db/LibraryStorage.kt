package com.example.logematic.data.db

import com.example.logematic.core.model.Circuit
import com.example.logematic.core.model.Component
import com.example.logematic.core.model.CustomGateDef
import com.example.logematic.core.model.GateType
import com.example.logematic.core.model.Wire
import com.example.logematic.data.CircuitLibrary
import com.example.logematic.data.LibrarySnapshot
import com.example.logematic.data.StoredCircuit
import java.util.concurrent.Callable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Все операции вызываются в фоновом потоке. */
internal class LibraryStorage(private val database: LogematicDatabase) {
    private val dao = database.libraryDao()
    private val json = Json { encodeDefaults = true }

    fun open(seed: () -> LibrarySnapshot): LibrarySnapshot =
        database.runInTransaction(Callable {
            val state = dao.state()
            if (state != null) {
                read(state)
            } else {
                // Частично заполненную базу нельзя принимать за новую.
                check(dao.circuits().isEmpty() && dao.completed().isEmpty())
                val initial = seed()
                write(null, initial)
                val restored = read(checkNotNull(dao.state()))
                check(restored == initial) { "Не все данные удалось перенести" }
                restored
            }
        })

    fun save(previous: LibrarySnapshot, next: LibrarySnapshot) {
        database.runInTransaction(Runnable { write(previous, next) })
    }

    private fun read(state: LibraryStateRow): LibrarySnapshot {
        val components = dao.components().groupBy { it.circuitId }
        val wires = dao.wires().groupBy { it.circuitId }
        val gates = dao.gates().groupBy { it.circuitId }
        val stored = dao.circuits().map { row ->
            val circuit = Circuit(
                id = row.id,
                name = row.name,
                components = components[row.id].orEmpty().map { c ->
                    Component(c.id, GateType.valueOf(c.type), c.x, c.y, c.label, c.inputState,
                        c.rotation, c.customGateId, c.dynamicInputCount, c.dynamicOutputCount)
                },
                wires = wires[row.id].orEmpty().map { w ->
                    Wire(w.id, w.fromComponentId, w.fromOutputIndex, w.toComponentId, w.toInputIndex)
                },
                customGates = gates[row.id].orEmpty().associate {
                    it.gateKey to json.decodeFromString<CustomGateDef>(it.definitionJson)
                }
            )
            StoredCircuit(circuit, row.updatedAt)
        }
        check(stored.any { it.circuit.id == state.currentCircuitId })
        return LibrarySnapshot(CircuitLibrary(state.currentCircuitId, stored), dao.completed().toSet())
    }

    private fun write(previous: LibrarySnapshot?, next: LibrarySnapshot) {
        val library = next.library
        val oldRows = previous?.library?.circuits.orEmpty()
        val byId = oldRows.associateBy { it.circuit.id }
        val ids = library.circuits.map { it.circuit.id }.toSet()
        require(ids.size == library.circuits.size && library.currentCircuitId in ids)
        library.circuits.forEachIndexed { index, stored ->
            val circuit = stored.circuit
            val old = byId[circuit.id]
            if (old === stored && oldRows.getOrNull(index) === stored) return@forEachIndexed
            dao.putCircuit(CircuitRow(circuit.id, circuit.name, stored.updatedAt, index))
            writeParts(old?.circuit, circuit)
        }
        // Перед удалением активной схемы переносим ссылку на ее замену.
        if (previous?.library?.currentCircuitId != library.currentCircuitId) {
            dao.putState(LibraryStateRow(library.currentCircuitId))
        }
        (byId.keys - ids).forEach { dao.deleteCircuit(it) }
        val added = next.completed - previous?.completed.orEmpty()
        if (added.isNotEmpty()) dao.complete(added.map { LessonRow(it) })
    }

    private fun writeParts(old: Circuit?, circuit: Circuit) {
        val id = circuit.id
        val before = old?.components.orEmpty()
        if (before.size > circuit.components.size) dao.trimComponents(id, circuit.components.size)
        if (before !== circuit.components) {
            val changed = circuit.components.mapIndexedNotNull { pos, c ->
                if (before.getOrNull(pos) == c) null else ComponentRow(
                    id, pos, c.id, c.type.name, c.x, c.y, c.label, c.inputState, c.rotation,
                    c.customGateId, c.dynamicInputCount, c.dynamicOutputCount
                )
            }
            if (changed.isNotEmpty()) dao.putComponents(changed)
        }
        val wires = old?.wires.orEmpty()
        if (wires.size > circuit.wires.size) dao.trimWires(id, circuit.wires.size)
        if (wires !== circuit.wires) {
            val changed = circuit.wires.mapIndexedNotNull { pos, w ->
                if (wires.getOrNull(pos) == w) null else WireRow(
                    id, pos, w.id, w.fromComponentId, w.fromOutputIndex, w.toComponentId, w.toInputIndex
                )
            }
            if (changed.isNotEmpty()) dao.putWires(changed)
        }
        val gates = old?.customGates.orEmpty()
        if (gates !== circuit.customGates) {
            (gates.keys - circuit.customGates.keys).forEach { dao.deleteGate(id, it) }
            val changed = circuit.customGates.mapNotNull { (key, definition) ->
                if (gates[key] == definition) null
                else CustomGateRow(id, key, json.encodeToString(definition))
            }
            if (changed.isNotEmpty()) dao.putGates(changed)
        }
    }
}
