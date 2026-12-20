package com.example.logematic.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.example.logematic.core.model.GateType
import java.io.File

class CircuitRepository(context: Context) {
    private val libraryFile = File(context.filesDir, "circuits_library.json")
    private val atomicLibrary = AtomicFile(libraryFile)
    private val legacyFile = File(context.filesDir, "saved_circuit.json")
    private var writesBlocked = false

    var storageError: String? = null
        private set

    fun availableGates(): List<GateType> = GateType.entries

    fun loadLibrary(): CircuitLibrary? {
        return try {
            // AtomicFile поддерживает восстановление резервных копий старого формата Android.
            if (libraryFile.exists() || File(libraryFile.path + ".bak").exists()) {
                CircuitJson.decodeLibrary(atomicLibrary.readFully().toString(Charsets.UTF_8))
                    .also { require(it.circuits.isNotEmpty()) }
            } else {
                migrateFromLegacy()
            }
        } catch (e: Exception) {
            // Ошибка чтения библиотеки не должна восприниматься как первый запуск приложения.
            writesBlocked = true
            storageError = "Не удалось открыть библиотеку. Исходный файл сохранён; изменения не записываются."
            Log.e("CircuitRepository", "Cannot read circuit library", e)
            null
        }
    }

    private fun migrateFromLegacy(): CircuitLibrary? {
        if (!legacyFile.exists()) return null
        val legacy = CircuitJson.decode(legacyFile.readText())
        val lib = CircuitLibrary(
            currentCircuitId = legacy.id,
            circuits = listOf(StoredCircuit(legacy, System.currentTimeMillis()))
        )
        // Исходные данные сохраняются до успешной записи новой версии библиотеки.
        if (saveLibrary(lib)) legacyFile.delete()
        return lib
    }

    fun saveLibrary(library: CircuitLibrary): Boolean {
        if (writesBlocked) return false
        var stream: java.io.FileOutputStream? = null
        return try {
            val bytes = CircuitJson.encodeLibrary(library).toByteArray(Charsets.UTF_8)
            val output = atomicLibrary.startWrite()
            stream = output
            output.write(bytes)
            atomicLibrary.finishWrite(output)
            storageError = null
            true
        } catch (e: Exception) {
            stream?.let { atomicLibrary.failWrite(it) }
            storageError = "Не удалось сохранить схемы. Изменения пока находятся только в памяти."
            Log.e("CircuitRepository", "Cannot save circuit library", e)
            false
        }
    }
}
