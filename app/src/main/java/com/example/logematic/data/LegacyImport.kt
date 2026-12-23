package com.example.logematic.data

import android.content.Context
import android.util.AtomicFile
import com.example.logematic.core.model.Circuit
import java.io.File

internal data class LibrarySnapshot(
    val library: CircuitLibrary,
    val completed: Set<String>
)

/** Прежние файлы используются только при первом заполнении базы. */
internal class LegacyImport(
    private val directory: File,
    private val readProgress: () -> Set<String>
) {
    constructor(context: Context) : this(context.filesDir, {
        context.getSharedPreferences("lesson_progress", Context.MODE_PRIVATE)
            .getStringSet("completed_ids_v1", emptySet()).orEmpty().toSet()
    })

    fun read(initial: Circuit): LibrarySnapshot {
        val file = File(directory, "circuits_library.json")
        val single = File(directory, "saved_circuit.json")
        val library = when {
            file.exists() || File(file.path + ".bak").exists() -> {
                val text = AtomicFile(file).readFully().toString(Charsets.UTF_8)
                CircuitJson.decodeLibrary(text)
            }
            single.exists() -> singleCircuit(CircuitJson.decode(single.readText()))
            else -> singleCircuit(initial)
        }
        val ids = library.circuits.map { it.circuit.id }.toSet()
        require(ids.isNotEmpty() && ids.size == library.circuits.size)
        val current = library.currentCircuitId.takeIf { it in ids } ?: library.circuits.first().circuit.id
        return LibrarySnapshot(library.copy(currentCircuitId = current), readProgress())
    }

    private fun singleCircuit(circuit: Circuit) =
        CircuitLibrary(circuit.id, listOf(StoredCircuit(circuit, System.currentTimeMillis())))
}
